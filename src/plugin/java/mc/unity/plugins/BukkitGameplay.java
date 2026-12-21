package mc.unity.plugins;

import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.NamespacedKey;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.player.*;
import org.bukkit.event.vehicle.*;
import org.bukkit.event.weather.*;
import org.bukkit.inventory.EquipmentSlot;

/** Server thread adapter. Values returned to the game are checked after listeners have run. */
interface BukkitGameplay extends mc.unity.api.PluginHost {
    private Host host(){return (Host)this;}
    private boolean observes(Class<? extends Event> type){
        return host().views!=null && PluginEvents.handlers(type).getRegisteredListeners().length>0;
    }
    private boolean allow(Event event){
        host().fire(event);
        return !(event instanceof Cancellable c && c.isCancelled());
    }
    private org.bukkit.entity.Entity attacker(net.minecraft.world.damagesource.DamageSource source){
        var raw=source.getEntity();
        return raw==null?null:host().views.entity(raw);
    }
    @Override default float vehicleDamage(Entity raw,net.minecraft.world.damagesource.DamageSource source,float amount){
        if(!observes(VehicleDamageEvent.class) || !(host().views.entity(raw) instanceof org.bukkit.entity.Vehicle vehicle))return amount;
        var event=new VehicleDamageEvent(vehicle,DamageEvents.source(host(),raw,source),attacker(source),amount);
        return allow(event) && Double.isFinite(event.getDamage())?(float)Math.clamp(event.getDamage(),0,Float.MAX_VALUE):-1;
    }
    @Override default boolean vehicleDestroy(Entity raw,net.minecraft.world.damagesource.DamageSource source){
        return !observes(VehicleDestroyEvent.class) || !(host().views.entity(raw) instanceof org.bukkit.entity.Vehicle vehicle) ||
            allow(new VehicleDestroyEvent(vehicle,DamageEvents.source(host(),raw,source),attacker(source)));
    }
    @Override default boolean portalContact(Entity raw,BlockPos pos,boolean end){
        if(!observes(EntityPortalEnterEvent.class))return true;
        var location=host().views.blocks.block((ServerLevel)raw.level(),pos).getLocation();
        return allow(new EntityPortalEnterEvent(host().views.entity(raw),location,end?org.bukkit.PortalType.ENDER:org.bukkit.PortalType.NETHER));
    }
    @Override default boolean powered(net.minecraft.world.entity.monster.Creeper raw,net.minecraft.world.entity.LightningBolt bolt){
        if(!observes(CreeperPowerEvent.class))return true;
        return allow(new CreeperPowerEvent((org.bukkit.entity.Creeper)host().views.entity(raw),
            (org.bukkit.entity.LightningStrike)host().views.entity(bolt),CreeperPowerEvent.PowerCause.LIGHTNING));
    }
    @Override default boolean breakDoor(net.minecraft.world.entity.Mob mob,BlockPos pos){
        if(!observes(EntityBreakDoorEvent.class) && !observes(EntityChangeBlockEvent.class))return true;
        var block=host().views.blocks.block((ServerLevel)mob.level(),pos);
        return allow(new EntityBreakDoorEvent((org.bukkit.entity.LivingEntity)host().views.entity(mob),block,
            org.bukkit.Material.AIR.createBlockData()));
    }
    @Override default BlockState snow(Entity mob,BlockPos pos,BlockState proposed){
        if(!observes(EntityBlockFormEvent.class) && !observes(BlockFormEvent.class))return proposed;
        var level=(ServerLevel)mob.level();
        var next=new AtomicReference<>(proposed);
        var event=new EntityBlockFormEvent(host().views.entity(mob),host().views.blocks.block(level,pos),
            host().views.blocks.snapshot(level,pos,next));
        return allow(event)?next.get():null;
    }
    private static EquipmentSlot slot(InteractionHand hand){return hand==InteractionHand.MAIN_HAND?EquipmentSlot.HAND:EquipmentSlot.OFF_HAND;}
    @Override default boolean entityPlace(Entity raw,ServerPlayer player,BlockPos pos,net.minecraft.core.Direction face,InteractionHand hand){
        if(!observes(EntityPlaceEvent.class))return true;
        var block=host().views.blocks.block((ServerLevel)raw.level(),pos);
        return allow(new EntityPlaceEvent(host().views.entity(raw),player==null?null:host().views.player(player),block,
            org.bukkit.block.BlockFace.valueOf(face.name()),slot(hand)));
    }
    @Override default boolean bucketEntity(LivingEntity mob,ServerPlayer player,InteractionHand hand,ItemStack result){
        if(!observes(PlayerBucketEntityEvent.class))return true;
        return allow(new PlayerBucketEntityEvent(host().views.player(player),host().views.entity(mob),
            new BlockViews.Stack(player.getItemInHand(hand).copy()),new BlockViews.Stack(result.copy()),slot(hand)));
    }
    @Override default int blockDamage(ServerPlayer player,BlockPos pos,net.minecraft.core.Direction face,boolean instant){
        if(!observes(BlockDamageEvent.class))return 0;
        var event=new BlockDamageEvent(host().views.player(player),host().views.blocks.block(player.level(),pos),
            org.bukkit.block.BlockFace.valueOf(face.name()),new BlockViews.Stack(player.getMainHandItem().copy()),instant);
        if(!allow(event))return -1;
        return event.getInstaBreak()?1:0;
    }
    @Override default boolean physical(Entity raw,BlockPos pos){
        var block=host().views.blocks.block((ServerLevel)raw.level(),pos);
        if(raw instanceof ServerPlayer player){
            if(!observes(PlayerInteractEvent.class))return true;
            var event=new PlayerInteractEvent(host().views.player(player),Action.PHYSICAL,null,block,
                org.bukkit.block.BlockFace.SELF,null);
            host().fire(event);
            return event.useInteractedBlock()!=Event.Result.DENY;
        }
        return !observes(EntityInteractEvent.class) || allow(new EntityInteractEvent(host().views.entity(raw),block));
    }
    @Override default boolean glide(LivingEntity raw,boolean enabled){
        return !observes(EntityToggleGlideEvent.class) || allow(new EntityToggleGlideEvent(
            (org.bukkit.entity.LivingEntity)host().views.entity(raw),enabled));
    }
    @Override default boolean tame(LivingEntity raw,ServerPlayer player){
        return !observes(EntityTameEvent.class) || allow(new EntityTameEvent(
            (org.bukkit.entity.LivingEntity)host().views.entity(raw),host().views.player(player)));
    }
    @Override default boolean tie(Entity raw,Entity holder,ServerPlayer player,InteractionHand hand){
        return !observes(PlayerLeashEntityEvent.class) || allow(new PlayerLeashEntityEvent(host().views.entity(raw),
            host().views.entity(holder),host().views.player(player),slot(hand)));
    }
    @Override default int untie(Entity raw,ServerPlayer player,InteractionHand hand,boolean drop,String reason){
        if(!observes(EntityUnleashEvent.class) && (player==null || !observes(PlayerUnleashEntityEvent.class)))return drop?1:0;
        EntityUnleashEvent event=player==null
            ? new EntityUnleashEvent(host().views.entity(raw),EntityUnleashEvent.UnleashReason.valueOf(reason),drop)
            : new PlayerUnleashEntityEvent(host().views.entity(raw),host().views.player(player),slot(hand),drop);
        if(!allow(event))return -1;
        return event.isDropLeash()?1:0;
    }
    @Override default int fishing(net.minecraft.world.entity.projectile.FishingHook hook,ServerPlayer player,Entity caught,
            InteractionHand hand,String state,int xp){
        if(!observes(PlayerFishEvent.class))return xp;
        var event=new PlayerFishEvent(host().views.player(player),caught==null?null:host().views.entity(caught),
            (org.bukkit.entity.FishHook)host().views.entity(hook),hand==null?null:slot(hand),PlayerFishEvent.State.valueOf(state));
        event.setExpToDrop(xp);
        return allow(event)?Math.max(0,event.getExpToDrop()):-1;
    }
    @Override default boolean potionListeners(boolean cloud){
        return observes(cloud?AreaEffectCloudApplyEvent.class:PotionSplashEvent.class);
    }
    private org.bukkit.block.Block hitBlock(Entity raw,net.minecraft.world.phys.HitResult hit){
        return hit instanceof net.minecraft.world.phys.BlockHitResult block
            ?host().views.blocks.block((ServerLevel)raw.level(),block.getBlockPos()):null;
    }
    private static org.bukkit.block.BlockFace hitFace(net.minecraft.world.phys.HitResult hit){
        return hit instanceof net.minecraft.world.phys.BlockHitResult block?
            org.bukkit.block.BlockFace.valueOf(block.getDirection().name()):null;
    }
    private org.bukkit.entity.Entity hitEntity(net.minecraft.world.phys.HitResult hit){
        return hit instanceof net.minecraft.world.phys.EntityHitResult entity?host().views.entity(entity.getEntity()):null;
    }
    @Override default Map<LivingEntity,Double> splash(Entity raw,net.minecraft.world.phys.HitResult hit,Map<LivingEntity,Double> original){
        var targets=new LinkedHashMap<org.bukkit.entity.LivingEntity,Double>();
        original.forEach((entity,value)->targets.put((org.bukkit.entity.LivingEntity)host().views.entity(entity),value));
        var event=new PotionSplashEvent((org.bukkit.entity.ThrownPotion)host().views.entity(raw),hitEntity(hit),
            hitBlock(raw,hit),hitFace(hit),targets);
        if(!allow(event))return Map.of();
        var result=new LinkedHashMap<LivingEntity,Double>();
        for(var actor:event.getAffectedEntities()){
            double intensity=event.getIntensity(actor);
            if(host().views.nativeEntity(actor) instanceof LivingEntity living && living.level()==raw.level() && living.isAlive()
                    && Double.isFinite(intensity) && intensity>0)result.put(living,Math.min(1.0,intensity));
        }
        return result;
    }
    @Override default boolean lingering(Entity raw,net.minecraft.world.phys.HitResult hit,Entity cloud){
        return !observes(LingeringPotionSplashEvent.class) || allow(new LingeringPotionSplashEvent(
            (org.bukkit.entity.ThrownPotion)host().views.entity(raw),hitEntity(hit),hitBlock(raw,hit),hitFace(hit),
            (org.bukkit.entity.AreaEffectCloud)host().views.entity(cloud)));
    }
    @Override default List<LivingEntity> affected(Entity cloud,List<LivingEntity> eligible){
        var views=new ArrayList<org.bukkit.entity.LivingEntity>();
        for(var entity:eligible)views.add((org.bukkit.entity.LivingEntity)host().views.entity(entity));
        var event=new AreaEffectCloudApplyEvent((org.bukkit.entity.AreaEffectCloud)host().views.entity(cloud),views);
        if(!allow(event))return List.of();
        var accepted=new LinkedHashSet<LivingEntity>();
        for(var actor:event.getAffectedEntities()){
            if(host().views.nativeEntity(actor) instanceof LivingEntity e && e.level()==cloud.level() && e.isAlive())accepted.add(e);
        }
        return List.copyOf(accepted);
    }
    @Override default Bottle bottle(Entity raw,net.minecraft.world.phys.HitResult hit,int xp){
        if(!observes(ExpBottleEvent.class))return new Bottle(xp,true);
        var event=new ExpBottleEvent((org.bukkit.entity.ThrownExpBottle)host().views.entity(raw),
            hitEntity(hit),hitBlock(raw,hit),hitFace(hit),xp);
        host().fire(event);
        return new Bottle(Math.max(0,event.getExperience()),event.getShowEffect());
    }
    @Override default ItemStack arrow(Entity raw,ServerPlayer player,ItemStack item){
        if(!observes(PlayerPickupArrowEvent.class) && !observes(PlayerPickupItemEvent.class))return item;
        var view=host().views.entity(raw);
        if(!(view instanceof org.bukkit.entity.AbstractArrow arrow))return item;
        var temporary=new ItemEntity(player.level(),raw.getX(),raw.getY(),raw.getZ(),item.copy());
        var event=new PlayerPickupArrowEvent(host().views.player(player),(org.bukkit.entity.Item)host().views.entity(temporary),arrow);
        return allow(event)?temporary.getItem():ItemStack.EMPTY;
    }
    @Override default boolean itemMerge(ItemEntity moved,ItemEntity into){
        if(!observes(ItemMergeEvent.class))return true;
        var a=(org.bukkit.entity.Item)host().views.entity(moved);
        var b=(org.bukkit.entity.Item)host().views.entity(into);
        return allow(new ItemMergeEvent(a,b));
    }
    @Override default boolean collectItem(Container raw,ItemEntity item){
        if(!observes(InventoryPickupItemEvent.class))return true;
        if(!(item.level() instanceof ServerLevel level))return true;
        var block=raw instanceof BlockEntity be ? be:null;
        var pos=block!=null?block.getBlockPos():raw instanceof Entity cart?cart.blockPosition():item.blockPosition();
        var inv=InventoryMoves.inventory(host(),new mc.unity.core.HopperTransfers.Endpoint(level,pos,raw,block,null));
        return allow(new InventoryPickupItemEvent(inv,(org.bukkit.entity.Item)host().views.entity(item)));
    }
    @Override default boolean ride(Entity rider,Entity mount,boolean enter,boolean cancellable){
        if(!observes(enter?VehicleEnterEvent.class:VehicleExitEvent.class) &&
           !observes(enter?EntityMountEvent.class:EntityDismountEvent.class))return true;
        var subject=host().views.entity(rider);
        var other=host().views.entity(mount);
        var previous=rider.getVehicle();
        if(other instanceof org.bukkit.entity.Vehicle vehicle && subject instanceof org.bukkit.entity.LivingEntity living){
            if(enter && !allow(new VehicleEnterEvent(vehicle,subject)))return false;
            if(!enter && !allow(new VehicleExitEvent(vehicle,living,cancellable)) && cancellable)return false;
        }
        if(previous!=rider.getVehicle())return false;
        boolean permitted=allow(enter?new EntityMountEvent(subject,other):new EntityDismountEvent(subject,other,cancellable));
        return (!cancellable || permitted) && previous==rider.getVehicle();
    }
    @Override default float regain(LivingEntity raw,float amount,String reason){
        if(!observes(EntityRegainHealthEvent.class))return amount;
        var event=new EntityRegainHealthEvent(host().views.entity(raw),amount,EntityRegainHealthEvent.RegainReason.valueOf(reason));
        if(!allow(event) || !Double.isFinite(event.getAmount()) || !raw.isAlive())return 0;
        return (float)Math.clamp(event.getAmount(),0,Float.MAX_VALUE);
    }
    @Override default int effect(LivingEntity entity,net.minecraft.world.effect.MobEffectInstance before,
            net.minecraft.world.effect.MobEffectInstance after,Entity source,String cause,boolean clear){
        if(!observes(EntityPotionEffectEvent.class))return 0;
        var action=clear?EntityPotionEffectEvent.Action.CLEARED:before==null?EntityPotionEffectEvent.Action.ADDED:
            after==null?EntityPotionEffectEvent.Action.REMOVED:EntityPotionEffectEvent.Action.CHANGED;
        boolean merge=before!=null && after!=null && new net.minecraft.world.effect.MobEffectInstance(before).update(after);
        var e=new EntityPotionEffectEvent((org.bukkit.entity.LivingEntity)host().views.entity(entity),
            before==null?null:BukkitViews.effect(before),after==null?null:BukkitViews.effect(after),
            source==null?null:host().views.entity(source),EntityPotionEffectEvent.Cause.valueOf(cause),action,merge);
        if(!allow(e))return -1;
        if(before==null || after==null || e.isOverride()==merge)return 0;
        return e.isOverride()?1:2;
    }
    @Override default Blast prime(Entity entity,float radius,boolean fire){
        if(!observes(ExplosionPrimeEvent.class))return new Blast(radius,fire);
        var e=new ExplosionPrimeEvent(host().views.entity(entity),radius,fire);
        if(!allow(e) || !Float.isFinite(e.getRadius()) || e.getRadius()<0)return null;
        return new Blast(e.getRadius(),e.getFire());
    }
    @Override default int ignite(Entity raw,int ticks,Entity source){
        if(!observes(EntityCombustEvent.class) && (source==null || !observes(EntityCombustByEntityEvent.class)))return ticks;
        var event=source==null?new EntityCombustEvent(host().views.entity(raw),ticks/20f)
            :new EntityCombustByEntityEvent(host().views.entity(source),host().views.entity(raw),ticks/20f);
        if(!allow(event) || !Float.isFinite(event.getDuration()))return 0;
        return Math.max(0,Math.round(event.getDuration()*20));
    }
    @Override default int durability(ServerPlayer player,ItemStack stack,int damage){
        if(!observes(PlayerItemDamageEvent.class))return damage;
        var event=new PlayerItemDamageEvent(host().views.player(player),new BlockViews.Stack(stack),damage,damage);
        return allow(event)?Math.max(0,event.getDamage()):0;
    }
    @Override default boolean swapHands(ServerPlayer player){
        if(!observes(PlayerSwapHandItemsEvent.class))return false;
        var hand=player.getMainHandItem();
        var other=player.getOffhandItem();
        var original=hand.copy();var originalOther=other.copy();
        var e=new PlayerSwapHandItemsEvent(host().views.player(player),new BlockViews.Stack(other.copy()),new BlockViews.Stack(hand.copy()));
        boolean accepted=allow(e);
        if(!accepted || hand!=player.getMainHandItem() || other!=player.getOffhandItem() ||
                !ItemStack.matches(hand,original) || !ItemStack.matches(other,originalOther)){
            mc.unity.core.Actions.resync(player);
            return true;
        }
        var main=BlockViews.Stack.nativeCopy(e.getMainHandItem());
        var off=BlockViews.Stack.nativeCopy(e.getOffHandItem());
        if(ItemStack.matches(main,originalOther) && ItemStack.matches(off,original))return false;
        player.setItemInHand(InteractionHand.OFF_HAND,off);
        player.setItemInHand(InteractionHand.MAIN_HAND,main);
        player.stopUsingItem();
        mc.unity.core.Actions.resync(player);
        return true;
    }
    @Override default int food(ServerPlayer player,int level,ItemStack item){
        if(!observes(FoodLevelChangeEvent.class))return level;
        var event=new FoodLevelChangeEvent(host().views.player(player),level,item==null?null:new BlockViews.Stack(item.copy()));
        return allow(event)?Math.clamp(event.getFoodLevel(),0,20):player.getFoodData().getFoodLevel();
    }
    @Override default ItemStack consume(ServerPlayer player,ItemStack source,InteractionHand hand){
        if(!observes(PlayerItemConsumeEvent.class))return source.finishUsingItem(player.level(),player);
        var original=source.copy();
        var e=new PlayerItemConsumeEvent(host().views.player(player),new BlockViews.Stack(original.copy()),
            hand==InteractionHand.MAIN_HAND?EquipmentSlot.HAND:EquipmentSlot.OFF_HAND);
        if(!allow(e) || source!=player.getItemInHand(hand) || !ItemStack.matches(source,original)){
            mc.unity.core.Actions.resync(player);
            return source;
        }
        var chosen=BlockViews.Stack.nativeCopy(e.getItem());
        var result=ItemStack.matches(chosen,original)?source.finishUsingItem(player.level(),player):
            chosen.finishUsingItem(player.level(),player);
        return e.getReplacement()==null?result:BlockViews.Stack.nativeCopy(e.getReplacement());
    }
    @Override default boolean weather(ServerLevel world,boolean value,boolean thunder,String reason){
        if(!observes(thunder?ThunderChangeEvent.class:WeatherChangeEvent.class))return true;
        var view=host().views.world(world);
        return thunder?allow(new ThunderChangeEvent(view,value,ThunderChangeEvent.Cause.valueOf(reason))):
            allow(new WeatherChangeEvent(view,value,WeatherChangeEvent.Cause.valueOf(reason)));
    }
    @Override default boolean decay(ServerLevel world,BlockPos pos){
        return !observes(LeavesDecayEvent.class) || allow(new LeavesDecayEvent(host().views.blocks.block(world,pos)));
    }
    @Override default BlockState environmentalChange(ServerLevel world,BlockPos pos,BlockState state,boolean moisture){
        if(!observes(moisture?MoistureChangeEvent.class:BlockFadeEvent.class))return state;
        var next=new AtomicReference<>(state);
        var block=host().views.blocks.block(world,pos);
        var snapshot=host().views.blocks.snapshot(world,pos,next);
        return allow(moisture?new MoistureChangeEvent(block,snapshot):new BlockFadeEvent(block,snapshot))?next.get():null;
    }
    @Override default void advancement(ServerPlayer player,AdvancementHolder key){
        if(observes(PlayerAdvancementDoneEvent.class))
            host().fire(new PlayerAdvancementDoneEvent(host().views.player(player),new ProgressView(host(),key)));
    }

