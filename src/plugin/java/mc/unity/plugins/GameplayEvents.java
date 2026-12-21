package mc.unity.plugins;

import mc.unity.core.Actions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import org.bukkit.block.BlockFace;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

final class GameplayEvents implements Actions.Adapter {
    private final Host host;
    GameplayEvents(Host host) {
        this.host = host;
    }
    private static boolean subscribed(Class<? extends Event> type) {
        return PluginEvents.handlers(type).getRegisteredListeners().length != 0;
    }
    public boolean handles(Actions.Kind kind) {
        if (host.enabled.isEmpty())
            return false;
        return switch (kind) {
            case BREAK -> subscribed(BlockBreakEvent.class);
            case PLACE -> subscribed(BlockPlaceEvent.class) || subscribed(BlockMultiPlaceEvent.class);
            case INTERACT_ENTITY -> subscribed(org.bukkit.event.player.PlayerInteractEntityEvent.class);
            case LEFT_BLOCK, RIGHT_BLOCK, RIGHT_ITEM -> subscribed(PlayerInteractEvent.class);
            default -> false;
        };
    }
    public void accept(Actions.Action a) {
        if (!(a.player instanceof ServerPlayer player))
            return;
        var level = player.level();
        var p = host.views.player(player);
        var blocks = host.views.blocks;
        var hand = a.hand == InteractionHand.OFF_HAND ? EquipmentSlot.OFF_HAND : EquipmentSlot.HAND;
        switch (a.kind) {
        case BREAK -> {
            var world = a.level instanceof net.minecraft.server.level.ServerLevel server ? server : level;
            class BreakView extends BlockBreakEvent {
                boolean assigned;
                BreakView(org.bukkit.block.Block block, org.bukkit.entity.Player actor,int initial) {
                    super(block,actor);
                    super.setExpToDrop(initial);
                }
                @Override public String getEventName(){return "BlockBreakEvent";}
                @Override public void setExpToDrop(int value){super.setExpToDrop(value);assigned=true;}
            }
            int exp = a.experience == null
                ? net.minecraft.world.level.block.UnityBlockExperience.sample(player,world,a.pos,a.state) : a.experience;
            var event = new BreakView(blocks.block(world, a.pos), p, exp);
            event.setCancelled(a.cancelled || a.initiallyDenied);
            event.setDropItems(a.dropItems);
            host.fire(event);
            a.cancelled = event.isCancelled();
            a.dropItems = event.isDropItems();
            if (event.assigned || a.experience!=null || exp!=0 || net.minecraft.world.level.block.UnityBlockExperience.managed(a.state))
                a.experience = event.getExpToDrop();
        }
        case PLACE -> {
            // Item interactions that modify the clicked block have their own interaction events.
            var itemType=a.usedStack.getItem();
            if (a.changes.size()==1 && a.pos.equals(a.against) &&
                    (itemType instanceof net.minecraft.world.item.AxeItem || itemType instanceof net.minecraft.world.item.HoeItem ||
                     itemType instanceof net.minecraft.world.item.ShovelItem || itemType instanceof net.minecraft.world.item.HoneycombItem))
                break;
            if(itemType instanceof net.minecraft.world.item.BoneMealItem)break;
            var snapshots = a.changes.stream().map(c -> blocks.snapshot(level, c.pos(), c.old())).toList();
            var against = blocks.block(level, a.against);
            var item = new BlockViews.Stack(a.usedStack);
            var event = snapshots.size() == 1
                            ? new BlockPlaceEvent(blocks.block(level, a.pos), snapshots.getFirst(), against,
                                                  item, p, true, hand)
                            : new BlockMultiPlaceEvent(snapshots, against, item, p, true, hand);
            event.setCancelled(a.cancelled);
            host.fire(event);
            a.cancelled = event.isCancelled() || !event.canBuild();
        }
        case INTERACT_ENTITY -> {
            var entity = host.views.entity(a.target);
            var e = a.location == null
                        ? new org.bukkit.event.player.PlayerInteractEntityEvent(p, entity, hand)
                        : new org.bukkit.event.player.PlayerInteractAtEntityEvent(
                              p, entity, new org.bukkit.util.Vector(a.location.x, a.location.y, a.location.z),
                              hand);
            e.setCancelled(a.cancelled);
            host.fire(e);
            a.cancelled = e.isCancelled();
            if (e.isCancelled()) {
                a.cancelled = true;
                a.result = InteractionResult.FAIL;
            }
        }
        case LEFT_BLOCK, RIGHT_BLOCK, RIGHT_ITEM -> {
            if (a.kind == Actions.Kind.LEFT_BLOCK && !"START".equals(a.phase))
                return;
            var action = a.kind == Actions.Kind.LEFT_BLOCK    ? Action.LEFT_CLICK_BLOCK
                         : a.kind == Actions.Kind.RIGHT_BLOCK ? Action.RIGHT_CLICK_BLOCK
                                                              : Action.RIGHT_CLICK_AIR;
            var held = player.getItemInHand(a.hand == null ? InteractionHand.MAIN_HAND : a.hand);
            var event = new PlayerInteractEvent(
                p, action, held.isEmpty() ? null : BlockViews.Stack.mirror(held, player.getInventory()::setChanged, v->player.setItemInHand(a.hand==null?InteractionHand.MAIN_HAND:a.hand,v)),
                a.pos == null ? null : blocks.block(level, a.pos),
                a.face == null ? BlockFace.SELF : BlockFace.valueOf(a.face.name()), hand,
                a.hit == null ? null
                              : new org.bukkit.util.Vector(a.hit.getLocation().x - a.pos.getX(),
                                                           a.hit.getLocation().y - a.pos.getY(),
                                                           a.hit.getLocation().z - a.pos.getZ()));
            if (a.blockPolicy != 0)
                event.setUseInteractedBlock(a.blockPolicy < 0 ? Event.Result.DENY : Event.Result.ALLOW);
            if (a.itemPolicy != 0)
                event.setUseItemInHand(a.itemPolicy < 0 ? Event.Result.DENY : Event.Result.ALLOW);
            if (a.cancelled) event.setCancelled(true);
            var initialBlock = event.useInteractedBlock();
            host.fire(event);
            if (event.useInteractedBlock() != initialBlock || a.cancelled)
                a.blockPolicy = policy(event.useInteractedBlock());
            a.itemPolicy = policy(event.useItemInHand());
            a.cancelled = a.itemPolicy < 0 && (a.blockPolicy < 0 || a.kind == Actions.Kind.RIGHT_ITEM);
            if (a.cancelled) {
                a.cancelled = true;
                a.result = InteractionResult.FAIL;
            }
        }
        default -> {
        }
        }
    }
    private static int policy(Event.Result r) {
        return r == Event.Result.DENY ? -1 : r == Event.Result.ALLOW ? 1 : 0;
    }

