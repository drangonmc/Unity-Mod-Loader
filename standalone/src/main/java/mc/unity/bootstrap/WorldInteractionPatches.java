package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import static java.lang.constant.ConstantDescs.*;
import static mc.unity.bootstrap.Gameplay72Patches.*;

/** MC 26.2 interaction points shared by all plugins. Always keep the natural validation path first. */
final class WorldInteractionPatches {
    private static final ClassDesc EVENTS=ClassDesc.of("mc.unity.runtime.WorldInteractions");
    private static final String E="net/minecraft/world/entity/", WORLD="net/minecraft/world/level/",
        BLOCK=WORLD+"block/", LEVEL=WORLD+"Level", POS="net/minecraft/core/BlockPos",
        DIR="net/minecraft/core/Direction", STATE=BLOCK+"state/BlockState", ITEM_ROOT="net/minecraft/world/item/",
        DAMAGE="net/minecraft/world/damagesource/DamageSource", RESULT="net/minecraft/world/InteractionResult",
        HAND="net/minecraft/world/InteractionHand", HIT="net/minecraft/world/phys/BlockHitResult",
        CTX=ITEM_ROOT+"context/UseOnContext", VEHICLE=E+"vehicle/VehicleEntity",
        BOTTLE=E+"projectile/throwableitemprojectile/ThrownExperienceBottle";

