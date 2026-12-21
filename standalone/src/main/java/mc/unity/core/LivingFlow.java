package mc.unity.core;

import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.Level;

/** Per-hit and per-death state. A recursive hurt or death owns a separate frame. */
public final class LivingFlow {
    public interface Damage {
        float incoming(float amount);
        float shield(float vanilla,boolean originallyBlocked);
        int shieldWear(int vanilla);
        float reduce(float before,float after,int step);
        float pre(float amount);
        void finalAmount(float amount);
        void post();
        int ticks(int vanilla);
        boolean sideEffects(boolean vanilla);
        void excess(int ticks);
    }
    public interface Factory { Damage open(LivingEntity target,DamageSource source,float original); }
    private static volatile Factory factory;
    public static synchronized Runnable bind(Factory f) {
        if(factory!=null)throw new IllegalStateException("A damage adapter is already registered");
        factory=Objects.requireNonNull(f);
        return ()->{synchronized(LivingFlow.class){if(factory==f)factory=null;}};
    }
    private static final class Hit {
        final Damage damage;
        final Hit parent;
        DamagePlan plan;
        float blocked;
        Hit(Damage damage,Hit parent){this.damage=damage;this.parent=parent;}
    }
    private static final ThreadLocal<Hit> current=new ThreadLocal<>();
    public static Object begin(LivingEntity target,DamageSource source,float amount){
        var installed=factory;
        Hit frame=new Hit(installed==null?null:installed.open(target,source,amount),current.get());current.set(frame);return frame;
    }
    public static void end(Object token){
        if(token==null)return;var parent=((Hit)token).parent;if(parent==null)current.remove();else current.set(parent);
    }
    private static Damage damage(){var frame=current.get();return frame==null?null:frame.damage;}
    public static void acceptPlan(DamagePlan plan){current.get().plan=plan;}
    public static float beforeShield(LivingEntity entity,DamageSource source,float amount,float last){
        var host=mc.unity.runtime.ServerHooks.pluginHost();
        return host==null?amount:host.acceptedDamage(entity,source,amount,last);
    }
    public static float shieldInput(float amount){
        var hit=current.get();return hit==null || hit.plan==null?amount:Math.max(0,hit.plan.early()+hit.plan.cooldown());
    }
    public static float beforeCooldown(float amount){
        var hit=current.get();
        if(hit==null || hit.plan==null)return amount;
        return Math.max(0,hit.plan.early()-hit.blocked);
    }
    public static int acceptedComparison(int vanilla){
        var hit=current.get();return hit!=null && hit.plan!=null?1:vanilla;
    }
    public static float rememberDamage(float vanilla){
        var hit=current.get();return hit!=null && hit.plan!=null?hit.plan.remembered():vanilla;
    }
    private static float recordBlock(float value){
        var hit=current.get();if(hit!=null)hit.blocked=Math.max(0,value);
        return value;
    }
    public static float incoming(float amount){var d=damage();return d==null?amount:d.incoming(amount);}
    public static boolean shieldBypassed(boolean bypassed){return damage()==null && bypassed;}
    public static float shield(float vanilla,net.minecraft.world.item.component.BlocksAttacks blocks,DamageSource source){
        var d=damage();
        boolean blocked=vanilla>0 && !blocks.bypassedBy().map(t->t.contains(source.typeHolder())).orElse(false);
        var frame=current.get();
        if(frame!=null && frame.plan!=null){vanilla=frame.plan.shield();blocked=vanilla>0;}
        return recordBlock(d==null?vanilla:d.shield(blocked?vanilla:0,blocked));
    }
    public static float withoutShield(){
        var d=damage();var frame=current.get();
        float base=frame==null||frame.plan==null?0:frame.plan.shield();
        return recordBlock(d==null?base:Math.max(0,d.shield(base,base>0)));
    }
    public static int shieldWear(int vanilla){var d=damage();return d==null?vanilla:d.shieldWear(vanilla);}
    public static float reduction(float after,float before,int step){var hit=current.get();
        if(hit!=null && hit.plan!=null){
            if(step==1)after=Math.max(0,after+hit.plan.armorOffset());
            if(step==4)after=Math.max(0,after+hit.plan.absorptionOffset());
        }
        var d=damage();return d==null?after:d.reduce(before,after,step);}
    public static float pre(float amount){var hit=current.get();if(hit!=null && hit.plan!=null)amount=Math.max(0,amount+hit.plan.magicOffset());var d=damage();return d==null?amount:d.pre(amount);}
    public static void finalAmount(float amount){var d=damage();if(d!=null)d.finalAmount(amount);}
    public static int ticks(int vanilla){var d=damage();return d==null?vanilla:d.ticks(vanilla);}
    public static boolean effects(boolean vanilla){var d=damage();return d==null?vanilla:d.sideEffects(vanilla);}
    public static void excess(int ticks){var d=damage();if(d!=null)d.excess(ticks);}
    public static void post(){var d=damage();if(d!=null)d.post();}
    public static final class Death {
        public final LivingEntity entity;public final DamageSource source;public boolean cancelled;
        Death(LivingEntity entity,DamageSource source){this.entity=entity;this.source=source;}
    }
    public static final Events.Signal<Death> DEATH=new Events.Signal<>();
    public static boolean dying(LivingEntity entity,DamageSource source) {
        if(entity.level().isClientSide())return false;
        if(!DEATH.empty()){var e=new Death(entity,source);DEATH.post(e);if(e.cancelled)return true;}
        return entity instanceof net.minecraft.server.level.ServerPlayer p && mc.unity.runtime.LifeHooks.dying(p,source);
    }
    public static final class Drops {
        public final LivingEntity entity;
        public final DamageSource source;
        public final ServerLevel level;
        public final List<ItemEntity> items = new ArrayList<>();
        public boolean recentlyHit, cancelled;
        private boolean complete, pluginDeath;
        public int experience;
        private final Drops parent;
        private Drops(LivingEntity entity, ServerLevel level, DamageSource source, Drops parent) {
            this.entity=entity; this.level=level; this.source=source; this.parent=parent;
        }
    }
    public static final Events.Signal<Drops> DROPS = new Events.Signal<>();
    private static final ThreadLocal<Drops> capture = new ThreadLocal<>();

