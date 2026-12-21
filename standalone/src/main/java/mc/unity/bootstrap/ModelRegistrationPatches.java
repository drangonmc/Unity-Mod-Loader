package mc.unity.bootstrap;
import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import static java.lang.constant.ConstantDescs.*;

final class ModelRegistrationPatches {
    static void add(TransformPlan plan){
        String models="net/minecraft/client/renderer/block/BuiltInBlockModels";
        var builder=ClassDesc.ofInternalName(models+"$Builder");var hooks=ClassDesc.of("mc.unity.client.ClientRegistrations");
        var map=ClassDesc.of("java.util.Map");var id=ClassDesc.of("net.minecraft.resources.Identifier");
        var minecraft=ClassDesc.of("net.minecraft.client.Minecraft");var local=ClassDesc.of("net.minecraft.client.player.LocalPlayer");
        var connectionHooks=ClassDesc.of("mc.unity.client.ConnectionEvents");
        plan.add("net/minecraft/client/Minecraft",TransformPlan.Stage.EXTENSIONS, 41,"NeoForge client started","run",(cf,m)->{
            int[] hits={0};var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(md->md.methodName().equalsString("run") && md.methodType().equalsString("()V"),(b,e)->{
                b.with(e);
                if(e instanceof InvokeInstruction call && call.name().equalsString("createDiscontinuousFrame")){
                    hits[0]++;b.aload(0).invokestatic(connectionHooks,"started",MethodTypeDesc.of(CD_void,minecraft));
                }
            }));if(hits[0]!=1)throw new IOException("Changed client run loop");return bytes;
        });
        plan.add("net/minecraft/client/player/LocalPlayer",TransformPlan.Stage.EXTENSIONS, 41,"NeoForge movement input","after tick",(cf,m)->{
            int[] hits={0};var input=ClassDesc.of("net.minecraft.client.player.ClientInput");
            var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(md->md.methodName().equalsString("aiStep"),(b,e)->{
                b.with(e);if(e instanceof InvokeInstruction call && call.owner().asSymbol().equals(input) && call.name().equalsString("tick")){
                    hits[0]++;b.aload(0).invokestatic(connectionHooks,"input",MethodTypeDesc.of(CD_void,local));
                }
            }));if(hits[0]!=1)throw new IOException("Changed local player input tick");return bytes;
        });
        plan.add("net/minecraft/client/multiplayer/ClientPacketListener",TransformPlan.Stage.EXTENSIONS, 41,"NeoForge client clone","respawn insertion",(cf,m)->{
            int[] hits={0};var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(md->md.methodName().equalsString("handleRespawn"),CodeTransform.ofStateful(()->new CodeTransform(){
                int old;
                public void atStart(CodeBuilder b){old=b.allocateLocal(TypeKind.REFERENCE);b.invokestatic(minecraft,"getInstance",MethodTypeDesc.of(minecraft)).getfield(minecraft,"player",local).astore(old);}
                public void accept(CodeBuilder b,CodeElement e){
                    if(e instanceof InvokeInstruction call && call.owner().asInternalName().equals("net/minecraft/client/multiplayer/ClientLevel") && call.name().equalsString("addEntity")){
                        hits[0]++;b.dup().aload(old).invokestatic(connectionHooks,"cloned",MethodTypeDesc.of(CD_void,ClassDesc.of("net.minecraft.world.entity.Entity"),local));
                    }b.with(e);
                }
            })));if(hits[0]!=1)throw new IOException("Changed client respawn insertion");return bytes;
        });
        plan.add(models,TransformPlan.Stage.EXTENSIONS, 41,"NeoForge block models","after defaults",(cf,m)->{
            int[] hits={0};var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(md->md.methodName().equalsString("createBlockModels"),(b,e)->{
                if(e instanceof InvokeInstruction call && call.owner().asSymbol().equals(builder) && call.name().equalsString("build") && call.typeSymbol().equals(MethodTypeDesc.of(map))){
                    hits[0]++;b.dup().invokestatic(ClassDesc.of("mc.unity.client.MachineModels"),"blockModels",MethodTypeDesc.of(CD_void,builder));
                }b.with(e);
            }));if(hits[0]!=1)throw new IOException("Changed built-in model registration");return bytes;
        });
        plan.add("net/minecraft/client/renderer/blockentity/SkullBlockRenderer",TransformPlan.Stage.EXTENSIONS, 41,"NeoForge skull renderers","custom skull type",(cf,m)->{
            int[] hits={0,0};var bytes=cf.transformClass(m,ClassTransform.transformingMethods(md->true,(method,element)->{
                if(!(element instanceof CodeModel body)){method.with(element);return;}
                var name=body.parent().orElseThrow().methodName().stringValue();
                if(!name.equals("createModel")&&!name.equals("<clinit>")){method.with(element);return;}
                boolean[] lastWasNull={false};
                method.transformCode(body,(b,e)->{
                    if(name.equals("createModel") && e instanceof Instruction ins){
                        if(lastWasNull[0] && ins.opcode()==Opcode.ARETURN){
                            hits[0]++;b.pop().aload(0).aload(1).invokestatic(hooks,"skull",body.parent().orElseThrow().methodTypeSymbol());
                        }
                        lastWasNull[0]=ins.opcode()==Opcode.ACONST_NULL;
                    }
                    if(e instanceof FieldInstruction f && f.opcode()==Opcode.PUTSTATIC && f.name().equalsString("SKIN_BY_TYPE")){
                        hits[1]++;b.invokestatic(hooks,"skins",MethodTypeDesc.of(map,map));
                    }b.with(e);
                });
            }));if(hits[0]!=1||hits[1]!=1)throw new IOException("Changed skull rendering anchors");return bytes;
        });
        plan.add("net/minecraft/client/renderer/GameRenderer",TransformPlan.Stage.EXTENSIONS, 41,"NeoForge spectator shaders","non-vanilla entity",(cf,m)->{
            int[] hits={0};var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(md->md.methodName().equalsString("checkEntityPostEffect"),(b,e)->{
                if(e instanceof InvokeInstruction call && call.name().equalsString("clearPostEffect")){
                    hits[0]++;var vanilla=b.newLabel();var done=b.newLabel();
                    b.aload(1).invokestatic(hooks,"shader",MethodTypeDesc.of(id,ClassDesc.of("net.minecraft.world.entity.Entity"))).dup().ifnull(vanilla)
                        .invokevirtual(m.thisClass().asSymbol(),"setPostEffect",MethodTypeDesc.of(CD_void,id)).goto_(done)
                        .labelBinding(vanilla).pop().with(e).labelBinding(done);
                }else b.with(e);
            }));if(hits[0]!=1)throw new IOException("Changed spectator shader fallback");return bytes;
        });
    }
}
