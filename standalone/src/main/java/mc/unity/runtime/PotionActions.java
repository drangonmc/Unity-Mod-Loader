package mc.unity.runtime;

import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.entity.projectile.throwableitemprojectile.*;
import net.minecraft.world.phys.*;

/** Keep the selected victims and strengths local to a single impact, even for reentrant listeners. */
public final class PotionActions {
    private PotionActions(){}
    public record Splash(List<LivingEntity> targets, Map<LivingEntity,Double> strengths) {
        public double apply(double normal,LivingEntity target){
            return strengths==null?normal:strengths.getOrDefault(target,0.0);
        }
    }
    public static Splash select(List<LivingEntity> nearby,ThrownSplashPotion raw,HitResult hit,AABB impact){
        var host=SurvivalHooks.host(raw.level());
        if(host==null || !host.potionListeners(false))return new Splash(nearby,null);
        double margin=ProjectileUtil.computeMargin(raw);
        var affected=new LinkedHashMap<LivingEntity,Double>();
        for(var entity:nearby){
            if(!entity.isAffectedByPotions())continue;
            double square=impact.distanceToSqr(entity.getBoundingBox().inflate(margin));
            if(square<16)affected.put(entity,1-Math.sqrt(square)/4);
        }
        var result=host.splash(raw,hit,affected);
        return new Splash(List.copyOf(result.keySet()),result);
    }
    public static boolean lingering(ServerLevel level,Entity cloud,ThrownLingeringPotion raw,HitResult hit){
        var host=SurvivalHooks.host(level);
        if(host!=null && (!host.lingering(raw,hit,cloud) || cloud.isRemoved()))return false;
        return level.addFreshEntity(cloud);
    }
    public static List<LivingEntity> affected(List<LivingEntity> nearby,AreaEffectCloud cloud,
            Map<Entity,Integer> victims,List<MobEffectInstance> effects,float radius){
        var host=SurvivalHooks.host(cloud.level());
        if(host==null || !host.potionListeners(true))return nearby;
        var allowed=new ArrayList<LivingEntity>();
        for(var entity:nearby){
            if(victims.containsKey(entity) || !entity.isAffectedByPotions() || effects.stream().noneMatch(entity::canBeAffected))continue;
            double dx=entity.getX()-cloud.getX(),dz=entity.getZ()-cloud.getZ();
            if(dx*dx+dz*dz<=radius*radius)allowed.add(entity);
        }
        return allowed.isEmpty()?List.of():host.affected(cloud,allowed);
    }
    public static boolean splashEffect(LivingEntity target,MobEffectInstance effect,Entity source){
        return EffectActions.caused("POTION_SPLASH",()->target.addEffect(effect,source));
    }
    public static boolean cloudEffect(LivingEntity target,MobEffectInstance effect,Entity source){
        return EffectActions.caused("AREA_EFFECT_CLOUD",()->target.addEffect(effect,source));
    }
}