    public static Drops openDeath(LivingEntity entity, DamageSource source) {
        if (!(entity.level() instanceof ServerLevel level)) return null;
        var host=mc.unity.runtime.ServerHooks.pluginHost();
        boolean plugin=host!=null && !(entity instanceof net.minecraft.world.entity.player.Player) && host.receivesMobDeaths();
        if(DROPS.empty() && !plugin)return null;
        var parent=capture.get();
        if (parent!=null && parent.entity==entity && parent.source==source) return null;
        var frame=new Drops(entity,level,source,parent);
        frame.pluginDeath=plugin;
        capture.set(frame);
        return frame;
    }
    // Enclose the virtual call, including later Mixin RETURN/TAIL callbacks on the overriding method.
    public static void die(LivingEntity entity, DamageSource source) {
        var frame=openDeath(entity,source);
        try {
            entity.die(source);
        } catch (Throwable failure) {
            try {finishDeath(frame,false);}
            catch(Throwable cleanup){if(cleanup!=failure)failure.addSuppressed(cleanup);}
            throw failure;
        }
        finishDeath(frame,true);
    }
    public static Drops beginDrops(LivingEntity entity, ServerLevel level, DamageSource source, int recent) {
        var owned=openDeath(entity,source);
        var frame=capture.get();
        if (frame!=null && frame.entity==entity && frame.level==level) frame.recentlyHit=recent>0;
        return owned;
    }
    public static boolean spawn(Level level, Entity item, Entity owner) {
        if(mc.unity.adapter.neoforge.Gameplay50.captureToss(item,owner))return true;
        var frame=capture.get();
        if (frame!=null && frame.entity==owner && item instanceof ItemEntity drop && level==frame.level) {
            frame.items.add(drop);
            return true;
        }
        return level.addFreshEntity(item);
    }
    public static void endDrops(Drops owned, boolean success) {
        var frame=capture.get();
        if (frame!=null) frame.complete=success;
        finishDeath(owned,success);
    }
    public static void deathExperience(ServerLevel level,net.minecraft.world.phys.Vec3 position,int amount,LivingEntity entity){
        var frame=capture.get();
        if(frame!=null && frame.entity==entity && frame.pluginDeath){
            frame.experience+=amount;
            return;
        }
        ExperienceOrb.award(level,position,amount);
    }
    public static void finishDeath(Drops frame, boolean success) {
        if (frame==null || capture.get()!=frame) return;
        if (frame.parent==null) capture.remove(); else capture.set(frame.parent);
        if(!frame.complete && frame.items.isEmpty() && !frame.pluginDeath)return;
        var captured=java.util.List.copyOf(frame.items);
        if(success){
            try{
                DROPS.post(frame);
                if(frame.pluginDeath && !frame.cancelled && frame.entity.isDeadOrDying()){
                    var host=mc.unity.runtime.ServerHooks.pluginHost();
                    if(host!=null)host.mobDeath(frame);
                }
            }
            catch(RuntimeException | Error failure){
                releaseDrops(frame,captured,failure);
                throw failure;
            }
        }
        if(!success || !frame.cancelled)releaseDrops(frame,frame.items,null);
        if(frame.experience>0)ExperienceOrb.award(frame.level,frame.entity.position(),frame.experience);
    }
    private static void releaseDrops(Drops frame,Iterable<ItemEntity> items,Throwable failure) {
        for(var drop:items){
            if(drop.isRemoved() || drop.level()!=frame.level || frame.level.getEntity(drop.getUUID())!=null)continue;
            try{frame.level.addFreshEntity(drop);}
            catch(RuntimeException | Error error){
                if(failure==null)throw error;
                if(error!=failure)failure.addSuppressed(error);
            }
        }
    }
    public static void clear(){factory=null;DEATH.clear();DROPS.clear();current.remove();capture.remove();}
}
