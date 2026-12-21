package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.nio.file.*;
import java.util.jar.JarFile;

/** Share the same access adjustment between the javac SDK and the runtime. */
public final class CommonApiAccess {
    static final String STACK_SET="net/minecraft/world/item/ItemStackLinkedSet";
    static byte[] exposeStrategy(ClassFile cf,ClassModel model)throws IOException{
        int[] count={0};
        var bytes=cf.transformClass(model,(builder,e)->{
            if(e instanceof FieldModel field && field.fieldName().equalsString("TYPE_AND_TAG") &&
                    field.fieldType().equalsString("Lit/unimi/dsi/fastutil/Hash$Strategy;")){
                count[0]++;
                builder.transformField(field,(out,member)->{
                    if(member instanceof AccessFlags flags)out.withFlags((flags.flagsMask()&~7)|ClassFile.ACC_PUBLIC);
                    else out.with(member);
                });
            }else builder.with(e);
        });
        if(count[0]!=1)throw new IOException("Changed vanilla item-stack strategy");
        return bytes;
    }
    public static void main(String[] args)throws Exception{
        try(var jar=new JarFile(args[0]);var in=jar.getInputStream(jar.getJarEntry(STACK_SET+".class"))){
            var target=Path.of(args[1],STACK_SET+".class");
            Files.createDirectories(target.getParent());
            var cf=ClassFile.of();
            Files.write(target,exposeStrategy(cf,cf.parse(in.readAllBytes())));
        }
    }
}
