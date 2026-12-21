package mc.unity.bootstrap;

import java.io.IOException;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import static mc.unity.bootstrap.Gameplay72Patches.*;

/** Keep the platform damage path and vanilla effect duration/strength calculation on the original stack. */
final class PotionPatches {
    private static final String POTION="net/minecraft/world/entity/projectile/throwableitemprojectile/",
        SPLASH=POTION+"ThrownSplashPotion",CLOUD="net/minecraft/world/entity/AreaEffectCloud",
        LEVEL="net/minecraft/world/level/Level",HIT="net/minecraft/world/phys/HitResult";
    private static final ClassDesc HOOK=ClassDesc.of("mc.unity.runtime.PotionActions");
    static void add(TransformPlan plan){
        var targets=HOOK.nested("Splash");
        plan.add(SPLASH,TransformPlan.Stage.PLUGIN_API,12,"Bukkit splash potions","select and scale",(cf,m)->{
            int[] hits={0,0};
            var bytes=cf.transformClass(m,ClassTransform.transformingMethodBodies(method->method.methodName().equalsString("onHitAsPotion"),
                new CodeTransform(){
                    int selected=-1;
                    public void accept(CodeBuilder c,CodeElement e){
                        c.with(e);
                        if(e instanceof InvokeInstruction i && i.name().equalsString("getEntitiesOfClass") &&
                                i.owner().asInternalName().equals(LEVEL)){
                            hits[0]++;
                            selected=c.allocateLocal(TypeKind.REFERENCE);
                            c.aload(0).aload(3).aload(7).invokestatic(HOOK,"select",
                                mt("(Ljava/util/List;"+ref(SPLASH)+ref(HIT)+"Lnet/minecraft/world/phys/AABB;)"+targets.descriptorString()))
                                .dup().astore(selected).invokevirtual(targets,"targets",mt("()Ljava/util/List;"));
                        }
                        if(e instanceof Instruction op && op.opcode()==Opcode.DSUB && selected>=0){
                            hits[1]++;
                            int value=c.allocateLocal(TypeKind.DOUBLE);
                            c.dstore(value).aload(selected).dload(value).aload(13)
                                .invokevirtual(targets,"apply",mt("(D"+ref(LIVING)+")D"));
                        }
                    }
                }));
            if(hits[0]!=1 || hits[1]!=1)throw new IOException("Changed splash potion targets "+java.util.Arrays.toString(hits));
            return bytes;
        });
        String lingering=POTION+"ThrownLingeringPotion";
        call(plan,lingering,"onHitAsPotion",SERVER,"addFreshEntity",1,(c,i)->c.aload(0).aload(3)
            .invokestatic(HOOK,"lingering",mt("("+ref(SERVER)+ref(ENTITY)+ref(lingering)+ref(HIT)+")Z")));
        call(plan,CLOUD,"serverTick",LEVEL,"getEntitiesOfClass",1,(c,i)->c.with(i).aload(0).aload(0)
            .getfield(type(CLOUD),"victims",ClassDesc.of("java.util.Map")).aload(5).fload(4)
            .invokestatic(HOOK,"affected",mt("(Ljava/util/List;"+ref(CLOUD)+"Ljava/util/Map;Ljava/util/List;F)Ljava/util/List;")));
        for(boolean cloud:new boolean[]{false,true}){
            call(plan,cloud?CLOUD:SPLASH,cloud?"serverTick":"onHitAsPotion",LIVING,"addEffect",1,(c,i)->
                c.invokestatic(HOOK,cloud?"cloudEffect":"splashEffect",i.typeSymbol().insertParameterTypes(0,type(LIVING))));
        }
    }
}
