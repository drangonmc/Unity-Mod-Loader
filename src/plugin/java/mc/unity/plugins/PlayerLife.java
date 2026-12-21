package mc.unity.plugins;

import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.portal.TeleportTransition;
import org.bukkit.NamespacedKey;
import org.bukkit.Location;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.persistence.PersistentDataType;

final class PlayerLife {
    private final Host host;
    private final Map<ServerPlayer,PlayerDeathEvent> plans=new WeakHashMap<>();
    private static final NamespacedKey LEGACY_RESPAWN=new NamespacedKey("unity","death_state");

    // Remember ownership by identity. Equal stacks deliberately added by a plugin are independent drops.
    static void reconcile(PlayerDeathEvent event, boolean initiallyKept, List<org.bukkit.inventory.ItemStack> originals) {
        if(event.getKeepInventory()){
            var originalSet=Collections.newSetFromMap(new IdentityHashMap<org.bukkit.inventory.ItemStack,Boolean>());
            originalSet.addAll(originals);
            event.getDrops().removeIf(originalSet::contains);
        }else if(initiallyKept){
            event.getDrops().addAll(originals);
        }
    }
    PlayerLife(Host host){this.host=host;}
    boolean dying(ServerPlayer p,DamageSource source){
        if(PlayerDeathEvent.getHandlerList().getRegisteredListeners().length==0)return false;
        var world=p.level();boolean keep=world.getGameRules().get(GameRules.KEEP_INVENTORY)||p.isSpectator();
        var originals=new ArrayList<org.bukkit.inventory.ItemStack>();
        var inv=p.getInventory();
        for(int i=0;i<inv.getContainerSize();i++){
            var stack=inv.getItem(i);
            if(!stack.isEmpty() && !EnchantmentHelper.has(stack,EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP))
                originals.add(new BlockViews.Stack(stack));
        }
        var owner=(mc.unity.core.Attachments.Owner)p;
        var pending=mc.unity.core.Attachments.find(owner,mc.unity.runtime.ProtectionHooks.REFUNDS);
        if(pending!=null)for(var stack:pending)if(!stack.isEmpty())originals.add(new BlockViews.Stack(stack));
        var drops=new ArrayList<org.bukkit.inventory.ItemStack>();
        if(!keep)drops.addAll(originals);
        var msg=host.adventure(p.getCombatTracker().getDeathMessage());
        var event=new PlayerDeathEvent(host.views.player(p),DamageEvents.source(host,p,source),drops,
            keep?0:p.getExperienceReward(world,source.getEntity()),0,0,0,msg,world.getGameRules().get(GameRules.SHOW_DEATH_MESSAGES),!keep);
        event.setKeepInventory(keep);event.setKeepLevel(keep);
        host.fire(event);
        if(event.isCancelled()){float health=(float)event.getReviveHealth();p.setHealth(Float.isFinite(health) && health>0?Math.min(health,p.getMaxHealth()):p.getMaxHealth());return true;}
        reconcile(event,keep,originals);
        if(!event.getKeepInventory() && pending!=null)
            mc.unity.core.Attachments.set(owner,mc.unity.runtime.ProtectionHooks.REFUNDS,null);
        if(keep && !event.getKeepInventory() && !p.isSpectator() && !event.shouldDropExperience() && event.getDroppedExp()==0){
            event.setKeepLevel(false);
            event.setShouldDropExperience(true);
            event.setDroppedExp((int)Math.min(100L,7L*Math.max(0,p.experienceLevel)));
        }
        plans.put(p,event);
        int[] xp=event.getKeepLevel()?new int[]{1,p.experienceLevel,p.totalExperience,Float.floatToIntBits(p.experienceProgress)}:
            new int[]{0,event.getNewLevel(),event.getNewTotalExp(),event.getNewExp()};
        var state=new net.minecraft.nbt.CompoundTag();
        state.putIntArray("xp",xp);
        mc.unity.core.Attachments.set(owner,mc.unity.core.PluginData.DEATH_STATE,state);
        return false;
    }
    boolean equipment(ServerPlayer p){
        var e=plans.get(p);if(e==null)return false;
        mc.unity.runtime.ProtectionHooks.deathRefunds(p,e.getKeepInventory());
        if(!e.getKeepInventory()){
            var inv=p.getInventory();
            var kept=new ArrayList<ItemStack>();
            for(var value:e.getItemsToKeep()){var stack=BlockViews.Stack.nativeCopy(value);if(!stack.isEmpty())kept.add(stack);}
            // Keep matching stacks in their old slots. A plugin may also supply a new retained stack.
            for(int i=0;i<inv.getContainerSize();i++){
                var old=inv.getItem(i);
                if(old.isEmpty())continue;
                int match=-1;
                for(int j=0;j<kept.size();j++)if(ItemStack.matches(old,kept.get(j))){match=j;break;}
                if(match<0)inv.setItem(i,ItemStack.EMPTY);else kept.remove(match);
            }
            for(var item:kept)inv.add(item);
        }
        for(var value:e.getDrops()){var stack=BlockViews.Stack.nativeCopy(value);if(!stack.isEmpty())p.drop(stack,true,false);}
        p.getInventory().setChanged();return true;
    }
    int xp(ServerPlayer p,int vanilla){
        var e=plans.get(p);return e==null?vanilla:e.shouldDropExperience()?Math.max(0,e.getDroppedExp()):0;
    }
    boolean show(ServerPlayer p,boolean original){var e=plans.get(p);return e==null?original:e.getShowDeathMessages() && e.deathMessage()!=null;}
    net.minecraft.network.chat.Component message(ServerPlayer p,net.minecraft.network.chat.Component original){
        var e=plans.get(p);return e==null?original:host.nativeReason(e.deathMessage());
    }
    void forget(ServerPlayer p){plans.remove(p);}
    void restored(ServerPlayer p,ServerPlayer old,boolean alive){
        plans.remove(old);host.clearMove(p);
        if(alive)return;
        var state=mc.unity.core.Attachments.set((mc.unity.core.Attachments.Owner)old,mc.unity.core.PluginData.DEATH_STATE,null);
        if(p!=old)mc.unity.core.Attachments.set((mc.unity.core.Attachments.Owner)p,mc.unity.core.PluginData.DEATH_STATE,null);
        var data=PersistentTags.entity(old);
        var xp=state==null?data.get(LEGACY_RESPAWN,PersistentDataType.INTEGER_ARRAY):state.getIntArray("xp").orElse(null);
        if(xp==null || xp.length!=4)return;
        if(p!=old)p.getInventory().replaceWith(old.getInventory());
        p.setExperienceLevels(xp[1]);p.totalExperience=xp[2];
        if(xp[0]==1)p.experienceProgress=Float.intBitsToFloat(xp[3]);else p.setExperiencePoints(xp[3]);
        if(state==null){data.remove(LEGACY_RESPAWN);PersistentTags.entity(p).remove(LEGACY_RESPAWN);}
    }
    TeleportTransition respawn(ServerPlayer p,TeleportTransition t,boolean alive){
        host.clearMove(p);
        if(PlayerRespawnEvent.getHandlerList().getRegisteredListeners().length==0)return t;
        var cfg=p.getRespawnConfig();boolean anchor=false,bed=false;
        if(cfg!=null && !t.missingRespawnBlock()){
            var key=cfg.respawnData();var level=p.level().getServer().getLevel(key.dimension());
            if(level!=null){var state=level.getBlockState(key.pos());anchor=state.is(net.minecraft.world.level.block.Blocks.RESPAWN_ANCHOR);
                bed=state.is(net.minecraft.tags.BlockTags.BEDS);}
        }
        var at=t.position();var loc=new Location(host.views.world(t.newLevel()),at.x,at.y,at.z,t.yRot(),t.xRot());
        var e=new PlayerRespawnEvent(host.views.player(p),loc.clone(),bed,anchor,t.missingRespawnBlock(),
            alive?PlayerRespawnEvent.RespawnReason.END_PORTAL:PlayerRespawnEvent.RespawnReason.DEATH);
        host.fire(e);var dest=e.getRespawnLocation();if(loc.equals(dest))return t;
        dest.checkFinite();
        return new TeleportTransition(((NativeWorldView)Objects.requireNonNull(dest.getWorld())).unityLevel(),
            new net.minecraft.world.phys.Vec3(dest.getX(),dest.getY(),dest.getZ()),t.deltaMovement(),dest.getYaw(),dest.getPitch(),
            t.missingRespawnBlock(),t.asPassenger(),Set.of(),t.postTeleportTransition());
    }
}
