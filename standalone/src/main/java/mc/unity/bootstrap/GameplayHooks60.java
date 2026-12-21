package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.*;
import static java.lang.constant.ConstantDescs.*;

final class GameplayHooks60 {
    private static final ClassDesc STACK=ClassDesc.of("net.minecraft.world.item.ItemStack");
    private static final ClassDesc PLAYER=ClassDesc.of("net.minecraft.server.level.ServerPlayer");
    private static final ClassDesc LEVEL=ClassDesc.of("net.minecraft.server.level.ServerLevel");
    private static final ClassDesc ENTITY=ClassDesc.of("net.minecraft.world.entity.Entity");
    private static final ClassDesc RULES=ClassDesc.of("net.minecraft.world.level.gamerules.GameRules");
    private static final ClassDesc RULE=ClassDesc.of("net.minecraft.world.level.gamerules.GameRule");

    static void add(TransformPlan plan) {
        var snapshot=ClassDesc.of("mc.unity.adapter.neoforge.HandBreak");
        plan.add("net/minecraft/world/item/ItemStack",TransformPlan.Stage.EXTENSIONS, 42,"NeoForge item durability","hand stack consumed",(cf,model)->{
            int[] matches={0,0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(
                m->m.methodName().equalsString("applyDamage") && m.methodTypeSymbol().equals(
                    MethodTypeDesc.of(CD_void,CD_int,PLAYER,ClassDesc.of("java.util.function.Consumer"))),
                new CodeTransform(){
                    int pending;
                    public void atStart(CodeBuilder b){
                        pending=b.allocateLocal(TypeKind.REFERENCE);
                        b.aload(0).iload(1).aload(2).invokestatic(snapshot,"before",MethodTypeDesc.of(snapshot,STACK,CD_int,PLAYER)).astore(pending);
                        matches[0]++;
                    }
                    public void accept(CodeBuilder b,CodeElement e){
                        b.with(e);
                        if(e instanceof InvokeInstruction call && call.owner().asInternalName().equals("java/util/function/Consumer")
                                && call.name().equalsString("accept") && call.typeSymbol().equals(MethodTypeDesc.of(CD_void,CD_Object))){
                            b.aload(pending).aload(0).aload(2).invokestatic(snapshot,"after",MethodTypeDesc.of(CD_void,snapshot,STACK,PLAYER));
                            matches[1]++;
                        }
                    }
                }));
            if(matches[0]!=1 || matches[1]!=1)throw new IOException("Changed hand durability callback");
            return bytes;
        });
        String entity="world/entity/";
        for(String name:List.of("Mob","animal/allay/Allay","animal/golem/SnowGolem","monster/piglin/Piglin","boss/wither/WitherBoss"))
            grief(plan,entity+name,"this",1);
        grief(plan,entity+"monster/Ravager","this",2);
        grief(plan,"server/level/ServerLevel","source",1);
        grief(plan,entity+"LivingEntity","killer",1);
        grief(plan,entity+"ai/behavior/HarvestFarmland","body",1);
        grief(plan,"world/level/block/CropBlock","entity",1);
        grief(plan,"world/level/block/TurtleEggBlock","entity",1);
        grief(plan,entity+"projectile/Projectile","owner",1);
        grief(plan,entity+"projectile/hurtingprojectile/SmallFireball","owner",1);
        grief(plan,entity+"projectile/hurtingprojectile/LargeFireball","getOwner()",1);
        grief(plan,entity+"ai/goal/EatBlockGoal",".mob",2);
        grief(plan,entity+"ai/goal/RemoveBlockGoal",".removerMob",1);
        grief(plan,entity+"animal/fox/Fox$FoxEatBerriesGoal",".this$0",1);
        grief(plan,entity+"animal/rabbit/Rabbit$RaidGardenGoal",".rabbit",1);
        grief(plan,entity+"monster/EnderMan$EndermanLeaveBlockGoal",".enderman",1);
        grief(plan,entity+"monster/EnderMan$EndermanTakeBlockGoal",".enderman",1);
        grief(plan,entity+"monster/Silverfish$SilverfishMergeWithStoneGoal",".mob",1);
        grief(plan,entity+"monster/Silverfish$SilverfishWakeUpFriendsGoal",".silverfish",1);
        grief(plan,entity+"monster/illager/Evoker$EvokerWololoSpellGoal",".this$0",1);
        grief(plan,entity+"ai/goal/BreakDoorGoal",".mob",1);
        grief(plan,entity+"boss/enderdragon/EnderDragon","this",1);
        grief(plan,entity+"monster/cubemob/SulfurCube","this",1);
        grief(plan,"world/level/block/FarmlandBlock","entity",1);
        grief(plan,"world/level/block/PitcherCropBlock","entity",1);
        grief(plan,"world/level/block/PowderSnowBlock","e",1);
        grief(plan,"world/effect/WeavingMobEffect","mob",1);
        for(String ai:List.of(entity+"animal/goat/GoatAi",entity+"animal/nautilus/NautilusAi")){
            grief(plan,ai,"targetingActor",1);
            scopeTargeting(plan,"net/minecraft/"+ai);
        }
        var conditions=ClassDesc.of("net.minecraft.world.entity.ai.targeting.TargetingConditions");
        var selector=conditions.nested("Selector");
        var living=ClassDesc.of("net.minecraft.world.entity.LivingEntity");
        plan.add(conditions.descriptorString().substring(1,conditions.descriptorString().length()-1),TransformPlan.Stage.EXTENSIONS, 43,
            "Entity griefing","selector actor",(cf,model)->{
                int[] hits={0};
                var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("test") &&
                    m.methodTypeSymbol().equals(MethodTypeDesc.of(CD_boolean,LEVEL,living,living)),(b,e)->{
                    if(e instanceof InvokeInstruction call && call.owner().asSymbol().equals(selector) && call.name().equalsString("test")
                            && call.typeSymbol().equals(MethodTypeDesc.of(CD_boolean,living,LEVEL))){
                        hits[0]++;b.aload(2).invokestatic(ClassDesc.of("mc.unity.core.GriefSelectors"),"test",MethodTypeDesc.of(CD_boolean,selector,living,LEVEL,living));
                    }else b.with(e);
                }));
                if(hits[0]!=1)throw new IOException("Changed vanilla targeting predicate");return bytes;
            });
        grief(plan,entity+"item/ItemEntity","damageSource",1);
        grief(plan,entity+"decoration/ArmorStand","damageSource",1);
        grief(plan,entity+"decoration/BlockAttachedEntity","damageSource",1);
        grief(plan,entity+"vehicle/VehicleEntity","explosionOwner",1);
        grief(plan,"world/level/ServerExplosion","explosionSource",2);
    }

    private static void scopeTargeting(TransformPlan plan,String ai){
        var conditions=ClassDesc.of("net.minecraft.world.entity.ai.targeting.TargetingConditions");
        var selector=conditions.nested("Selector");
        plan.add(ai,TransformPlan.Stage.EXTENSIONS, 43,"Entity griefing","attach selector actor",(cf,model)->{
            int[] hits={0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("<clinit>"),(b,e)->{
                if(e instanceof InvokeInstruction call && call.owner().asSymbol().equals(conditions) && call.name().equalsString("selector")
                        && call.typeSymbol().equals(MethodTypeDesc.of(conditions,selector))){
                    hits[0]++;b.invokestatic(ClassDesc.of("mc.unity.core.GriefSelectors"),"wrap",MethodTypeDesc.of(selector,selector));
                }
                b.with(e);
            }));
            if(hits[0]!=1)throw new IOException("Changed AI selector registration "+ai);return bytes;
        });
    }
    private static void grief(TransformPlan plan,String target,String actor,int expected){
        plan.add("net/minecraft/"+target,TransformPlan.Stage.EXTENSIONS, 42,"NeoForge entity griefing","mobGriefing with entity context",(cf,model)->{
            int[] matches={0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethods(m->true,(method,element)->{
                if(!(element instanceof CodeModel code)){method.with(element);return;}
                var ins=code.elementStream().filter(Instruction.class::isInstance).map(Instruction.class::cast).toList();
                var starts=new HashSet<Integer>();
                for(int i=1;i+1<ins.size();i++){
                    if(!(ins.get(i) instanceof FieldInstruction f) || f.opcode()!=Opcode.GETSTATIC ||
                            !f.owner().asSymbol().equals(RULES) || !f.name().equalsString("MOB_GRIEFING"))continue;
                    if(!(ins.get(i-1) instanceof InvokeInstruction prev) || !prev.name().equalsString("getGameRules") ||
                       !prev.owner().asSymbol().equals(LEVEL) || !prev.typeSymbol().equals(MethodTypeDesc.of(RULES)) ||
                       !(ins.get(i+1) instanceof InvokeInstruction next) || !next.owner().asSymbol().equals(RULES) ||
                       !next.name().equalsString("get") || !next.typeSymbol().equals(MethodTypeDesc.of(CD_Object,RULE)))
                        throw new IllegalStateException("Changed mob griefing rule in "+target);
                    starts.add(i-1);
                }
                if(starts.isEmpty()){method.with(element);return;}
                matches[0]+=starts.size();
                int[] pc={0}, levelSlot={-1};
                method.transformCode(code,(b,e)->{
                    if(!(e instanceof Instruction)){b.with(e);return;}
                    int index=pc[0]++;
                    if(starts.contains(index)){
                        if(levelSlot[0]<0)levelSlot[0]=b.allocateLocal(TypeKind.REFERENCE);
                        b.dup().astore(levelSlot[0]);
                    }
                    b.with(e); // Leave the original rule read and its invocation targets available to other transformers.
                    if(starts.contains(index-2)){
                        b.aload(levelSlot[0]);
                        if(actor.equals("targetingActor")){
                            b.invokestatic(ClassDesc.of("mc.unity.core.GriefSelectors"),"actor",MethodTypeDesc.of(ClassDesc.of("net.minecraft.world.entity.LivingEntity")));
                        }else if(actor.equals("damageSource")){
                            b.aload(2).invokevirtual(ClassDesc.of("net.minecraft.world.damagesource.DamageSource"),"getEntity",MethodTypeDesc.of(ENTITY));
                        }else if(actor.equals("explosionOwner") || actor.equals("explosionSource")){
                            b.aload(actor.equals("explosionOwner")?1:0).invokeinterface(ClassDesc.of("net.minecraft.world.level.Explosion"),
                                "getIndirectSourceEntity",MethodTypeDesc.of(ClassDesc.of("net.minecraft.world.entity.LivingEntity")));
                        }else if(actor.equals("getOwner()")){
                            b.aload(0).invokevirtual(ClassDesc.of("net.minecraft.world.entity.projectile.Projectile"),"getOwner",MethodTypeDesc.of(ENTITY));
                        }else if(actor.startsWith(".")){
                            var field=ins.stream().filter(FieldInstruction.class::isInstance).map(FieldInstruction.class::cast)
                                .filter(f->f.opcode()==Opcode.GETFIELD && f.name().equalsString(actor.substring(1))).findFirst().orElseThrow();
                            b.aload(0).with(field);
                        }else{
                            int slot=code.elementStream().filter(LocalVariable.class::isInstance).map(LocalVariable.class::cast)
                                .filter(v->v.name().equalsString(actor)).mapToInt(LocalVariable::slot).distinct().reduce((a,c)->{
                                    throw new IllegalStateException("Ambiguous entity actor in "+target);
                                }).orElseThrow();
                            b.aload(slot);
                        }
                        b.invokestatic(ClassDesc.of("net.neoforged.neoforge.event.EventHooks"),"unityMobGriefing",
                            MethodTypeDesc.of(CD_Object,CD_Object,LEVEL,ENTITY));
                    }
                });
            }));
            if(matches[0]!=expected)throw new IOException("Expected "+expected+" griefing queries in "+target+", found "+matches[0]);
            return bytes;
        });
    }
}
