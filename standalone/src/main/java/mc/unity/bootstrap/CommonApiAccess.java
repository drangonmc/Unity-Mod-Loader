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
    static final String TAG_OUTPUT="net/minecraft/world/level/storage/TagValueOutput";
    static byte[] registryContext(ClassFile cf,ClassModel model)throws IOException{
        var provider=java.lang.constant.ClassDesc.of("net.minecraft.core.HolderLookup$Provider");
        var owner=java.lang.constant.ClassDesc.ofInternalName(TAG_OUTPUT);
        var three=java.lang.constant.MethodTypeDesc.ofDescriptor(
            "(Lnet/minecraft/util/ProblemReporter;Lcom/mojang/serialization/DynamicOps;Lnet/minecraft/nbt/CompoundTag;)V");
        var four=three.insertParameterTypes(3,provider);
        int[] seen={0};
        var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("createWithContext"),(c,e)->{
            if(e instanceof java.lang.classfile.instruction.InvokeInstruction call && call.name().equalsString("<init>") &&
                    call.owner().asSymbol().equals(owner) && call.typeSymbol().equals(three)){
                seen[0]++;
                c.aload(1).invokespecial(owner,"<init>",four);
            }else c.with(e);
        }).andThen(ClassTransform.endHandler(c->{
            c.withField("lookup",provider,ClassFile.ACC_PUBLIC|ClassFile.ACC_FINAL);
            c.withMethodBody("<init>",four,0,code->code.aload(0).aload(1).aload(2).aload(3).invokespecial(owner,"<init>",three)
                .aload(0).aload(4).putfield(owner,"lookup",provider).return_());
        })));
        if(seen[0]!=1)throw new IOException("Unexpected registry-aware tag output factory");
        return bytes;
    }
    static java.lang.classfile.attribute.SignatureAttribute capabilities(java.lang.classfile.attribute.SignatureAttribute original){
        String name="Lmc/unity/adapter/forge/AttachedCapabilities$Owner;";
        String value=original.signature().stringValue();
        return value.contains(name)?original:java.lang.classfile.attribute.SignatureAttribute.of(ClassSignature.parseFrom(value+name));
    }
    public static void main(String[] args)throws Exception{
        try(var jar=new JarFile(args[0]);var in=jar.getInputStream(jar.getJarEntry(STACK_SET+".class"))){
            var target=Path.of(args[1],STACK_SET+".class");
            Files.createDirectories(target.getParent());
            var cf=ClassFile.of();
            Files.write(target,exposeStrategy(cf,cf.parse(in.readAllBytes())));
            for(String name:java.util.List.of(TAG_OUTPUT,"net/minecraft/world/item/ItemStack","net/minecraft/world/entity/Entity",
                    "net/minecraft/world/level/block/entity/BlockEntity","net/minecraft/world/level/Level","net/minecraft/world/level/chunk/LevelChunk")){
                try(var stream=jar.getInputStream(jar.getJarEntry(name+".class"))){
                    var model=cf.parse(stream.readAllBytes());
                    var result=name.equals(TAG_OUTPUT)?registryContext(cf,model):cf.transformClass(model,((ClassTransform)(builder,element)->{
                        if(element instanceof java.lang.classfile.attribute.SignatureAttribute signature)builder.with(capabilities(signature));
                        else builder.with(element);
                    }).andThen(ClassTransform.endHandler(builder->{
                        var parents=new java.util.ArrayList<java.lang.constant.ClassDesc>();
                        model.interfaces().forEach(parent->parents.add(parent.asSymbol()));
                        parents.add(java.lang.constant.ClassDesc.of("mc.unity.adapter.forge.AttachedCapabilities$Owner"));
                        builder.withInterfaceSymbols(parents);
                    })));
                    var file=Path.of(args[1],name+".class");
                    Files.createDirectories(file.getParent());Files.write(file,result);
                }
            }
        }
    }
}
