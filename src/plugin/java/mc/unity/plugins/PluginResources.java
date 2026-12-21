package mc.unity.plugins;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.*;

public final class PluginResources {
    private PluginResources() {}

    public static void track(Object resource, Class<?> owner) {
        if (owner.getClassLoader() instanceof PluginFile.Loader loader) loader.own(resource);
    }

    private static boolean allocation(String owner, String name, String desc) {
        if (name.equals("<init>")) return switch (owner) {
            case "java/util/Timer", "java/lang/Thread", "java/util/concurrent/ThreadPoolExecutor",
                 "java/util/concurrent/ScheduledThreadPoolExecutor", "java/util/concurrent/ForkJoinPool" -> true;
            default -> false;
        };
        return owner.equals("java/util/concurrent/Executors") && name.startsWith("new")
                && desc.endsWith("ExecutorService;");
    }

    static byte[] transform(byte[] bytes, ClassLoader loader) {
        return PluginBytecode.rewrite(bytes, PluginResources::allocation, (className,method) -> {
            Type owner = Type.getObjectType(className);
            int scratch = method.maxLocals;
            for (var insn : method.instructions.toArray()) {
                if (!(insn instanceof MethodInsnNode call) || !allocation(call.owner,call.name,call.desc)) continue;
                if (call.getOpcode() == Opcodes.INVOKESPECIAL) {
                    Type[] args = Type.getArgumentTypes(call.desc);
                    int end = scratch;
                    for (Type arg : args) end += arg.getSize();
                    method.maxLocals = Math.max(method.maxLocals, end);
                    var save = new InsnList();
                    for (int i=args.length-1; i>=0; i--) {
                        end -= args[i].getSize();
                        save.add(new VarInsnNode(args[i].getOpcode(Opcodes.ISTORE), end));
                    }
                    save.add(new InsnNode(Opcodes.DUP));
                    for (Type arg : args) {
                        save.add(new VarInsnNode(arg.getOpcode(Opcodes.ILOAD), end));
                        end += arg.getSize();
                    }
                    method.instructions.insertBefore(call, save);
                } else if (call.getOpcode() != Opcodes.INVOKESTATIC) continue;
                var after = new InsnList();
                if (call.getOpcode() == Opcodes.INVOKESTATIC) after.add(new InsnNode(Opcodes.DUP));
                after.add(new LdcInsnNode(owner));
                after.add(new MethodInsnNode(Opcodes.INVOKESTATIC,"mc/unity/plugins/PluginResources",
                        "track","(Ljava/lang/Object;Ljava/lang/Class;)V",false));
                method.instructions.insert(call, after);
            }
        });
    }
}
