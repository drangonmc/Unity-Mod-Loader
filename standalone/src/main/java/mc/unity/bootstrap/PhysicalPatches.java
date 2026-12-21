package mc.unity.bootstrap;
import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.*;
import static mc.unity.bootstrap.Gameplay72Patches.*;

/** Player and non-player interactions restricted to the corresponding vanilla action. */
final class PhysicalPatches {
    private static final ClassDesc HOOK=ClassDesc.of("mc.unity.runtime.PhysicalActions");
    private static final String WORLD="net/minecraft/world/",LEVEL=WORLD+"level/Level",BLOCK=WORLD+"level/block/",
        POS="net/minecraft/core/BlockPos",HAND=WORLD+"InteractionHand",RESULT=WORLD+"InteractionResult",
        LEASH=WORLD+"entity/Leashable";
    static void add(TransformPlan plan){
        for(boolean weighted:new boolean[]{false,true}){
            String owner=BLOCK+(weighted?"WeightedPressurePlateBlock":"PressurePlateBlock");
            call(plan,owner,"getSignalStrength",owner,"getEntityCount",1,(c,i)->c.aload(2).loadConstant(weighted?1:0)
                .invokestatic(HOOK,"count",i.typeSymbol().insertParameterTypes(3,type(POS),ConstantDescs.CD_boolean)));
        }
        call(plan,BLOCK+"TripWireBlock","checkPressed",ENTITY,"isIgnoringBlockTriggers",1,(c,i)->c.aload(1).aload(2).iload(5)
            .invokestatic(HOOK,"trip",mt("("+ref(ENTITY)+ref(LEVEL)+ref(POS)+"Z)Z")));
        call(plan,BLOCK+"RedStoneOreBlock","stepOn",BLOCK+"RedStoneOreBlock","interact",1,(c,i)->{
            var ok=c.newLabel();var done=c.newLabel();
            c.aload(4).aload(2).invokestatic(HOOK,"physical",mt("("+ref(ENTITY)+ref(POS)+")Z"))
                .ifne(ok).pop2().pop().goto_(done).labelBinding(ok).with(i).labelBinding(done);
        });
        for(var animal:List.of("wolf/Wolf","feline/Cat","parrot/Parrot")){
            call(plan,WORLD+"entity/animal/"+animal,animal.endsWith("Parrot")?"mobInteract":"tryToTame",
                "net/minecraft/util/RandomSource","nextInt",1,(c,i)->c.with(i).aload(0).aload(1)
                    .invokestatic(HOOK,"roll",mt("(I"+ref(LIVING)+ref(PLAYER)+")I")));
        }
        for(boolean enabled:new boolean[]{false,true})
            entry(plan,enabled?PLAYER:LIVING,enabled?"startFallFlying":"stopFallFlying","()V",c->{
                var go=c.newLabel();c.aload(0).loadConstant(enabled?1:0).invokestatic(HOOK,"glide",mt("("+ref(LIVING)+"Z)Z"))
                    .ifne(go).return_().labelBinding(go);
            });
        call(plan,LIVING,"updateFallFlying",LIVING,"setSharedFlag",1,(c,i)->{
            var go=c.newLabel();c.aload(0).iconst_0().invokestatic(HOOK,"glide",mt("("+ref(LIVING)+"Z)Z"))
                .ifne(go).pop2().pop().return_().labelBinding(go).with(i);
        });
        call(plan,ENTITY,"thunderHit",ENTITY,"igniteForSeconds",1,(c,i)->c.aload(2)
            .invokestatic(HOOK,"light",mt("("+ref(ENTITY)+"F"+ref(ENTITY)+")V")));
        call(plan,WORLD+"entity/projectile/arrow/AbstractArrow","onHitEntity",ENTITY,"igniteForSeconds",1,(c,i)->c.aload(0)
            .invokestatic(HOOK,"light",mt("("+ref(ENTITY)+"F"+ref(ENTITY)+")V")));
        leads(plan);
    }
    private static void leads(TransformPlan plan){
        var bind=mt("("+ref(LEASH)+ref(ENTITY)+ref(PLAYER)+ref(HAND)+")Z");
        var unbind=mt("("+ref(LEASH)+ref(PLAYER)+ref(HAND)+"Z)Z");
        plan.add(ENTITY,TransformPlan.Stage.PLUGIN_API,15,"Leads","attach and detach",(cf,m)->{
            int[] hits={0,0,0,0};
            var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(method->method.methodName().equalsString("interact"),(c,e)->{
                if(e instanceof InvokeInstruction i && i.owner().asInternalName().equals(LEASH)){
                    if(i.name().equalsString("isLeashed")){
                        hits[0]++;
                        var ok=c.newLabel();
                        c.dup().aload(1).aload(1).aload(2).invokestatic(HOOK,"tie",bind).ifne(ok)
                            .pop().getstatic(type(RESULT),"FAIL",type(RESULT+"$Fail")).areturn().labelBinding(ok);
                    }else if(i.name().equalsString("setLeashedTo") && ++hits[1]==1){
                        int flag=c.allocateLocal(TypeKind.INT);
                        var ok=c.newLabel();
                        c.istore(flag).dup2().aload(1).aload(2).invokestatic(HOOK,"tie",bind).ifne(ok)
                            .pop2().getstatic(type(RESULT),"FAIL",type(RESULT+"$Fail")).areturn()
                            .labelBinding(ok).iload(flag);
                    }else if(i.name().equalsString("dropLeash") || i.name().equalsString("removeLeash")){
                        boolean drop=i.name().equalsString("dropLeash");
                        hits[drop?2:3]++;
                        var ok=c.newLabel();
                        c.aload(1).aload(2).loadConstant(drop?1:0).invokestatic(HOOK,"release",unbind)
                            .ifne(ok).getstatic(type(RESULT),"FAIL",type(RESULT+"$Fail")).areturn().labelBinding(ok);
                        return;
                    }
                }
                c.with(e);
            }));
            if(!Arrays.equals(hits,new int[]{1,2,2,1}))throw new IOException("Leash paths "+Arrays.toString(hits));
            return bytes;
        });
        for(String cause:List.of("tickLeash","leashTooFarBehaviour")){
            boolean distance=cause.equals("leashTooFarBehaviour");
            for(String action:distance?List.of("dropLeash"):List.of("removeLeash","dropLeash")){
                call(plan,LEASH,cause,LEASH,action,1,(c,i)->c.loadConstant(action.equals("dropLeash")?1:0).loadConstant(distance?1:0)
                    .invokestatic(HOOK,"automatic",mt("("+ref(LEASH)+"ZZ)V")));
            }
        }
    }
}
