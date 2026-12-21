package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import static java.lang.constant.ConstantDescs.*;

/** These call sites run after vanilla validates the action but before the corresponding write. */
final class SurvivalPatches {
    private static final String ENTITY="net/minecraft/world/entity/Entity", LIVING="net/minecraft/world/entity/LivingEntity",
        ITEM="net/minecraft/world/entity/item/ItemEntity",STACK="net/minecraft/world/item/ItemStack",
        LEVEL="net/minecraft/world/level/Level",SERVER="net/minecraft/server/level/ServerLevel",
        SP="net/minecraft/server/level/ServerPlayer",BLOCK="net/minecraft/world/level/block/",
        STATE=BLOCK+"state/BlockState", POS="net/minecraft/core/BlockPos",
        FOOD="net/minecraft/world/food/FoodData", PROPS="net/minecraft/world/food/FoodProperties",
        WEATHER="net/minecraft/world/level/saveddata/WeatherData", MC="net/minecraft/server/MinecraftServer";
    private static final ClassDesc HOOK=ClassDesc.of("mc.unity.runtime.SurvivalHooks");
    private static String t(String cls){return "L"+cls+";";}
    private static MethodTypeDesc mt(String desc){return MethodTypeDesc.ofDescriptor(desc);}
    private static void guard(CodeBuilder c,boolean bool){
        var ok=c.newLabel();
        c.ifne(ok);
        if(bool)c.iconst_0().ireturn();else c.return_();
        c.labelBinding(ok);
    }
    static void add(TransformPlan plan){
        Gameplay72Patches.entry(plan,ITEM,"merge","("+t(ITEM)+t(STACK)+t(ITEM)+t(STACK)+")V",
            c->guard(c.aload(0).aload(1).aload(2).aload(3).invokestatic(HOOK,"merge",
                mt("("+t(ITEM)+t(STACK)+t(ITEM)+t(STACK)+")Z")),false));
        Gameplay72Patches.entry(plan,BLOCK+"entity/HopperBlockEntity","addItem","(Lnet/minecraft/world/Container;"+t(ITEM)+")Z",
            c->guard(c.aload(0).aload(1).invokestatic(HOOK,"collect",mt("(Lnet/minecraft/world/Container;"+t(ITEM)+")Z")),true));
        Gameplay72Patches.entry(plan,ENTITY,"removeVehicle","()V",c->guard(c.aload(0)
            .invokestatic(HOOK,"dismount",mt("("+t(ENTITY)+")Z")),false));
        plan.add(ENTITY,TransformPlan.Stage.PLUGIN_API,9,"Shared mounts","before riding",(cf,model)->{
            int[] hits={0,0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->
                m.methodName().equalsString("startRiding") && m.methodType().equalsString("("+t(ENTITY)+"ZZ)Z"),
                (c,e)->{
                    if(e instanceof InvokeInstruction i && i.owner().asInternalName().equals(ENTITY)){
                        if(i.name().equalsString("isPassenger")){
                            hits[0]++;
                            var yes=c.newLabel();
                            c.dup().aload(1).invokestatic(HOOK,"mount",mt("("+t(ENTITY)+t(ENTITY)+")Z"))
                                .ifne(yes).pop().iconst_0().ireturn().labelBinding(yes);
                        }
                        if(i.name().equalsString("stopRiding")){
                            hits[1]++;
                            var left=c.newLabel();
                            c.with(e).aload(0).invokevirtual(ClassDesc.ofInternalName(ENTITY),"isPassenger",mt("()Z"))
                                .ifeq(left).iconst_0().ireturn().labelBinding(left);
                            return;
                        }
                    }
                    c.with(e);
                }));
            if(hits[0]!=1||hits[1]!=1)throw new IOException("Unexpected mount validation "+java.util.Arrays.toString(hits));
            return bytes;
        });
        Gameplay72Patches.entry(plan,STACK,"applyDamage","(I"+t(SP)+"Ljava/util/function/Consumer;)V",c->{
            var ok=c.newLabel();
            c.aload(0).iload(1).aload(2).invokestatic(HOOK,"durability",mt("("+t(STACK)+"I"+t(SP)+")I"))
                .istore(1).iload(1).ifge(ok).return_().labelBinding(ok);
        });
        Gameplay72Patches.entry(plan,ENTITY,"igniteForTicks","(I)V",c->{
            var ok=c.newLabel();
            c.aload(0).iload(1).invokestatic(HOOK,"ignite",mt("("+t(ENTITY)+"I)I")).istore(1)
                .iload(1).ifne(ok).return_().labelBinding(ok);
        });
        Gameplay72Patches.call(plan,LIVING,"completeUsingItem",STACK,"finishUsingItem",1,(c,i)->
            c.invokestatic(ClassDesc.of("mc.unity.adapter.common.InteractionEvents"),"finish",i.typeSymbol().insertParameterTypes(0,ClassDesc.ofInternalName(STACK))));
        Gameplay72Patches.call(plan,PROPS,"onConsume",FOOD,"eat",1,(c,i)->
            c.aload(2).aload(3).invokestatic(HOOK,"eat",mt("("+t(FOOD)+t(PROPS)+t(LIVING)+t(STACK)+")V")));
        plan.add(FOOD,TransformPlan.Stage.PLUGIN_API,9,"Food level","exhaustion",(cf,model)->{
            int[] hits={0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("tick"),(c,e)->{
                if(e instanceof FieldInstruction f && f.opcode()==Opcode.PUTFIELD && f.name().equalsString("foodLevel")){
                    hits[0]++;c.aload(1).invokestatic(HOOK,"exhaustion",mt("(I"+t(SP)+")I"));
                }
                c.with(e);
            }));
            if(hits[0]!=1)throw new IOException("Changed exhaustion branch "+hits[0]);
            return bytes;
        });
        Gameplay72Patches.call(plan,BLOCK+"LeavesBlock","randomTick",BLOCK+"LeavesBlock","decaying",1,(c,i)->
            c.with(i).aload(2).aload(3).invokestatic(HOOK,"decay",mt("(Z"+t(SERVER)+t(POS)+")Z")));
        Gameplay72Patches.call(plan,BLOCK+"FarmlandBlock","randomTick",SERVER,"setBlock",2,(c,i)->
            c.invokestatic(HOOK,"moisture",i.typeSymbol().insertParameterTypes(0,ClassDesc.ofInternalName(SERVER))));
        Gameplay72Patches.call(plan,BLOCK+"IceBlock","melt",LEVEL,"removeBlock",1,(c,i)->
            c.invokestatic(HOOK,"evaporate",i.typeSymbol().insertParameterTypes(0,ClassDesc.ofInternalName(LEVEL))));
        Gameplay72Patches.call(plan,BLOCK+"IceBlock","melt",LEVEL,"setBlockAndUpdate",1,(c,i)->
            c.invokestatic(HOOK,"melt",i.typeSymbol().insertParameterTypes(0,ClassDesc.ofInternalName(LEVEL))));
        // Neighbour dispatch happens in melt with the accepted, possibly substituted state.
        Gameplay72Patches.call(plan,BLOCK+"IceBlock","melt",LEVEL,"neighborChanged",1,(c,i)->c.pop2().pop2());
        Gameplay72Patches.entry(plan,MC,"setWeatherParameters","(IIZZ)V",c->guard(
            c.aload(0).iload(3).iload(4).invokestatic(HOOK,"rainCommand",mt("("+t(MC)+"ZZ)Z")),false));
        for(boolean sleep:new boolean[]{false,true})for(boolean thunder:new boolean[]{false,true})
            Gameplay72Patches.call(plan,SERVER,sleep?"resetWeatherCycle":"advanceWeatherCycle",WEATHER,
                thunder?"setThundering":"setRaining",1,(c,i)->c.aload(0).loadConstant(thunder?1:0).loadConstant(sleep?1:0)
                    .invokestatic(HOOK,"weather",mt("("+t(WEATHER)+"Z"+t(SERVER)+"ZZ)V")));
        String listener="net/minecraft/server/network/ServerGamePacketListenerImpl";
        plan.add(listener,TransformPlan.Stage.PLUGIN_API,9,"Hand swap","off hand selection",(cf,model)->{
            int[] hits={0};
            var bytes=cf.transformClass(model,ClassTransform.transformingMethodBodies(m->m.methodName().equalsString("handlePlayerAction"),
                new CodeTransform(){
                    boolean first;
                    public void accept(CodeBuilder c,CodeElement e){
                        if(e instanceof FieldInstruction f && f.opcode()==Opcode.GETSTATIC && f.name().equalsString("OFF_HAND") && !first){
                            hits[0]++;first=true;
                            var proceed=c.newLabel();
                            c.dup().invokestatic(HOOK,"swap",mt("("+t(SP)+")Z")).ifeq(proceed).pop().return_().labelBinding(proceed);
                        }
                        c.with(e);
                    }
                }));
            if(hits[0]!=1)throw new IOException("Missing swap branch");
            return bytes;
        });
    }
}