    record ProgressView(Host host, AdvancementHolder handle) implements org.bukkit.advancement.Advancement {
        public NamespacedKey getKey(){return NamespacedKey.fromString(handle.id().toString());}
        public Collection<String> getCriteria(){return List.copyOf(handle.value().criteria().keySet());}
        public org.bukkit.advancement.AdvancementRequirements getRequirements(){
            var groups=handle.value().requirements().requirements().stream().map(List::copyOf).toList();
            return ()->groups.stream().<org.bukkit.advancement.AdvancementRequirement>map(group->new org.bukkit.advancement.AdvancementRequirement(){
                public List<String> getRequiredCriteria(){return group;}
                public boolean isStrict(){return group.size()==1;}
            }).toList();
        }
        public net.kyori.adventure.text.Component displayName(){
            return host.adventure(net.minecraft.advancements.Advancement.name(handle));
        }
        public io.papermc.paper.advancement.AdvancementDisplay getDisplay(){
            var display=handle.value().display().orElse(null);
            if(display==null)return null;
            return new io.papermc.paper.advancement.AdvancementDisplay(){
                public Frame frame(){return Frame.valueOf(display.getType().name());}
                public net.kyori.adventure.text.Component title(){return host.adventure(display.getTitle());}
                public net.kyori.adventure.text.Component description(){return host.adventure(display.getDescription());}
                public org.bukkit.inventory.ItemStack icon(){return new BlockViews.Stack(display.getIcon().create());}
                public boolean doesShowToast(){return display.shouldShowToast();}
                public boolean doesAnnounceToChat(){return display.shouldAnnounceChat();}
                public boolean isHidden(){return display.isHidden();}
                public NamespacedKey backgroundPath(){return display.getBackground().map(t->NamespacedKey.fromString(t.id().toString())).orElse(null);}
                public net.kyori.adventure.text.Component displayName(){return ProgressView.this.displayName();}
            };
        }
        public ProgressView getParent(){
            return handle.value().parent().map(host.game.getAdvancements()::get).map(p->new ProgressView(host,p)).orElse(null);
        }
        public ProgressView getRoot(){
            var cur=this;
            var seen=new HashSet<net.minecraft.resources.Identifier>();
            for(;;){
                if(!seen.add(cur.handle.id()))throw new IllegalStateException("Cycle in advancement hierarchy");
                var parent=cur.getParent();
                if(parent==null)return cur;
                cur=parent;
            }
        }
        public Collection<org.bukkit.advancement.Advancement> getChildren(){
            return host.game.getAdvancements().getAllAdvancements().stream()
                .filter(a->a.value().parent().filter(handle.id()::equals).isPresent())
                .<org.bukkit.advancement.Advancement>map(child->new ProgressView(host,child)).toList();
        }
    }
}