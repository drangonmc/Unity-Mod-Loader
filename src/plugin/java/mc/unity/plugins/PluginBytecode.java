package mc.unity.plugins;

import java.lang.classfile.ClassFile;
import java.lang.classfile.constantpool.MemberRefEntry;
import java.lang.classfile.instruction.InvokeInstruction;
import java.util.HashSet;
import java.util.function.BiConsumer;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.MethodNode;

/** These rewrites preserve the verifier types at every existing control-flow target. */
final class PluginBytecode {
    interface Target { boolean matches(String owner, String name, String descriptor); }
    private PluginBytecode() {}

    static byte[] rewrite(byte[] bytes, Target target, BiConsumer<String,MethodNode> edit) {
        var model = ClassFile.of().parse(bytes);
        boolean possible = false;
        for (var entry : model.constantPool()) {
            if (entry instanceof MemberRefEntry ref && target.matches(ref.owner().asInternalName(),
                    ref.name().stringValue(), ref.type().stringValue())) {
                possible = true;
                break;
            }
        }
        if (!possible) return bytes;
        var selected = new HashSet<String>();
        for (var method : model.methods()) {
            if (method.code().isPresent() && method.code().get().elementStream().anyMatch(
                    e -> e instanceof InvokeInstruction i && target.matches(i.owner().asInternalName(),
                            i.name().stringValue(), i.type().stringValue()))) {
                selected.add(method.methodName().stringValue() + method.methodType().stringValue());
            }
        }
        if (selected.isEmpty()) return bytes;

        var reader = new ClassReader(bytes);
        // Keep the author's StackMapTable, including types absent on this installation.
        // Unchanged methods go directly from ClassReader to ClassWriter without visiting their code.
        var writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override public MethodVisitor visitMethod(int flags, String name, String desc, String sig, String[] exceptions) {
                var destination = super.visitMethod(flags, name, desc, sig, exceptions);
                if (!selected.contains(name + desc)) return destination;
                return new MethodNode(Opcodes.ASM9, flags, name, desc, sig, exceptions) {
                    @Override public void visitEnd() {
                        edit.accept(reader.getClassName(),this);
                        accept(destination);
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }
}
