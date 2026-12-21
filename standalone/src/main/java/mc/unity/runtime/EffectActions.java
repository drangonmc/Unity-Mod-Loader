package mc.unity.runtime;

import java.util.function.BooleanSupplier;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.damagesource.DamageSource;
import mc.unity.api.PluginHost;

/** Server-side changes with a caller-scoped cause, including nested operations by listeners. */
public final class EffectActions {
    private EffectActions(){}
    private static final ThreadLocal<String> CAUSE=new ThreadLocal<>();
    public static boolean caused(String reason,BooleanSupplier action){
        var previous=CAUSE.get();
        CAUSE.set(reason);
        try{return action.getAsBoolean();}
        finally{if(previous==null)CAUSE.remove();else CAUSE.set(previous);}
    }
    public static boolean commandAdd(LivingEntity entity,MobEffectInstance effect,Entity source){
        return caused("COMMAND",()->entity.addEffect(effect,source));
    }
    public static boolean commandRemove(LivingEntity entity,Holder<MobEffect> type){
        return caused("COMMAND",()->entity.removeEffect(type));
    }
    public static boolean commandClear(LivingEntity entity){return caused("COMMAND",entity::removeAllEffects);}
    public static int effect(LivingEntity entity,MobEffectInstance before,MobEffectInstance after,
                             Entity source,boolean clear,boolean expired){
        var h=SurvivalHooks.host(entity.level());
        if(h==null)return 0;
        if(before==null && after==null)return 0;
        String cause=expired?"EXPIRATION":CAUSE.get();
        if(cause==null)cause=source instanceof net.minecraft.world.entity.projectile.arrow.AbstractArrow?"ARROW":"UNKNOWN";
        int decision=h.effect(entity,before,after,source,cause,clear);
        var current=entity.getEffect((after==null?before:after).getEffect());
        return current==before?decision:-1;
    }
    public static PluginHost.Blast prime(Entity entity,float radius,boolean fire){
        var h=SurvivalHooks.host(entity.level());
        return h==null?new PluginHost.Blast(radius,fire):h.prime(entity,radius,fire);
    }
    public static void tnt(Level level,Entity entity,DamageSource damage,ExplosionDamageCalculator calculator,
                           double x,double y,double z,float radius,boolean fire,Level.ExplosionInteraction mode){
        var prime=prime(entity,radius,fire);
        if(prime!=null)level.explode(entity,damage,calculator,x,y,z,prime.radius(),prime.fire(),mode);
    }
}
