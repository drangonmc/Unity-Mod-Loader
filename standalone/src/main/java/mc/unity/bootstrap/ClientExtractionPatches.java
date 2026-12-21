package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.Arrays;
import static java.lang.constant.ConstantDescs.*;

final class ClientExtractionPatches {
    static void add(TransformPlan plan){
        for(var type:ClientApiAccess.MEMBERS.keySet())plan.add(type,TransformPlan.Stage.EXTENSIONS, 20,"NeoForge configuration screen","public members",ClientApiAccess::expose);
        String name="net/minecraft/client/renderer/extract/LevelExtractor";
        var owner=ClassDesc.ofInternalName(name);
        var frustum=ClassDesc.of("net.minecraft.client.renderer.culling.Frustum");
        var camera=ClassDesc.of("net.minecraft.client.Camera");
        var state=ClassDesc.of("net.minecraft.client.renderer.state.level.LevelRenderState");
        var level=ClassDesc.of("net.minecraft.client.multiplayer.ClientLevel");
        var delta=ClassDesc.of("net.minecraft.client.DeltaTracker");
        plan.add(name,TransformPlan.Stage.EXTENSIONS, 36,"NeoForge level extraction","after debug gizmos",(cf,model)->{
            int[] hits={0,0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("extract") &&
                    m.methodTypeSymbol().equals(MethodTypeDesc.of(CD_void,delta,camera,CD_float)),
                CodeTransform.ofStateful(()->new CodeTransform(){
                    int slot=-1;boolean capture;
                    public void accept(CodeBuilder b,CodeElement e){
                        b.with(e);
                        if(capture && e instanceof Instruction){
                            if(!(e instanceof StoreInstruction store) || store.typeKind()!=TypeKind.REFERENCE)
                                throw new IllegalStateException("Changed camera frustum local");
                            slot=store.slot();capture=false;hits[0]++;
                        }
                        if(e instanceof InvokeInstruction call){
                            if(call.owner().asSymbol().equals(camera) && call.name().equalsString("getCullFrustum"))capture=true;
                            if(call.owner().asInternalName().equals("net/minecraft/client/renderer/debug/GameTestBlockHighlightRenderer") && call.name().equalsString("emitGizmos") && call.type().equalsString("()V")){
                                if(slot<0)throw new IllegalStateException("No culling frustum in extract");
                                b.aload(0).aload(0).getfield(owner,"levelRenderState",state).aload(0).getfield(owner,"level",level)
                                    .aload(2).aload(slot).aload(1).invokestatic(ClassDesc.of("mc.unity.client.MachineModels"),"extracted",
                                        MethodTypeDesc.of(CD_void,owner,state,level,camera,frustum,delta));hits[1]++;
                            }
                        }
                    }
                })));
            if(!Arrays.equals(hits,new int[]{1,1}))throw new IOException("Changed level extraction hooks "+Arrays.toString(hits));return bytes;
        });
        plan.add("net/minecraft/client/gui/GuiGraphicsExtractor",TransformPlan.Stage.EXTENSIONS, 36,"Item count font","count label",(cf,model)->{
            var font=ClassDesc.of("net.minecraft.client.gui.Font");var stack=ClassDesc.of("net.minecraft.world.item.ItemStack");
            int[] hits={0};var result=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("itemCount") &&
                    m.methodTypeSymbol().equals(MethodTypeDesc.of(CD_void,font,stack,CD_int,CD_int,CD_String)),(b,e)->{
                if(e instanceof StoreInstruction store && store.typeKind()==TypeKind.REFERENCE){
                    hits[0]++;b.with(e).aload(1).aload(2).invokestatic(ClassDesc.of("mc.unity.client.PresentationExtensions"),"countFont",MethodTypeDesc.of(font,font,stack)).astore(1);
                }else b.with(e);
            }));if(hits[0]!=1)throw new IOException("Changed item count label anchor");return result;
        });
        particles(plan);
    }
    private static void particles(TransformPlan plan){
        String name="net/minecraft/client/particle/ParticleEngine";
        var engine=ClassDesc.ofInternalName(name);var groups=ClassDesc.of("mc.unity.client.ParticleGroups");
        var type=ClassDesc.of("net.minecraft.client.particle.ParticleRenderType");var group=ClassDesc.of("net.minecraft.client.particle.ParticleGroup");
        var list=ClassDesc.of("java.util.List");
        plan.add(name,TransformPlan.Stage.EXTENSIONS, 36,"NeoForge particle groups","factory and render order",(cf,model)->{
            int[] hits={0,0,0};
            var methods=ClassTransform.transformingMethods(m->true,(method,element)->{
                if(!(element instanceof CodeModel code)){method.with(element);return;}
                var key=code.parent().orElseThrow().methodName().stringValue();
                if(!java.util.Set.of("<init>","createParticleGroup","extract").contains(key)){method.with(element);return;}
                method.transformCode(code,(b,e)->{
                    if(key.equals("<init>") && e instanceof ReturnInstruction){
                        hits[0]++;b.aload(0).new_(groups).dup().getstatic(engine,"RENDER_ORDER",list)
                            .invokespecial(groups,"<init>",MethodTypeDesc.of(CD_void,list)).putfield(engine,"unityGroups",groups);
                    }
                    if(e instanceof FieldInstruction field && field.opcode()==Opcode.GETSTATIC){
                        if(key.equals("createParticleGroup") && field.owner().asSymbol().equals(type) && field.name().equalsString("NO_RENDER")){
                            hits[1]++;var vanilla=b.newLabel();
                            b.aload(0).getfield(engine,"unityGroups",groups).aload(1).aload(0).invokevirtual(groups,"create",MethodTypeDesc.of(group,type,engine))
                                .dup().ifnull(vanilla).swap().pop().areturn().labelBinding(vanilla).pop();
                        }else if(key.equals("extract") && field.owner().asSymbol().equals(engine) && field.name().equalsString("RENDER_ORDER")){
                            hits[2]++;b.aload(0).getfield(engine,"unityGroups",groups).invokevirtual(groups,"order",MethodTypeDesc.of(list));return;
                        }
                    }
                    b.with(e);
                });
            });
            var bytes=cf.transformClass(model,methods.andThen(ClassTransform.endHandler(b->b.withField("unityGroups",groups,ClassFile.ACC_PRIVATE|ClassFile.ACC_FINAL))));
            if(!Arrays.equals(hits,new int[]{1,1,1}))throw new IOException("Changed particle groups "+Arrays.toString(hits));return bytes;
        });
    }
}
