package mc.unity.plugins;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.block.BlockFace;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.hanging.*;
import org.bukkit.event.player.PlayerDropItemEvent;

interface BukkitProtection extends mc.unity.api.ProtectionEvents {
    private Host host(){return (Host)this;}
    private boolean active(HandlerList handlers){return host().views!=null && handlers.getRegisteredListeners().length>0;}
    private boolean allow(Event event){host().fire(event);return !((Cancellable)event).isCancelled();}
    private org.bukkit.block.Block block(ServerLevel world,BlockPos pos){return host().views.blocks.block(world,pos);}
    private static BlockFace face(Direction direction){return BlockFace.valueOf(direction.name());}
    default boolean burn(ServerLevel world,BlockPos at,BlockPos from){
        return !active(BlockBurnEvent.getHandlerList()) || allow(new BlockBurnEvent(block(world,at),from==null?null:block(world,from)));
    }
    default boolean ignite(ServerLevel world,BlockPos at,BlockPos from,Entity actor,String cause){
        return !active(BlockIgniteEvent.getHandlerList()) || allow(new BlockIgniteEvent(block(world,at),BlockIgniteEvent.IgniteCause.valueOf(cause),
            actor==null?null:host().views.entity(actor),from==null?null:block(world,from)));
    }
    default BlockState spread(ServerLevel world,BlockPos at,BlockPos from,BlockState state){
        if(!active(BlockSpreadEvent.getHandlerList()))return state;
        var next=new AtomicReference<>(state);
        var event=new BlockSpreadEvent(block(world,at),block(world,from),host().views.blocks.snapshot(world,at,next));
        return allow(event)?next.get():null;
    }
    default boolean flow(ServerLevel world,BlockPos from,Direction direction){
        return !active(BlockFromToEvent.getHandlerList()) || allow(new BlockFromToEvent(block(world,from),face(direction)));
    }
    default boolean pistonListening(boolean extend){return active(extend?BlockPistonExtendEvent.getHandlerList():BlockPistonRetractEvent.getHandlerList());}
    default boolean piston(ServerLevel world,BlockPos at,Direction direction,boolean extend,List<BlockPos> affected){
        var moved=affected.stream().map(pos->block(world,pos)).toList();
        return allow(extend?new BlockPistonExtendEvent(block(world,at),moved,face(direction)):
            new BlockPistonRetractEvent(block(world,at),moved,face(direction)));
    }
    default boolean changeBlock(Entity actor,BlockPos at,BlockState next){
        return !active(EntityChangeBlockEvent.getHandlerList()) || allow(new EntityChangeBlockEvent(host().views.entity(actor),block((ServerLevel)actor.level(),at),BlockViews.data(next)));
    }
    default boolean hangingPlace(BlockAttachedEntity entity,UseOnContext ctx){
        if(!active(HangingPlaceEvent.getHandlerList()) || !(host().views.entity(entity) instanceof org.bukkit.entity.Hanging hanging))return true;
        var player=ctx.getPlayer() instanceof ServerPlayer p?host().views.player(p):null;
        return allow(new HangingPlaceEvent(hanging,player,block((ServerLevel)ctx.getLevel(),ctx.getClickedPos()),face(ctx.getClickedFace()),
            ctx.getHand()==net.minecraft.world.InteractionHand.MAIN_HAND?org.bukkit.inventory.EquipmentSlot.HAND:org.bukkit.inventory.EquipmentSlot.OFF_HAND,
            new BlockViews.Stack(ctx.getItemInHand())));
    }
    default boolean hangingBreak(BlockAttachedEntity entity,DamageSource source,String reason){
        if(!active(HangingBreakEvent.getHandlerList()) || !(host().views.entity(entity) instanceof org.bukkit.entity.Hanging hanging))return true;
        var cause=HangingBreakEvent.RemoveCause.valueOf(reason);
        var actor=source==null?null:source.getEntity()!=null?source.getEntity():source.getDirectEntity();
        return allow(actor==null?new HangingBreakEvent(hanging,cause):new HangingBreakByEntityEvent(hanging,host().views.entity(actor),DamageEvents.source(host(),entity,source),cause));
    }
    default boolean dropItem(ServerPlayer p,ItemEntity item){
        return !active(PlayerDropItemEvent.getHandlerList()) || allow(new PlayerDropItemEvent(host().views.player(p),(org.bukkit.entity.Item)host().views.entity(item)));
    }
}
