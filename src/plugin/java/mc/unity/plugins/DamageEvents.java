package mc.unity.plugins;

import mc.unity.core.DamagePlan;
import mc.unity.core.LivingFlow;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.Vec3;
import static org.bukkit.event.entity.EntityDamageEvent.DamageModifier.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import net.minecraft.tags.DamageTypeTags;

final class DamageEvents {
    static float fire(Host host, net.minecraft.world.entity.LivingEntity entity, net.minecraft.world.damagesource.DamageSource nativeSource, float amount, float previous) {
        final float prior=entity.invulnerableTime>10 && !nativeSource.is(DamageTypeTags.BYPASSES_COOLDOWN)?previous:0;
        if(prior>0 && amount<=prior)return -1;
        String id = nativeSource.typeHolder().unwrapKey().map(k->k.identifier().toString()).orElse("minecraft:generic");
        var cause = cause(nativeSource,id);
        var target = host.views.entity(entity);
        var direct = nativeSource.getDirectEntity();
        var attacker = nativeSource.getEntity();
        var source=source(host,entity,nativeSource);
        var pearl = id.equals("minecraft:ender_pearl") ? mc.unity.runtime.ServerHooks.pearlDamager(entity,nativeSource) : null;
        var damager = pearl!=null ? pearl : direct == null ? attacker : direct;
        if(pearl!=null)cause=DamageCause.PROJECTILE;
        var values = new java.util.EnumMap<EntityDamageEvent.DamageModifier,Double>(EntityDamageEvent.DamageModifier.class);
        var functions = new java.util.EnumMap<EntityDamageEvent.DamageModifier,com.google.common.base.Function<Double,Double>>(EntityDamageEvent.DamageModifier.class);
        functions.put(BASE,v->-0.0);
        functions.put(INVULNERABILITY_REDUCTION,v->prior==0 || v<prior?0.0:-(double)prior);
        if(nativeSource.is(DamageTypeTags.IS_FREEZING))
            functions.put(FREEZING,v->entity.is(net.minecraft.tags.EntityTypeTags.FREEZE_HURTS_EXTRA_TYPES)?v*4:-0.0);
        if(nativeSource.is(DamageTypeTags.DAMAGES_HELMET))
            functions.put(HARD_HAT,v->entity.getItemBySlot(EquipmentSlot.HEAD).isEmpty()?-0.0:-v*.25);
        if(entity instanceof net.minecraft.world.entity.player.Player)
            functions.put(BLOCKING,v->-(double)blocked(entity,nativeSource,v.floatValue()));
        functions.put(ARMOR,v->nativeSource.is(DamageTypeTags.BYPASSES_ARMOR)?-0.0:
            CombatRules.getDamageAfterAbsorb(entity,v.floatValue(),nativeSource,entity.getArmorValue(),
                (float)entity.getAttributeValue(Attributes.ARMOR_TOUGHNESS))-v);
        functions.put(RESISTANCE,v->{
            var resistance=entity.getEffect(MobEffects.RESISTANCE);
            if(resistance==null || nativeSource.is(DamageTypeTags.BYPASSES_EFFECTS) || nativeSource.is(DamageTypeTags.BYPASSES_RESISTANCE))return -0.0;
            return Math.max(v.floatValue()*(25-5*(1+resistance.getAmplifier()))/25f,0f)-v;
        });
        functions.put(MAGIC,v->{
            if(nativeSource.is(DamageTypeTags.BYPASSES_EFFECTS) || nativeSource.is(DamageTypeTags.BYPASSES_ENCHANTMENTS))return -0.0;
            float protection=EnchantmentHelper.getDamageProtection((ServerLevel)entity.level(),entity,nativeSource);
            return protection>0?CombatRules.getDamageAfterMagicAbsorb(v.floatValue(),protection)-v:-0.0;
        });
        functions.put(ABSORPTION,v->-Math.min(Math.max(v,0),entity.getAbsorptionAmount()));
        float running=amount;
        for(var entry:functions.entrySet()){
            double value=entry.getKey()==BASE?amount:entry.getValue().apply((double)running);
            values.put(entry.getKey(),value);
            if(entry.getKey()!=BASE)running+=(float)value;
        }
        EntityDamageEvent event;
        if(damager!=null)event=new EntityDamageByEntityEvent(host.views.entity(damager),target,cause,source,values,functions);
        else if(cause==DamageCause.CONTACT || cause==DamageCause.HOT_FLOOR || cause==DamageCause.LAVA ||
                cause==DamageCause.FIRE || cause==DamageCause.BLOCK_EXPLOSION || cause==DamageCause.FREEZE){
            var at=nativeSource.sourcePositionRaw();
            var level=(ServerLevel)entity.level();
            var block=at==null?null:host.views.blocks.block(level,net.minecraft.core.BlockPos.containing(at));
            event=new EntityDamageByBlockEvent(block,block==null?null:block.getState(),target,cause,source,values,functions);
        }else event=new EntityDamageEvent(target,cause,source,values,functions);
        host.fire(event);
        if(event.isCancelled()) {
            if(entity instanceof net.minecraft.server.level.ServerPlayer p && p.connection!=null) {
                var food=p.getFoodData();
                p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetHealthPacket(p.getHealth(),food.getFoodLevel(),food.getSaturationLevel()));
            }
            return -1;
        }
        float base=(float)event.getDamage();
        float beforeShield=base+delta(event,INVULNERABILITY_REDUCTION)+delta(event,FREEZING)+delta(event,HARD_HAT);
        float shield=-delta(event,BLOCKING);
        float armorInput=beforeShield-shield;
        float armorOffset=delta(event,ARMOR)-functions.get(ARMOR).apply((double)armorInput).floatValue();
        float afterArmor=armorInput+delta(event,ARMOR);
        float afterMagic=afterArmor+delta(event,RESISTANCE)+delta(event,MAGIC);
        float naturalRes=functions.get(RESISTANCE).apply((double)afterArmor).floatValue();
        float naturalMagic=functions.get(MAGIC).apply((double)(afterArmor+naturalRes)).floatValue();
        float absorptionOffset=delta(event,ABSORPTION)-functions.get(ABSORPTION).apply((double)afterMagic).floatValue();
        LivingFlow.acceptPlan(new DamagePlan(base+delta(event,FREEZING)+delta(event,HARD_HAT)-shield,-prior,beforeShield+prior,shield,armorOffset,
            afterMagic-(afterArmor+naturalRes+naturalMagic),absorptionOffset));
        return base;
    }
    private static float delta(EntityDamageEvent event,EntityDamageEvent.DamageModifier key){
        return event.isApplicable(key)?(float)event.getDamage(key):0;
    }
    private static float blocked(net.minecraft.world.entity.LivingEntity entity,net.minecraft.world.damagesource.DamageSource source,float amount){
        var stack=entity.getItemBlockingWith();
        if(stack==null || stack.isEmpty())return 0;
        var blocks=stack.get(DataComponents.BLOCKS_ATTACKS);
        if(blocks==null || blocks.bypassedBy().map(tag->tag.contains(source.typeHolder())).orElse(false) ||
                source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.arrow.AbstractArrow arrow && arrow.getPierceLevel()>0)return 0;
        var position=source.getSourcePosition();
        double angle=Math.PI;
        if(position!=null){
            var delta=position.subtract(entity.position());
            var facing=Vec3.directionFromRotation(0,entity.getYHeadRot());
            angle=Math.acos(Math.clamp(new Vec3(delta.x,0,delta.z).normalize().dot(facing),-1D,1D));
        }
        return blocks.resolveBlockedDamage(source,amount,angle);
    }

    static org.bukkit.damage.DamageSource source(Host host,net.minecraft.world.entity.Entity entity,net.minecraft.world.damagesource.DamageSource nativeSource){
        var id=nativeSource.typeHolder().unwrapKey().map(k->k.identifier().toString()).orElse("minecraft:generic");
        var target=host.views.entity(entity);var direct=nativeSource.getDirectEntity();var attacker=nativeSource.getEntity();
        return Views.of(org.bukkit.damage.DamageSource.class, id, (method,args) -> switch(method) {
            case "getDamageType" -> org.bukkit.Registry.DAMAGE_TYPE.getOrThrow(org.bukkit.NamespacedKey.fromString(id));
            case "getDirectEntity" -> direct == null ? null : host.views.entity(direct);
            case "getCausingEntity" -> attacker == null ? null : host.views.entity(attacker);
            case "isIndirect" -> !nativeSource.isDirect();
            case "getFoodExhaustion" -> nativeSource.getFoodExhaustion();
            case "scalesWithDifficulty" -> nativeSource.scalesWithDifficulty();
            case "getDamageLocation","getSourceLocation" -> {
                var pos = method.equals("getDamageLocation") ? nativeSource.sourcePositionRaw() : nativeSource.getSourcePosition();
                yield pos == null ? null : new org.bukkit.Location(target.getWorld(),pos.x,pos.y,pos.z);
            }
            default -> throw Views.unsupported("DamageSource",method);
        });
    }
    private static DamageCause cause(net.minecraft.world.damagesource.DamageSource source,String id) {
        if (source.is(DamageTypeTags.IS_EXPLOSION)) return source.getEntity() == null ? DamageCause.BLOCK_EXPLOSION : DamageCause.ENTITY_EXPLOSION;
        if (source.is(DamageTypeTags.IS_PROJECTILE)) return DamageCause.PROJECTILE;
        return switch(id) {
            case "minecraft:fall","minecraft:ender_pearl","minecraft:stalagmite" -> DamageCause.FALL;
            case "minecraft:player_attack","minecraft:mob_attack","minecraft:mob_attack_no_aggro","minecraft:sting","minecraft:mace_smash" -> DamageCause.ENTITY_ATTACK;
            case "minecraft:cactus","minecraft:sweet_berry_bush" -> DamageCause.CONTACT;
            case "minecraft:lava" -> DamageCause.LAVA;
            case "minecraft:in_fire","minecraft:campfire" -> DamageCause.FIRE;
            case "minecraft:on_fire" -> DamageCause.FIRE_TICK;
            case "minecraft:drown" -> DamageCause.DROWNING;
            case "minecraft:starve" -> DamageCause.STARVATION;
            case "minecraft:in_wall" -> DamageCause.SUFFOCATION;
            case "minecraft:out_of_world" -> DamageCause.VOID;
            case "minecraft:generic_kill" -> DamageCause.KILL;
            case "minecraft:magic","minecraft:indirect_magic" -> DamageCause.MAGIC;
            case "minecraft:wither" -> DamageCause.WITHER;
            case "minecraft:freeze" -> DamageCause.FREEZE;
            case "minecraft:lightning_bolt" -> DamageCause.LIGHTNING;
            case "minecraft:thorns" -> DamageCause.THORNS;
            case "minecraft:hot_floor" -> DamageCause.HOT_FLOOR;
            case "minecraft:cramming" -> DamageCause.CRAMMING;
            case "minecraft:outside_border" -> DamageCause.WORLD_BORDER;
            case "minecraft:fly_into_wall" -> DamageCause.FLY_INTO_WALL;
            case "minecraft:sonic_boom" -> DamageCause.SONIC_BOOM;
            case "minecraft:falling_block","minecraft:falling_anvil","minecraft:falling_stalactite" -> DamageCause.FALLING_BLOCK;
            case "minecraft:dragon_breath" -> DamageCause.DRAGON_BREATH;
            case "minecraft:dry_out" -> DamageCause.DRYOUT;
            default -> DamageCause.CUSTOM;
        };
    }
}
