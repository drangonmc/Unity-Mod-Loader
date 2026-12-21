package mc.unity.bootstrap;

import java.lang.classfile.*;
import java.lang.classfile.instruction.ReturnInstruction;
import java.lang.constant.*;
import java.util.*;
import static java.lang.constant.ConstantDescs.CD_void;

/** Keep Forge capability providers and invalidation callbacks on the game object that owns them. */
final class CapabilityAttachmentPatches {
    static void add(TransformPlan plan,boolean client) {
        var state=ClassDesc.of("mc.unity.adapter.forge.AttachedCapabilities");
        var owner=ClassDesc.of("mc.unity.adapter.forge.AttachedCapabilities$Owner");
        for(String key:List.of("world/entity/Entity","world/level/block/entity/BlockEntity","world/item/ItemStack",
                "world/level/Level","world/level/chunk/LevelChunk")){
            String target="net/minecraft/"+key;
            var game=ClassDesc.ofInternalName(target);
            plan.add(target,TransformPlan.Stage.EXTENSIONS, 47,"Forge capabilities","attach and invalidate",(cf,model)->{int[] matched={0,0,0};var bytes=cf.transformClass(model,((ClassTransform)(out,element)->{
                if(element instanceof java.lang.classfile.attribute.SignatureAttribute signature)
                    out.with(CommonApiAccess.capabilities(signature));
                else if(element instanceof Interfaces old){
                    var faces=new ArrayList<ClassDesc>();old.interfaces().forEach(face->faces.add(face.asSymbol()));
                    faces.add(owner);out.withInterfaceSymbols(faces);
                } else if(element instanceof MethodModel method){
                    String name=method.methodName().stringValue();
                    String event=switch(name){
                        case "<init>" -> key.equals("world/level/Level")?null:"gather";
                        case "setRemoved" -> "invalidate";
                        case "unsetRemoved","clearRemoved" -> "revive";
                        default -> null;
                    };
                    if(event!=null && !name.equals("<init>")){
                        boolean entity=key.equals("world/entity/Entity"),block=key.equals("world/level/block/entity/BlockEntity");
                        String expected=entity && name.equals("setRemoved")?"(Lnet/minecraft/world/entity/Entity$RemovalReason;)V":"()V";
                        if(!(entity || block) || !method.methodType().equalsString(expected))event=null;
                    }
                    if (event==null){out.with(element);return;}
                    final String callback=event;matched[event.equals("gather")?0:event.equals("invalidate")?1:2]++;
                    out.transformMethod(method,MethodTransform.transformingCode((code,ins)->{
                        if(ins instanceof ReturnInstruction){
                            if(callback.equals("gather"))code.aload(0).invokestatic(state,callback,MethodTypeDesc.of(CD_void,owner));
                            else code.aload(0).invokeinterface(owner,callback.equals("invalidate")?"invalidateCaps":"reviveCaps",MethodTypeDesc.of(CD_void));
                        }
                        code.with(ins);
                    }));
                } else out.with(element);
            }).andThen(ClassTransform.endHandler(out->{
                if(model.interfaces().isEmpty())out.withInterfaceSymbols(owner);
                out.withField("unity$forgeCaps",state,ClassFile.ACC_PRIVATE|ClassFile.ACC_VOLATILE);
                out.withMethodBody("unity$getCaps",MethodTypeDesc.of(state),ClassFile.ACC_PUBLIC,c->c.aload(0).getfield(game,"unity$forgeCaps",state).areturn());
                out.withMethodBody("unity$setCaps",MethodTypeDesc.of(CD_void,state),ClassFile.ACC_PUBLIC,c->c.aload(0).aload(1).putfield(game,"unity$forgeCaps",state).return_());
            })));
                if(!key.equals("world/level/Level") && matched[0]==0)throw new java.io.IOException("Missing capability constructor "+target);
                if((key.equals("world/entity/Entity") || key.equals("world/level/block/entity/BlockEntity")) && (matched[1]!=1 || matched[2]!=1))
                    throw new java.io.IOException("Changed capability lifetime methods "+target);
                return bytes;
            });
        }
        String dedicatedLevel="net/minecraft/server/level/ServerLevel";
        plan.add(dedicatedLevel,TransformPlan.Stage.EXTENSIONS, 48,"Forge capabilities","dimension persistence",(cf,model)->{
            int[] hits={0};
            var patched=cf.transformClass(model,ClassTransform.transformingMethodBodies(method->
                method.methodName().equalsString("saveLevelData") && method.methodType().equalsString("(Z)V"),
                new CodeTransform(){
                    public void atStart(CodeBuilder code){
                        hits[0]++;
                        code.aload(0).invokestatic(state,"saveLevel",MethodTypeDesc.of(CD_void,ClassDesc.ofInternalName(dedicatedLevel)));
                    }
                    public void accept(CodeBuilder code,CodeElement element){code.with(element);}
                }));
            if(hits[0]!=1)throw new java.io.IOException("Changed level persistence anchor");
            return patched;
        });
        for(String target:client?List.of("net/minecraft/server/level/ServerLevel","net/minecraft/client/multiplayer/ClientLevel"):List.of("net/minecraft/server/level/ServerLevel")){
            plan.add(target,TransformPlan.Stage.EXTENSIONS, 47,"Forge capabilities","initialized level",(cf,model)->{
                int[] hits={0};
                var result=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("<init>"),(code,element)->{
                    if(element instanceof ReturnInstruction){hits[0]++;code.aload(0).invokestatic(state,"levelReady",MethodTypeDesc.of(CD_void,owner));}
                    code.with(element);
                }));
                if(hits[0]==0)throw new java.io.IOException("Missing level constructor "+target);
                return result;
            });
        }
    }
}
