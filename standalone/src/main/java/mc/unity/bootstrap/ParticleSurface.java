package mc.unity.bootstrap;
import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.attribute.*;
import java.lang.classfile.instruction.ReturnInstruction;
import java.lang.constant.*;

final class ParticleSurface {
    private static final String ROOT="net/minecraft/client/particle/ParticleResources", SPRITES=ROOT+"$SpriteParticleRegistration";
    private static int exposed(int flags){return (flags & ~(ClassFile.ACC_PROTECTED|ClassFile.ACC_PRIVATE)) | ClassFile.ACC_PUBLIC;}
    static void add(TransformPlan p){
        for(String name:java.util.List.of(ROOT,SPRITES))p.add(name,79,"Forge particles","particle providers",(cf,m)->{
            int[] hits={0,0};
            byte[] data=cf.transformClass(m,(c,e)->{
                if(e instanceof InnerClassesAttribute inner)c.with(InnerClassesAttribute.of(inner.classes().stream().map(i->i.innerClass().asInternalName().equals(SPRITES)?InnerClassInfo.of(i.innerClass(),i.outerClass(),i.innerName(),exposed(i.flagsMask())):i).toList()));
                else if(name.equals(SPRITES) && e instanceof AccessFlags flags)c.withFlags(exposed(flags.flagsMask()));
                else if(name.equals(ROOT) && e instanceof MethodModel method && method.methodName().equalsString("register")){
                    hits[0]++;c.transformMethod(method,(b,entry)->{if(entry instanceof AccessFlags flags)b.withFlags(exposed(flags.flagsMask()));else b.with(entry);});
                }else if(name.equals(ROOT) && e instanceof MethodModel method && method.methodName().equalsString("<init>")){
                    c.transformMethod(method,MethodTransform.transformingCode((b,entry)->{if(entry instanceof ReturnInstruction){hits[1]++;b.aload(0).invokestatic(ClassDesc.of("mc.unity.client.ClientSurface"),"particles",MethodTypeDesc.ofDescriptor("(L"+ROOT+";)V"));}b.with(entry);}));
                }else c.with(e);
            });
            if(name.equals(ROOT) && (hits[0]!=2 || hits[1]!=1))throw new IOException("Changed particle registry constructor or provider signatures");
            return data;
        });
    }
}
