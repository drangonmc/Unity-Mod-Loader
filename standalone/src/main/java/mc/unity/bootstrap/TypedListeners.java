package mc.unity.bootstrap;
import java.lang.classfile.*;
import java.lang.classfile.constantpool.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
/** Capture the instantiated SAM at the lambda factory, so Java control flow can move the same object freely. */
final class TypedListeners {
    private static boolean possibleEvent(ClassDesc type) {
        String descriptor = type.descriptorString();
        return type.isClassOrInterface() && !descriptor.startsWith("Ljava/") &&
            !descriptor.startsWith("Lnet/minecraft/");
    }
    static byte[] adapt(byte[] bytes, ClassLoader domain) {
        var cf = ClassFile.of(ClassFile.ClassHierarchyResolverOption.of(
            ClassHierarchyResolver.ofResourceParsing(domain).cached()));
        var model = cf.parse(bytes);
        var events = new java.util.HashMap<Integer, ClassDesc>();
        for (var constant : model.constantPool()) {
            if (!(constant instanceof InvokeDynamicEntry site) ||
                !site.type().stringValue().endsWith(")Ljava/util/function/Consumer;"))
                continue;
            var bootstrap = site.bootstrap();
            if (!bootstrap.bootstrapMethod().reference().owner().asInternalName().equals(
                    "java/lang/invoke/LambdaMetafactory") ||
                bootstrap.arguments().size() < 3 ||
                !(bootstrap.arguments().get(2) instanceof MethodTypeEntry argument))
                continue;
            var signature = argument.asSymbol();
            if (signature.parameterCount() == 1 && possibleEvent(signature.parameterType(0)))
                events.put(site.index(), signature.parameterType(0));
        }
        if (events.isEmpty())
            return bytes;
        var methods = new java.util.HashSet<String>();
        for (var method : model.methods()) {
            if (method.code().isPresent() && method.code().get().elementStream().anyMatch(e ->
                    e instanceof InvokeDynamicInstruction site && events.containsKey(site.invokedynamic().index())))
                methods.add(method.methodName().stringValue()+method.methodType().stringValue());
        }
        if(methods.isEmpty())return bytes;
        var reader=new org.objectweb.asm.ClassReader(bytes);
        var writer=new org.objectweb.asm.ClassWriter(reader,org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
        reader.accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9,writer){
            @Override public org.objectweb.asm.MethodVisitor visitMethod(int flags,String name,String desc,String sig,String[] exceptions){
                var target=super.visitMethod(flags,name,desc,sig,exceptions);
                if(!methods.contains(name+desc))return target;
                return new org.objectweb.asm.MethodVisitor(org.objectweb.asm.Opcodes.ASM9,target){
                    @Override public void visitInvokeDynamicInsn(String name,String desc,org.objectweb.asm.Handle bsm,Object... args){
                        super.visitInvokeDynamicInsn(name,desc,bsm,args);
                        if(!desc.endsWith(")Ljava/util/function/Consumer;") ||
                            !bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory") ||
                            args.length<3 || !(args[2] instanceof org.objectweb.asm.Type methodType))return;
                        var parameters=methodType.getArgumentTypes();
                        if(parameters.length!=1 || !possibleEvent(ClassDesc.ofDescriptor(parameters[0].getDescriptor())))return;
                        super.visitInsn(org.objectweb.asm.Opcodes.DUP);
                        super.visitLdcInsn(parameters[0]);
                        super.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESTATIC,"mc/unity/adapter/neoforge/ListenerTypes","capture",
                            "(Ljava/util/function/Consumer;Ljava/lang/Class;)V",false);
                    }
                };
            }
        },0);
        return writer.toByteArray();
    }
}