    private static final class Revive {
        static final java.lang.invoke.VarHandle DEAD;
        static {
            try{
                var type=net.minecraft.world.entity.LivingEntity.class;
                DEAD=java.lang.invoke.MethodHandles.privateLookupIn(type,java.lang.invoke.MethodHandles.lookup()).findVarHandle(type,"dead",boolean.class);
            }catch(ReflectiveOperationException failure){throw new ExceptionInInitializerError(failure);}
        }
    }
    static boolean receivesMobDeaths(){
        return org.bukkit.event.entity.EntityDeathEvent.getHandlerList().getRegisteredListeners().length!=0;
    }
    static void death(Host host,mc.unity.core.LivingFlow.Drops frame){
        var actor=frame.entity;
        if(!(host.views.entity(actor) instanceof org.bukkit.entity.LivingEntity target))return;
        var drops=new java.util.ArrayList<org.bukkit.inventory.ItemStack>();
        var originals=new java.util.IdentityHashMap<org.bukkit.inventory.ItemStack,net.minecraft.world.entity.item.ItemEntity>();
        for(var item:frame.items){
            if(item.isRemoved() || item.getItem().isEmpty())continue;
            var value=new BlockViews.Stack(item.getItem());
            drops.add(value);originals.put(value,item);
        }
        var event=new org.bukkit.event.entity.EntityDeathEvent(target,DamageEvents.source(host,actor,frame.source),drops,frame.experience);
        event.setReviveHealth(actor.getMaxHealth());
        host.fire(event);
        if(event.isCancelled()){
            frame.cancelled=true;frame.experience=0;
            Revive.DEAD.set(actor,false);actor.deathTime=0;
            var health=(float)event.getReviveHealth();
            actor.setHealth(Float.isFinite(health) && health>0 ? Math.min(health,actor.getMaxHealth()) : actor.getMaxHealth());
            if(actor.getPose()==net.minecraft.world.entity.Pose.DYING)actor.setPose(net.minecraft.world.entity.Pose.STANDING);
            return;
        }
        frame.experience=Math.max(0,event.getDroppedExp());
        var selected=new java.util.ArrayList<net.minecraft.world.entity.item.ItemEntity>();
        for(var value:event.getDrops()){
            var stack=BlockViews.Stack.nativeCopy(value);
            if(stack.isEmpty())continue;
            var item=originals.remove(value);
            if(item==null){
                item=new net.minecraft.world.entity.item.ItemEntity(frame.level,actor.getX(),actor.getY(),actor.getZ(),stack);
                item.setDefaultPickUpDelay();
            }else item.setItem(stack);
            selected.add(item);
        }
        frame.items.clear();frame.items.addAll(selected);
    }
    static boolean denyPickup(Host host,net.minecraft.world.entity.LivingEntity actor,net.minecraft.world.entity.item.ItemEntity item) {
        if(org.bukkit.event.entity.EntityPickupItemEvent.getHandlerList().getRegisteredListeners().length==0 &&
            (!(actor instanceof ServerPlayer) || org.bukkit.event.player.PlayerAttemptPickupItemEvent.getHandlerList().getRegisteredListeners().length==0
             && org.bukkit.event.player.PlayerPickupItemEvent.getHandlerList().getRegisteredListeners().length==0))return false;
        if(item.isRemoved() || item.getItem().isEmpty())return true;
        var stack=item.getItem();
        int remaining=stack.getCount();
        if(actor instanceof ServerPlayer player){
            var inventory=player.getInventory();
            for(var existing:inventory.getNonEquipmentItems()){
                if(!existing.isEmpty() && !net.minecraft.world.item.ItemStack.isSameItemSameComponents(existing,stack))continue;
                remaining-=Math.max(0,inventory.getMaxStackSize(stack)-existing.getCount());
                if(remaining<=0)break;
            }
            var off=player.getOffhandItem();
            if(net.minecraft.world.item.ItemStack.isSameItemSameComponents(off,stack))
                remaining-=Math.max(0,off.getMaxStackSize()-off.getCount());
            if(org.bukkit.event.player.PlayerAttemptPickupItemEvent.getHandlerList().getRegisteredListeners().length!=0){
                var attempt=new org.bukkit.event.player.PlayerAttemptPickupItemEvent(host.views.player(player),
                    (org.bukkit.entity.Item)host.views.entity(item),Math.max(0,remaining));
                host.fire(attempt);
                if(attempt.isCancelled() || item.isRemoved() || item.getItem()!=stack || stack.isEmpty())return true;
            }
            if(remaining==stack.getCount())return false;
            if(org.bukkit.event.player.PlayerPickupItemEvent.getHandlerList().getRegisteredListeners().length!=0){
                var legacy=new org.bukkit.event.player.PlayerPickupItemEvent(host.views.player(player),
                    (org.bukkit.entity.Item)host.views.entity(item),Math.max(0,remaining));
                host.fire(legacy);
                if(legacy.isCancelled() || item.isRemoved() || item.getItem()!=stack || stack.isEmpty())return true;
            }
        }else remaining-=actor.getEquipmentSlotForItem(stack).limit(stack.copy()).getCount();
        if(!(host.views.entity(actor) instanceof org.bukkit.entity.LivingEntity entity) ||
                !(host.views.entity(item) instanceof org.bukkit.entity.Item pickup))return false;
        var event=new org.bukkit.event.entity.EntityPickupItemEvent(entity,pickup,Math.max(0,remaining));
        host.fire(event);
        return event.isCancelled() || item.isRemoved() || item.getItem()!=stack || stack.isEmpty();
    }
    private static final ThreadLocal<java.util.Set<net.minecraft.world.entity.Mob>> targeting=new ThreadLocal<>();
    static net.minecraft.world.entity.LivingEntity target(Host host,net.minecraft.world.entity.Mob actor,net.minecraft.world.entity.LivingEntity next) {
        if(org.bukkit.event.entity.EntityTargetEvent.getHandlerList().getRegisteredListeners().length==0)return next;
        var previous=actor.getTarget();
        if(previous==next)return next;
        var active=targeting.get();
        if(active==null){active=java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());targeting.set(active);}
        if(!active.add(actor))return next;
        try{
            var reason=next!=null?org.bukkit.event.entity.EntityTargetEvent.TargetReason.UNKNOWN:
                previous!=null && !previous.isAlive()?org.bukkit.event.entity.EntityTargetEvent.TargetReason.TARGET_DIED:
                    org.bukkit.event.entity.EntityTargetEvent.TargetReason.FORGOT_TARGET;
            var target=next==null?null:(org.bukkit.entity.LivingEntity)host.views.entity(next);
            var event=new org.bukkit.event.entity.EntityTargetLivingEntityEvent(host.views.entity(actor),target,reason);
            host.fire(event);
            if(event.isCancelled())return previous;
            if(event.getTarget()==target)return next;
            if(event.getTarget()==null)return null;
            var raw=host.views.nativeEntity(event.getTarget());
            if(!(raw instanceof net.minecraft.world.entity.LivingEntity living) || actor.level()!=living.level() || !living.isAlive())return previous;
            return living;
        }finally{
            active.remove(actor);if(active.isEmpty())targeting.remove();
        }
    }
}
