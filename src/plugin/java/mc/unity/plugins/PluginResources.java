package mc.unity.plugins;

import java.lang.classfile.*;
import java.lang.classfile.constantpool.MethodRefEntry;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.constant.*;

public final class PluginResources {
    private PluginResources() {}
    public static void track(Object resource, Class<?> owner) {
        if (owner.getClassLoader() instanceof PluginFile.Loader loader) loader.own(resource);
    }
    private static boolean allocation(String owner, String name) {
        return name.equals("<init>") && switch(owner) {
                   case "java/util/Timer", "java/lang/Thread", "java/util/concurrent/ThreadPoolExecutor",
                        "java/util/concurrent/ScheduledThreadPoolExecutor", "java/util/concurrent/ForkJoinPool" -> true;
                   default -> false;
               } ||
               owner.equals("java/util/concurrent/Executors") && name.startsWith("new");
    }
    static byte[] transform(byte[] bytes, ClassLoader loader) {
        var cf=ClassFile.of(ClassFile.ClassHierarchyResolverOption.of(ClassHierarchyResolver.ofResourceParsing(loader)));
        var model=cf.parse(bytes);
        boolean present=false;
        for (var entry:model.constantPool()) if (entry instanceof MethodRefEntry ref &&
                allocation(ref.owner().asInternalName(),ref.name().stringValue())) {present=true;break;}
        if (!present) return bytes;
        var helper=ClassDesc.of("mc.unity.plugins.PluginResources");
        var track=MethodTypeDesc.of(ConstantDescs.CD_void,ConstantDescs.CD_Object,ConstantDescs.CD_Class);
        return cf.transformClass(model,ClassTransform.transformingMethodBodies((code,element)->{
            if (!(element instanceof InvokeInstruction call) || !allocation(call.owner().asInternalName(),call.name().stringValue())) {
                code.with(element);return;
            }
            if (call.opcode()==Opcode.INVOKESPECIAL) {
                var parameters=call.typeSymbol().parameterList();
                var slots=new int[parameters.size()];
                for(int i=slots.length-1;i>=0;i--) {
                    var kind=TypeKind.from(parameters.get(i));slots[i]=code.allocateLocal(kind);code.storeLocal(kind,slots[i]);
                }
                code.dup();
                for(int i=0;i<slots.length;i++)code.loadLocal(TypeKind.from(parameters.get(i)),slots[i]);
                code.with(element);
            } else {
                code.with(element);
                if (call.opcode()!=Opcode.INVOKESTATIC || !call.typeSymbol().returnType().descriptorString().endsWith("ExecutorService;")) return;
                code.dup();
            }
            code.ldc(model.thisClass().asSymbol()).invokestatic(helper,"track",track);
        }));
    }
}