    static void add(TransformPlan plan){
        vehicles(plan);
        placement(plan);
        terrain(plan);
        experience(plan);
        String arrow=E+"projectile/arrow/AbstractArrow";
        call(plan,arrow,"tryPickup",arrow,"getPickupItem",1,(c,i)->{
            var allow=c.newLabel();
            c.with(i).aload(0).aload(1).invokestatic(EVENTS,"arrow",mt("("+ref(ITEM)+ref(ENTITY)+ref(PLAYER)+")"+ref(ITEM)))
                .dup().invokevirtual(type(ITEM),"isEmpty",mt("()Z")).ifeq(allow).pop2().iconst_0().ireturn().labelBinding(allow);
        });
        for(boolean end:new boolean[]{false,true}){
            call(plan,BLOCK+(end?"EndPortalBlock":"NetherPortalBlock"),"entityInside",ENTITY,"setAsInsidePortal",1,(c,i)->{
                var ok=c.newLabel();var done=c.newLabel();
                c.aload(4).aload(3).loadConstant(end?1:0).invokestatic(EVENTS,"enter",mt("("+ref(ENTITY)+ref(POS)+"Z)Z"))
                    .ifne(ok).pop2().pop().goto_(done).labelBinding(ok).with(i).labelBinding(done);
            });
        }
        String creeper=E+"monster/Creeper";
        call(plan,creeper,"thunderHit",E+"monster/Monster","thunderHit",1,(c,i)->{
            var ok=c.newLabel();
            c.with(i).aload(0).aload(2).invokestatic(EVENTS,"power",mt("("+ref(creeper)+ref(E+"LightningBolt")+")Z"))
                .ifne(ok).return_().labelBinding(ok);
        });
    }
    private static void vehicles(TransformPlan plan){
        call(plan,VEHICLE,"hurtServer",VEHICLE,"getHurtDir",1,(c,i)->{
            var ok=c.newLabel();
            c.aload(0).aload(2).fload(3).invokestatic(EVENTS,"damage",mt("("+ref(VEHICLE)+ref(DAMAGE)+"F)F"))
                .fstore(3).fload(3).fconst_0().fcmpl().ifge(ok).pop2().iconst_0().ireturn().labelBinding(ok).with(i);
        });
        for(String method:new String[]{"destroy","discard"})
            call(plan,VEHICLE,"hurtServer",VEHICLE,method,1,(c,i)->{
                var ok=c.newLabel();
                c.aload(0).aload(2).invokestatic(EVENTS,"destroy",mt("("+ref(VEHICLE)+ref(DAMAGE)+")Z")).ifne(ok);
                if(method.equals("destroy"))c.pop2();
                c.pop().iconst_1().ireturn().labelBinding(ok).with(i);
            });
    }
    private static void placement(TransformPlan plan){
        for(String item:new String[]{"BoatItem","MinecartItem","ArmorStandItem"}){
            boolean boat=item.equals("BoatItem"),armor=item.equals("ArmorStandItem");
            call(plan,ITEM_ROOT+item,boat?"use":"useOn",boat?LEVEL:SERVER,armor?"addFreshEntityWithPassengers":"addFreshEntity",1,(c,i)->{
                var ok=c.newLabel();
                c.dup();
                if(boat)c.aload(2).aload(3).aload(5).checkcast(type(HIT)).invokestatic(EVENTS,"boat",
                    mt("("+ref(ENTITY)+ref(PLAYER)+ref(HAND)+ref(HIT)+")Z"));
                else c.aload(1).invokestatic(EVENTS,"place",mt("("+ref(ENTITY)+ref(CTX)+")Z"));
                c.ifne(ok).pop2().getstatic(type(RESULT),"FAIL",type(RESULT+"$Fail")).areturn().labelBinding(ok).with(i);
                if(!armor){
                    var admitted=c.newLabel();
                    c.dup().ifne(admitted).pop().getstatic(type(RESULT),"FAIL",type(RESULT+"$Fail")).areturn().labelBinding(admitted);
                }
            });
        }
        call(plan,E+"Bucketable","bucketMobPickup",E+"Bucketable","saveToBucketTag",1,(c,i)->{
            var ok=c.newLabel();
            c.with(i).aload(0).aload(1).aload(2).aload(4)
                .invokestatic(EVENTS,"fill",mt("("+ref(PLAYER)+ref(HAND)+ref(LIVING)+ref(ITEM)+")Z"))
                .ifne(ok).getstatic(type(RESULT),"FAIL",type(RESULT+"$Fail"))
                .invokestatic(ClassDesc.of("java.util.Optional"),"of",mt("(Ljava/lang/Object;)Ljava/util/Optional;"))
                .areturn().labelBinding(ok);
        });
    }
    private static void terrain(TransformPlan plan){
        String door=E+"ai/goal/BreakDoorGoal",mode="net/minecraft/server/level/ServerPlayerGameMode";
        call(plan,door,"tick",LEVEL,"removeBlock",1,(c,i)->{
            var ok=c.newLabel();
            c.aload(0).getfield(type(door),"mob",type(MOB)).aload(0).getfield(type(door),"doorPos",type(POS))
                .invokestatic(EVENTS,"door",mt("("+ref(MOB)+ref(POS)+")Z"))
                .ifne(ok).pop2().pop().aload(0).invokevirtual(type(door),"start",mt("()V")).return_().labelBinding(ok).with(i);
        });
        call(plan,E+"animal/golem/SnowGolem","aiStep",LEVEL,"setBlockAndUpdate",1,(c,i)->
            c.aload(0).invokestatic(EVENTS,"snow",mt("("+ref(LEVEL)+ref(POS)+ref(STATE)+ref(ENTITY)+")Z")));
        plan.add(mode,TransformPlan.Stage.PLUGIN_API,12,"Bukkit block damage","start destroying",(cf,m)->{
            int[] hits={0};
            var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(method->method.methodName().equalsString("handleBlockBreakAction"),(c,e)->{
                c.with(e);
                if(e instanceof InvokeInstruction i && i.owner().asInternalName().equals(STATE) &&
                        i.name().equalsString("getDestroyProgress") && ++hits[0]==1){
                    var allowed=c.newLabel();
                    c.aload(0).getfield(type(mode),"player",type(SP)).aload(1).aload(3)
                        .invokestatic(EVENTS,"damageBlock",mt("(F"+ref(SP)+ref(POS)+ref(DIR)+")F"))
                        .dup().ldc(Float.NEGATIVE_INFINITY).fcmpg().ifne(allowed).pop().return_().labelBinding(allowed);
                }
            }));
            if(hits[0]!=2)throw new IOException("Missing mining start/stop pair "+hits[0]);
            return bytes;
        });
    }
    private static void experience(TransformPlan plan){
        plan.add(BOTTLE,TransformPlan.Stage.PLUGIN_API,12,"Bukkit experience bottle","before payout",(cf,m)->{
            int[] hits={0,0};
            var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(method->method.methodName().equalsString("onHit"),
                new CodeTransform(){
                    int level=-1,id,pos,color;
                    public void accept(CodeBuilder c,CodeElement e){
                        if(e instanceof InvokeInstruction i && i.owner().asInternalName().equals(SERVER) && i.name().equalsString("levelEvent")){
                            hits[0]++;
                            level=c.allocateLocal(TypeKind.REFERENCE);pos=c.allocateLocal(TypeKind.REFERENCE);
                            id=c.allocateLocal(TypeKind.INT);color=c.allocateLocal(TypeKind.INT);
                            c.istore(color).astore(pos).istore(id).astore(level);
                            return;
                        }
                        if(e instanceof StoreInstruction st && st.typeKind()==TypeKind.INT && level>=0){
                            hits[1]++;
                            c.aload(0).aload(1).aload(level).iload(id).aload(pos).iload(color).invokestatic(EVENTS,"bottle",
                                mt("(I"+ref(BOTTLE)+"Lnet/minecraft/world/phys/HitResult;"+ref(SERVER)+"I"+ref(POS)+"I)I"));
                        }
                        c.with(e);
                    }
                }));
            if(hits[0]!=1||hits[1]!=1)throw new IOException("Changed experience bottle payout");
            return bytes;
        });
    }
}
