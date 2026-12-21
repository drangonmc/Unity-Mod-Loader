package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.Arrays;
import static mc.unity.bootstrap.Gameplay72Patches.*;

/** The fishing hook owns its lifecycle. Commit the caught entity only after its event was accepted. */
final class FishingPatches {
    private static final ClassDesc HOOK=ClassDesc.of("mc.unity.runtime.FishingEvents");
    private static final String FISH="net/minecraft/world/entity/projectile/FishingHook",
        DROPPED="net/minecraft/world/entity/item/ItemEntity",LEVEL="net/minecraft/world/level/Level",
        RESULT="net/minecraft/world/InteractionResult";
    static void add(TransformPlan plan){
        call(plan,"net/minecraft/world/item/FishingRodItem","use",FISH,"<init>",1,(c,i)->{
            var ok=c.newLabel();
            c.with(i).dup().aload(3).invokestatic(HOOK,"cast",mt("("+ref(FISH)+"Lnet/minecraft/world/InteractionHand;)Z"))
                .ifne(ok).pop().getstatic(type(RESULT),"FAIL",type(RESULT+"$Fail")).areturn().labelBinding(ok);
        });
        plan.add(FISH,TransformPlan.Stage.PLUGIN_API,14,"Bukkit fishing","lure and bite",(cf,model)->{
            int[] count={0,0,0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("catchingFish"),(c,e)->{
                if(e instanceof FieldInstruction f && f.opcode()==Opcode.GETSTATIC && f.name().equalsString("FISHING_BOBBER_SPLASH")){
                    count[0]++;var pass=c.newLabel();
                    event(c,"BITE").ifne(pass).pop().return_().labelBinding(pass);
                }
                c.with(e);
                if(e instanceof FieldInstruction f && f.opcode()==Opcode.PUTFIELD && f.name().equalsString("timeUntilHooked") &&
                        ++count[1]==3){
                    var ok=c.newLabel();
                    event(c,"LURED").ifne(ok).aload(0).iconst_0().putfield(type(FISH),"timeUntilHooked",ConstantDescs.CD_int)
                        .return_().labelBinding(ok);
                }
                if(e instanceof InvokeInstruction i && i.name().equalsString("set") &&
                        i.owner().asInternalName().equals("net/minecraft/network/syncher/SynchedEntityData") && ++count[2]==1)
                    event(c,"FAILED_ATTEMPT").pop();
            }));
            if(!Arrays.equals(count,new int[]{1,3,2}))throw new IOException("Fishing timers "+Arrays.toString(count));
            return bytes;
        });
        plan.add(FISH,TransformPlan.Stage.PLUGIN_API,14,"Bukkit fishing","retrieve",(cf,m)->{
            int[] hits=new int[6];
            var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(md->md.methodName().equalsString("retrieve"),
                new CodeTransform(){
                    int xp=-1;
                    Label noExperience,after;
                    boolean awaitRoll;
                    public void accept(CodeBuilder c,CodeElement e){
                        if(awaitRoll){
                            if(e instanceof Instruction i && i.opcode()==Opcode.IADD){
                                hits[4]++;awaitRoll=false;c.iload(xp);
                            }
                            return;
                        }
                        if(e instanceof InvokeInstruction i){
                            String name=i.name().stringValue(),owner=i.owner().asInternalName();
                            if(owner.equals(FISH) && name.equals("pullEntity")){
                                hits[0]++;var ok=c.newLabel();
                                c.dup2().aload(1).invokestatic(HOOK,"pulling",mt("("+ref(FISH)+ref(ENTITY)+ref(ITEM)+")Z"))
                                    .ifne(ok).pop2().iconst_0().ireturn().labelBinding(ok);
                            }else if(owner.equals(DROPPED) && name.equals("<init>")){
                                hits[1]++;var ok=c.newLabel();
                                xp=c.allocateLocal(TypeKind.INT);
                                c.with(i).dup().aload(0).aload(1).invokestatic(HOOK,"catchItem",mt("("+ref(DROPPED)+ref(FISH)+ref(ITEM)+")I"))
                                    .istore(xp).iload(xp).ifge(ok).pop().iconst_0().ireturn().labelBinding(ok);
                                return;
                            }else if(owner.equals(LEVEL) && name.equals("addFreshEntity")){
                                hits[2]++;
                                if(hits[2]==1){
                                    noExperience=c.newLabel();after=c.newLabel();
                                    c.with(i).dup().ifeq(noExperience).iload(xp).ifle(noExperience);return;
                                }
                                c.with(i).goto_(after).labelBinding(noExperience).pop().iconst_0().labelBinding(after);
                                return;
                            }else if(owner.equals(FISH) && name.equals("onGround")){
                                hits[5]++;var ok=c.newLabel();
                                c.dup().aload(1).iload(3).invokestatic(HOOK,"reel",mt("("+ref(FISH)+ref(ITEM)+"I)Z"))
                                    .ifne(ok).pop().iconst_0().ireturn().labelBinding(ok);
                            }
                        }
                        if(e instanceof FieldInstruction f && f.opcode()==Opcode.GETFIELD && f.name().equalsString("random") && xp>=0){
                            hits[3]++;c.pop();awaitRoll=true;return;
                        }
                        c.with(e);
                    }
                }));
            if(!Arrays.equals(hits,new int[]{1,1,2,1,1,1}))throw new IOException("Fishing retrieval "+Arrays.toString(hits));
            return bytes;
        });
    }
    private static CodeBuilder event(CodeBuilder c,String state){
        return c.aload(0).ldc(state).invokestatic(HOOK,"stage",mt("("+ref(FISH)+"Ljava/lang/String;)Z"));
    }
}
