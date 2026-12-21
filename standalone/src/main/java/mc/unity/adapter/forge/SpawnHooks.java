package mc.unity.adapter.forge;

import mc.unity.core.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.*;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.LogicalSide;

public final class SpawnHooks {
    public interface Mark {
        boolean unitySpawnCancelled();
        void unityCancelSpawn(boolean cancelled);
    }
    public static void beforeCancel(Mob mob){
        if(mob.level() instanceof net.minecraft.server.level.ServerLevel level && level.getEntity(mob.getId())==mob)
            throw new IllegalStateException("Spawn cancellation was requested after the mob entered its level");
    }
    public static boolean blocked(Object entity){return entity instanceof Mark mark && mark.unitySpawnCancelled();}
    public static void install(){
        Events.ENTITY_JOIN.listen(join->{if(blocked(join.entity))join.cancelled=true;});
        LivingFlow.DEATH.listen(frame->{
            var bus=LivingDeathEvent.BUS;
            if(bus.hasListeners())frame.cancelled=((CancelBus<LivingDeathEvent>)bus).post(new LivingDeathEvent(frame.entity,frame.source),frame.cancelled);
        });
        Events.LEVEL_TIME_PRE.listen(t->{var bus=TickEvent.LevelTickEvent.Pre.BUS;if(bus.hasListeners())
            bus.post(new TickEvent.LevelTickEvent.Pre(t.level().isClientSide()?LogicalSide.CLIENT:LogicalSide.SERVER,t.level(),t.time()));});
        Events.LEVEL_TIME_POST.listen(t->{var bus=TickEvent.LevelTickEvent.Post.BUS;if(bus.hasListeners())
            bus.post(new TickEvent.LevelTickEvent.Post(t.level().isClientSide()?LogicalSide.CLIENT:LogicalSide.SERVER,t.level(),t.time()));});
    }
    public static void clear(){
        ((CancelBus<?>)net.minecraftforge.event.level.BlockEvent.FarmlandTrampleEvent.BUS).clearFamily();
        ((CancelBus<?>)net.minecraftforge.event.level.BlockEvent.PortalSpawnEvent.BUS).clearFamily();
        ((CancelBus<?>)net.minecraftforge.event.level.BlockEvent.BlockToolModificationEvent.BUS).clearFamily();
        ((CancelBus<?>)LivingDeathEvent.BUS).clearFamily();((CancelBus<?>)MobSpawnEvent.FinalizeSpawn.BUS).clearFamily();
        ((CancelBus<?>)PlayerEvent.BreakSpeed.BUS).clearFamily();((CancelBus<?>)net.minecraftforge.event.level.BlockEvent.NeighborNotifyEvent.BUS).clearFamily();
        ((CommandBus<?>)TickEvent.LevelTickEvent.Pre.BUS).clear();((CommandBus<?>)TickEvent.LevelTickEvent.Post.BUS).clear();
        ((CommandBus<?>)PlayerEvent.HarvestCheck.BUS).clear();
        position.remove();
    }
    private static final ThreadLocal<BlockPos> position=new ThreadLocal<>();
    public static float speed(Player player,BlockState state,BlockPos pos){
        if(!PlayerEvent.BreakSpeed.BUS.hasListeners() && !net.neoforged.neoforge.event.EventHooks.unityBreakSpeedListening())return player.getDestroySpeed(state);
        var previous=position.get();position.set(pos);
        try{return player.getDestroySpeed(state);}finally{if(previous==null)position.remove();else position.set(previous);}
    }
    public static float result(float original,Player player,BlockState state){
        var bus=PlayerEvent.BreakSpeed.BUS;
        if (bus.hasListeners()) {
            var event=new PlayerEvent.BreakSpeed(player,state,original,position.get());
            if (bus.post(event)) return -1;
            original=event.getNewSpeed();
        }
        return net.neoforged.neoforge.event.EventHooks.getBreakSpeed(player,state,original,position.get());
    }
}

