package mc.unity.adapter.common;

import java.util.*;
import mc.unity.adapter.fabric.LoaderView;
import mc.unity.adapter.forge.*;
import mc.unity.adapter.neoforge.NeoBus;
import mc.unity.core.Events;
import net.fabricmc.fabric.api.entity.event.v1.*;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.advancements.*;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.*;
import net.minecraft.server.level.*;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.event.entity.player.*;
import net.minecraftforge.event.level.ChunkEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;

/** Bridge vanilla operations exactly once. Full Fabric uses its own injected callbacks. */
public final class PlaySignals {
    private PlaySignals() {}
    private static final List<Class<?>> TYPES=List.of(
        net.neoforged.neoforge.registries.datamaps.DataMapsUpdatedEvent.class,
        net.neoforged.neoforge.event.ServerChatEvent.class,
        net.neoforged.neoforge.event.level.PistonEvent.Pre.class,
        net.neoforged.neoforge.event.level.PistonEvent.Post.class,
        net.neoforged.neoforge.event.entity.living.LivingHealEvent.class,
        net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck.class,
        FinalizeSpawnEvent.class,
        net.neoforged.neoforge.event.entity.player.PlayerEvent.ItemCraftedEvent.class,
        net.neoforged.neoforge.event.entity.player.PlayerEvent.ItemSmeltedEvent.class,
        net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent.class,
        net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent.class,
        net.neoforged.neoforge.event.entity.player.AdvancementEvent.AdvancementEarnEvent.class,
        net.neoforged.neoforge.event.entity.player.AdvancementEvent.AdvancementProgressEvent.class);
    public static boolean supports(Class<?> listener,Set<String> active){
        boolean hit=InteractionEvents.handles(listener,active) | WorldEvents.handles(listener,active);
        for(var type:TYPES)if(listener.isAssignableFrom(type)){
            active.add(type.getName());
            hit=true;
        }
        return hit;
    }
    public static void wire(){
        InteractionEvents.wire();
        Events.RESPAWNED.listen(r->{
            if(PlayerEvent.PlayerRespawnEvent.BUS.hasListeners())
                PlayerEvent.PlayerRespawnEvent.BUS.post(new PlayerEvent.PlayerRespawnEvent(r.player(),r.alive()));
            if(NeoBus.clientEvent(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent.class))
                NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(r.player(),r.alive()));
        });
        Events.CHUNK_LOAD.listen(e->{
            if(!ChunkEvent.Load.BUS.hasListeners() && !ChunkEvent.BUS.hasListeners())return;
            var event=new ChunkEvent.Load(e.chunk(),e.fresh());
            ChunkEvent.BUS.post(event);
            ChunkEvent.Load.BUS.post(event);
        });
        Events.CHUNK_UNLOAD.listen(chunk->{
            if(!ChunkEvent.Unload.BUS.hasListeners() && !ChunkEvent.BUS.hasListeners())return;
            var event=new ChunkEvent.Unload(chunk);
            ChunkEvent.BUS.post(event);
            ChunkEvent.Unload.BUS.post(event);
        });
    }
    public static void clear(){
        InteractionEvents.clear();
        WorldEvents.clear();
        net.minecraftforge.common.CreativeModeTabRegistry.clear();
        net.neoforged.neoforge.common.CreativeModeTabRegistry.clear();
        for(var bus:List.of(PlayerEvent.PlayerRespawnEvent.BUS,PlayerEvent.PlayerChangedDimensionEvent.BUS,
              PlayerEvent.ItemCraftedEvent.BUS,PlayerEvent.ItemSmeltedEvent.BUS,PlayerDestroyItemEvent.BUS,
              PlayerContainerEvent.BUS,PlayerContainerEvent.Open.BUS,PlayerContainerEvent.Close.BUS,
              ChunkEvent.BUS,ChunkEvent.Load.BUS,ChunkEvent.Unload.BUS,MobSpawnEvent.PositionCheck.BUS,
              AdvancementEvent.AdvancementProgressEvent.BUS,AdvancementEvent.AdvancementEarnEvent.BUS))
            ((CommandBus<?>)bus).clear();
        ((CancelBus<?>)LivingHealEvent.BUS).clearFamily();
        ((CancelBus<?>)ServerChatEvent.BUS).clearFamily();
        ((CancelBus<?>)net.minecraftforge.event.level.PistonEvent.Pre.BUS).clearFamily();
        ((CommandBus<?>)net.minecraftforge.event.level.PistonEvent.Post.BUS).clear();
    }
    public static void menu(Player player,AbstractContainerMenu menu,boolean open){
        var bus=open?PlayerContainerEvent.Open.BUS:PlayerContainerEvent.Close.BUS;
        if(!bus.hasListeners() && !PlayerContainerEvent.BUS.hasListeners())return;
        PlayerContainerEvent evt=open?new PlayerContainerEvent.Open(player,menu):new PlayerContainerEvent.Close(player,menu);
        PlayerContainerEvent.BUS.post(evt);
        bus.post(evt);
    }
    public static void destroyed(Player player,ItemStack original,InteractionHand hand){
        if(PlayerDestroyItemEvent.BUS.hasListeners())
            PlayerDestroyItemEvent.BUS.post(new PlayerDestroyItemEvent(player,original,hand==null?null:
                hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND));
    }
    public static float heal(LivingEntity entity,float amount){
        boolean cancelled=false;
        if(LivingHealEvent.BUS.hasListeners()){
            var event=new LivingHealEvent(entity,amount);
            cancelled=LivingHealEvent.BUS.post(event);
            amount=event.getAmount();
        }
        if(NeoBus.clientEvent(net.neoforged.neoforge.event.entity.living.LivingHealEvent.class)){
            var event=new net.neoforged.neoforge.event.entity.living.LivingHealEvent(entity,amount);
            event.setCanceled(cancelled);
            NeoForge.EVENT_BUS.post(event);
            amount=event.getAmount();
            cancelled|=event.isCanceled();
        }
        if(cancelled || !(amount>0))return 0;
        if(entity.level() instanceof ServerLevel level && level.getServer().isSameThread()){
            var host=mc.unity.runtime.ServerHooks.pluginHost();
            if(host!=null && entity.isAlive())amount=host.regain(entity,amount,"CUSTOM");
        }
        return amount;
    }
    public static void crafted(Player player,ItemStack stack,Container grid){
        if(PlayerEvent.ItemCraftedEvent.BUS.hasListeners())
            PlayerEvent.ItemCraftedEvent.BUS.post(new PlayerEvent.ItemCraftedEvent(player,stack,grid));
        if(NeoBus.clientEvent(net.neoforged.neoforge.event.entity.player.PlayerEvent.ItemCraftedEvent.class))
            net.neoforged.neoforge.event.EventHooks.firePlayerCraftingEvent(player,stack,grid);
    }
    public static void smelted(Player player,ItemStack stack,int count){
        if(count<=0)return;
        if(PlayerEvent.ItemSmeltedEvent.BUS.hasListeners())
            PlayerEvent.ItemSmeltedEvent.BUS.post(new PlayerEvent.ItemSmeltedEvent(player,stack));
        if(NeoBus.clientEvent(net.neoforged.neoforge.event.entity.player.PlayerEvent.ItemSmeltedEvent.class))
            NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.ItemSmeltedEvent(player,stack,count));
    }
    public static boolean progress(AdvancementProgress state,String name,ServerPlayer player,AdvancementHolder key,boolean grant){
        if(!(grant?state.grantProgress(name):state.revokeProgress(name)))return false;
        if(AdvancementEvent.AdvancementProgressEvent.BUS.hasListeners())
            AdvancementEvent.AdvancementProgressEvent.BUS.post(new AdvancementEvent.AdvancementProgressEvent(player,key,state,name,
                grant?AdvancementEvent.AdvancementProgressEvent.ProgressType.GRANT:AdvancementEvent.AdvancementProgressEvent.ProgressType.REVOKE));
        if(NeoBus.clientEvent(net.neoforged.neoforge.event.entity.player.AdvancementEvent.AdvancementProgressEvent.class))
            NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.AdvancementEvent.AdvancementProgressEvent(player,key,state,name,
                grant?net.neoforged.neoforge.event.entity.player.AdvancementEvent.AdvancementProgressEvent.ProgressType.GRANT:
                    net.neoforged.neoforge.event.entity.player.AdvancementEvent.AdvancementProgressEvent.ProgressType.REVOKE));
        return true;
    }
    public static void earned(ServerPlayer player,AdvancementHolder key){
        var host=mc.unity.runtime.ServerHooks.pluginHost();
        if(host!=null)host.advancement(player,key);
        if(AdvancementEvent.AdvancementEarnEvent.BUS.hasListeners())
            AdvancementEvent.AdvancementEarnEvent.BUS.post(new AdvancementEvent.AdvancementEarnEvent(player,key));
        if(NeoBus.clientEvent(net.neoforged.neoforge.event.entity.player.AdvancementEvent.AdvancementEarnEvent.class))
            NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.AdvancementEvent.AdvancementEarnEvent(player,key));
    }
    public static void dimension(ServerPlayer player,ServerLevel before){
        var after=player.level();
        if(after==before)return;
        if(PlayerEvent.PlayerChangedDimensionEvent.BUS.hasListeners())
            PlayerEvent.PlayerChangedDimensionEvent.BUS.post(new PlayerEvent.PlayerChangedDimensionEvent(player,before.dimension(),after.dimension()));
        if(NeoBus.clientEvent(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent.class))
            NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent(player,before.dimension(),after.dimension()));
        if(!LoaderView.upstream())ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.invoker().afterChangeLevel(player,before,after);
    }
    public static void moved(Entity result,Entity previous,ServerLevel before,ServerLevel after){
        if(result!=null && before!=after && !(previous instanceof ServerPlayer) && !LoaderView.upstream())
            ServerEntityLevelChangeEvents.AFTER_ENTITY_CHANGE_LEVEL.invoker().afterChangeLevel(previous,result,before,after);
    }
    public static void killed(LivingEntity victim,net.minecraft.world.damagesource.DamageSource source){
        var killer=source.getEntity();
        if(killer!=null && victim.level() instanceof ServerLevel world && !LoaderView.upstream())
            ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.invoker().afterKilledOtherEntity(world,killer,victim,source);
    }
    public static PlayerChatMessage chat(PlayerChatMessage message,ServerPlayer sender){
        var original=message.decoratedContent();
        var text=original;
        boolean cancelled=false;
        if(ServerChatEvent.BUS.hasListeners()){
            var event=new ServerChatEvent(sender,message.signedContent(),text);
            cancelled=ServerChatEvent.BUS.post(event);
            text=event.getMessage();
        }
        if(NeoBus.clientEvent(net.neoforged.neoforge.event.ServerChatEvent.class)){
            var event=new net.neoforged.neoforge.event.ServerChatEvent(sender,message.signedContent(),text);
            event.setCanceled(cancelled);
            NeoForge.EVENT_BUS.post(event);
            cancelled|=event.isCanceled();
            text=event.getMessage();
        }
        return cancelled?null:text==original?message:message.withUnsignedContent(text);
    }
    public static boolean command(PlayerChatMessage message,CommandSourceStack source,ChatType.Bound bound){
        if(LoaderView.upstream())return true;
        if(!ServerMessageEvents.ALLOW_COMMAND_MESSAGE.invoker().allowCommandMessage(message,source,bound))return false;
        ServerMessageEvents.COMMAND_MESSAGE.invoker().onCommandMessage(message,source,bound);
        return true;
    }
    public static boolean playerMessage(PlayerChatMessage message,ServerPlayer player,ChatType.Bound bound){
        if(LoaderView.upstream())return true;
        if(!ServerMessageEvents.ALLOW_CHAT_MESSAGE.invoker().allowChatMessage(message,player,bound))return false;
        ServerMessageEvents.CHAT_MESSAGE.invoker().onChatMessage(message,player,bound);
        return true;
    }
    public static boolean systemMessage(PlayerList list,Component message,boolean overlay){
        if(LoaderView.upstream())return true;
        var server=list.getServer();
        if(!ServerMessageEvents.ALLOW_GAME_MESSAGE.invoker().allowGameMessage(server,message,overlay))return false;
        ServerMessageEvents.GAME_MESSAGE.invoker().onGameMessage(server,message,overlay);
        return true;
    }
    public static boolean piston(Level level,net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state,int event,boolean post){
        if(event<0 || event>2)return false;
        var direction=state.getValue(net.minecraft.world.level.block.piston.PistonBaseBlock.FACING);
        boolean extending=event==0;
        if(post){
            if(net.minecraftforge.event.level.PistonEvent.Post.BUS.hasListeners())
                net.minecraftforge.event.ForgeEventFactory.onPistonMovePost(level,pos,direction,extending);
            if(NeoBus.clientEvent(net.neoforged.neoforge.event.level.PistonEvent.Post.class))
                net.neoforged.neoforge.event.EventHooks.onPistonMovePost(level,pos,direction,extending);
            return false;
        }
        boolean veto=net.minecraftforge.event.level.PistonEvent.Pre.BUS.hasListeners() &&
            net.minecraftforge.event.ForgeEventFactory.onPistonMovePre(level,pos,direction,extending);
        if(NeoBus.clientEvent(net.neoforged.neoforge.event.level.PistonEvent.Pre.class)){
            var move=extending?net.neoforged.neoforge.event.level.PistonEvent.PistonMoveType.EXTEND:
                net.neoforged.neoforge.event.level.PistonEvent.PistonMoveType.RETRACT;
            var request=new net.neoforged.neoforge.event.level.PistonEvent.Pre(level,pos,direction,move);
            request.setCanceled(veto);
            veto|=NeoForge.EVENT_BUS.post(request).isCanceled();
        }
        return veto;
    }
    public static boolean spawnListening(){return NeoBus.clientEvent(FinalizeSpawnEvent.class);}
    public static MobSpawnEvent.FinalizeSpawn finalizeSpawn(MobSpawnEvent.FinalizeSpawn forge,boolean cancelled){
        if(spawnListening()){
            var event=new FinalizeSpawnEvent(forge.getEntity(),forge.getLevel(),forge.getX(),forge.getY(),forge.getZ(),
                forge.getDifficulty(),forge.getSpawnReason(),forge.getSpawnData(),null);
            event.setCanceled(cancelled);
            NeoForge.EVENT_BUS.post(event);
            cancelled|=event.isCanceled();
            forge.setDifficulty(event.getDifficulty());
            forge.setSpawnData(event.getSpawnData());
        }
        return cancelled?null:forge;
    }
    public static int spawnPosition(Mob mob,LevelAccessor access,EntitySpawnReason reason){
        if(access instanceof ServerLevelAccessor level){
            boolean allow=false,deny=false;
            if(MobSpawnEvent.PositionCheck.BUS.hasListeners()){
                var event=new MobSpawnEvent.PositionCheck(mob,level,reason,null);
                MobSpawnEvent.PositionCheck.BUS.post(event);
                allow=event.getResult().isAllowed();
                deny=event.getResult().isDenied();
            }
            if(NeoBus.clientEvent(net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck.class)){
                var event=new net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck(mob,level,reason,null);
                NeoForge.EVENT_BUS.post(event);
                switch(event.getResult()){
                    case SUCCEED -> allow=true;
                    case FAIL -> deny=true;
                }
            }
            if(deny||allow)return deny?-1:1;
        }
        return 0;
    }
}