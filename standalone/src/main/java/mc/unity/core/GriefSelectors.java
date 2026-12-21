package mc.unity.core;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.targeting.TargetingConditions.Selector;

/** Vanilla selectors receive only the target. Scope the querying mob around the two AI selectors that read mobGriefing. */
public final class GriefSelectors {
    private record WithActor(Selector selector) implements Selector {
        public boolean test(LivingEntity target, ServerLevel level){return selector.test(target,level);}
    }
    private static final ScopedValue<LivingEntity> ACTOR=ScopedValue.newInstance();
    public static Selector wrap(Selector selector){return new WithActor(selector);}
    public static LivingEntity actor(){return ACTOR.isBound()?ACTOR.get():null;}
    public static boolean test(Selector selector,LivingEntity target,ServerLevel level,LivingEntity actor){
        if(!(selector instanceof WithActor withActor))return selector.test(target,level);
        return ScopedValue.where(ACTOR,actor).call(()->withActor.test(target,level));
    }
}
