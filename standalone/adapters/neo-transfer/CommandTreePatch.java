import java.nio.file.*;
import java.lang.classfile.*;
import java.lang.constant.*;
class CommandTreePatch {
    public static void main(String[] args) throws Exception {
        var path=Path.of(args[0]);var cf=ClassFile.of();var model=cf.parse(Files.readAllBytes(path));
        var signature=MethodTypeDesc.ofDescriptor("(Lcom/mojang/brigadier/tree/CommandNode;Lcom/mojang/brigadier/tree/CommandNode;)V");
        int[] matches={0};var result=cf.transformClass(model,ClassTransform.transformingMethods(
            method->method.methodName().equalsString("copy") && method.methodTypeSymbol().equals(signature),(builder,element)->{
                if(element instanceof CodeModel){matches[0]++;builder.withCode(code->code.aload(0).aload(1).invokestatic(ClassDesc.of("mc.unity.client.CommandNodes"),"copy",signature).return_());}
                else builder.with(element);
            }));
        if(matches[0]!=1)throw new IllegalStateException("NeoForge command-copy anchor changed");
        Files.write(path,result);
    }
}
