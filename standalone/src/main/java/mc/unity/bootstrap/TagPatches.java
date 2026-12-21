package mc.unity.bootstrap;
import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.attribute.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.*;

final class TagPatches {
    private static final ClassDesc ACCESS=ClassDesc.of("net.minecraft.core.RegistryAccess"), FROZEN=ClassDesc.of("net.minecraft.core.RegistryAccess$Frozen"),
        LAYERS=ClassDesc.of("net.minecraft.core.LayeredRegistryAccess"), EVENT=ClassDesc.of("mc.unity.adapter.common.TagNotifications"),
        CONNECTION=ClassDesc.of("net.minecraft.network.Connection");
    private static final String RES="net/minecraft/server/ReloadableServerResources", CLIENT="net/minecraft/client/multiplayer/";
    static void add(TransformPlan p,boolean client){
        var pub=Set.of("net/minecraft/resources/RegistryOps$HolderLookupAdapter","net/minecraft/resources/RegistryLoadTask$PendingRegistration");
        for(String name:List.of("net/minecraft/resources/RegistryOps","net/minecraft/resources/RegistryLoadTask","net/minecraft/resources/RegistryOps$HolderLookupAdapter","net/minecraft/resources/RegistryLoadTask$PendingRegistration"))
            p.add(name,77,"Fabric resource conditions","declared access widener",(cf,m)->cf.transformClass(m,(c,e)->{
                if(e instanceof InnerClassesAttribute inners)c.with(InnerClassesAttribute.of(inners.classes().stream().map(i->pub.contains(i.innerClass().asInternalName())?InnerClassInfo.of(i.innerClass(),i.outerClass(),i.innerName(),expose(i.flagsMask())):i).toList()));
                else if(e instanceof AccessFlags a && pub.contains(name))c.withFlags(expose(a.flagsMask()));
                else if(e instanceof FieldModel f && name.endsWith("RegistryOps") && f.fieldName().equalsString("lookupProvider"))c.transformField(f,(b,item)->{if(item instanceof AccessFlags a)b.withFlags(expose(a.flagsMask()));else b.with(item);});
                else c.with(e);
            }));
        p.add(RES,76,"Unity conditions","registries for this resource reload",(cf,m)->{
            int[] hits={0};var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(method->method.methodName().equalsString("loadResources")
                && method.methodTypeSymbol().parameterType(0).equals(ClassDesc.of("net.minecraft.server.packs.resources.ResourceManager")),
                CodeTransform.ofStateful(()->new CodeTransform(){
                    public void atStart(CodeBuilder b){hits[0]++;b.aload(0).aload(1).aload(2).aload(3).invokestatic(ClassDesc.of("mc.unity.adapter.neoforge.ConditionalData"),"bind",
                        MethodTypeDesc.of(ConstantDescs.CD_void,ClassDesc.of("net.minecraft.server.packs.resources.ResourceManager"),LAYERS,ClassDesc.of("java.util.List"),ClassDesc.of("net.minecraft.world.flag.FeatureFlagSet")));}
                    public void accept(CodeBuilder b,CodeElement e){b.with(e);}
                })));if(hits[0]!=1)throw new java.io.IOException("Changed reload registry inputs");return bytes;
        });
        p.add(RES,77,"Unity tags","after binding static tags",(cf,m)->{
            var me=ClassDesc.ofInternalName(RES);int[] hits={0,0};
            var result=cf.transformClass(m,ClassTransform.transformingMethods(method->method.methodName().equalsString("<init>") || method.methodName().equalsString("updateComponentsAndStaticRegistryTags"),(out,el)->{
                if(!(el instanceof CodeModel code)){out.with(el);return;}var init=code.parent().orElseThrow().methodName().equalsString("<init>");
                out.transformCode(code,(b,e)->{
                    if(init && e instanceof ReturnInstruction){hits[0]++;b.aload(0).aload(1).invokevirtual(LAYERS,"compositeAccess",MethodTypeDesc.of(FROZEN)).putfield(me,"unityTagAccess",ACCESS);}
                    if(!init && e instanceof FieldInstruction f && f.opcode()==Opcode.GETFIELD && f.name().equalsString("newComponents")){hits[1]++;b.aload(0).aload(0).getfield(me,"unityTagAccess",ACCESS).invokestatic(EVENT,"server",MethodTypeDesc.of(ConstantDescs.CD_void,me,ACCESS));}
                    b.with(e);
                });
            }));if(hits[0]!=1||hits[1]!=1)throw new IOException("Changed tag reload lifecycle");
            return cf.transformClass(cf.parse(result),ClassTransform.endHandler(b->b.withField("unityTagAccess",ACCESS,ClassFile.ACC_PRIVATE|ClassFile.ACC_FINAL)));
        });
        if(!client)return;
        for(boolean config:List.of(false,true)){
            String name=CLIENT+(config?"ClientConfigurationPacketListenerImpl":"ClientPacketListener");
            p.add(name,77,"Unity tags","client synchronization",(cf,m)->{
                var me=ClassDesc.ofInternalName(name);var hits=new int[1];
                var result=cf.transformClass(m,ClassTransform.transformingMethodBodies(method->method.methodName().equalsString(config?"handleConfigurationFinished":"handleUpdateTags"),(b,e)->{
                    boolean anchor=config?e instanceof InvokeInstruction i && i.owner().asInternalName().equals("net/minecraft/network/Connection") && i.name().equalsString("setupInboundProtocol"):e instanceof ReturnInstruction;
                    if(!anchor){b.with(e);return;}
                    hits[0]++;if(config){b.with(e).aload(2);}else b.aload(0).invokevirtual(me,"registryAccess",MethodTypeDesc.of(FROZEN));
                    b.aload(0).getfield(me,"connection",CONNECTION).invokevirtual(CONNECTION,"isMemoryConnection",MethodTypeDesc.of(ConstantDescs.CD_boolean))
                        .invokestatic(EVENT,"client",MethodTypeDesc.of(ConstantDescs.CD_void,ACCESS,ConstantDescs.CD_boolean));if(!config)b.with(e);
                }));if(hits[0]!=1)throw new IOException("Changed "+name+" tag anchor count "+hits[0]);return result;
            });
        }
    }
    private static int expose(int flags){return (flags&~(ClassFile.ACC_PRIVATE|ClassFile.ACC_PROTECTED))|ClassFile.ACC_PUBLIC;}
}
