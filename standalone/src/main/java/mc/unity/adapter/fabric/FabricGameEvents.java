package mc.unity.adapter.fabric;
import mc.unity.core.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.*;
import net.minecraft.world.InteractionResult;
public final class FabricGameEvents implements Actions.Adapter {
    public static void wire() {
        Events.SERVER_ABOUT_TO_START.listen(
            s -> ServerLifecycleEvents.SERVER_STARTING.invoker().onServerStarting(s));
        Events.SERVER_STARTED.listen(s -> ServerLifecycleEvents.SERVER_STARTED.invoker().onServerStarted(s));
        Events.SERVER_STOPPING.listen(s -> ServerLifecycleEvents.SERVER_STOPPING.invoker().onServerStopping(s));
        Events.SERVER_STOPPED.listen(s -> ServerLifecycleEvents.SERVER_STOPPED.invoker().onServerStopped(s));
        Events.ENTITY_JOIN.listen(Byte.MIN_VALUE,v->{
            if(v.cancelled)return;
            if(v.entity.level() instanceof net.minecraft.server.level.ServerLevel world &&
               !ServerEntityEvents.ALLOW_LOAD.invoker().onAllowLoad(v.entity,world,mc.unity.runtime.WorldActions.spawnReason(v.entity),v.loaded))v.cancelled=true;
        });
        Events.EQUIPMENT.listen(e->ServerEntityEvents.EQUIPMENT_CHANGE.invoker().onChange(e.entity(),e.slot(),e.previous(),e.current()));
        Events.ENTITY_LOADED.listen(e->ServerEntityEvents.ENTITY_LOAD.invoker().onLoad(e,(net.minecraft.server.level.ServerLevel)e.level()));
        Events.ENTITY_UNLOADING.listen(e->ServerEntityEvents.ENTITY_UNLOAD.invoker().onUnload(e,(net.minecraft.server.level.ServerLevel)e.level()));
        Events.START_TRACKING.listen(e->net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents.START_TRACKING.invoker().onStartTracking(e.target(),e.viewer()));
        Events.STOP_TRACKING.listen(e->net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents.STOP_TRACKING.invoker().onStopTracking(e.target(),e.viewer()));
        Events.CHUNK_LOAD.listen(e->{
            if(e.chunk().getLevel() instanceof net.minecraft.server.level.ServerLevel world){
                ServerChunkEvents.CHUNK_LOAD.invoker().onChunkLoad(world,e.chunk(),e.fresh());
                if(e.fresh())ServerChunkEvents.CHUNK_GENERATE.invoker().onChunkGenerate(world,e.chunk());
            }
        });
        Events.CHUNK_UNLOAD.listen(chunk->{
            if(chunk.getLevel() instanceof net.minecraft.server.level.ServerLevel world)ServerChunkEvents.CHUNK_UNLOAD.invoker().onChunkUnload(world,chunk);
        });
        Events.BLOCK_ENTITY_LOAD.listen(e->ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.invoker().onLoad(e.entity(),e.level()));
        Events.BLOCK_ENTITY_UNLOAD.listen(e->ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.invoker().onUnload(e.entity(),e.level()));
        Events.LEVEL_LOAD.listen(
            level -> ServerLevelEvents.LOAD.invoker().onLevelLoad(level.getServer(), level));
        Events.LEVEL_UNLOAD.listen(
            level -> ServerLevelEvents.UNLOAD.invoker().onLevelUnload(level.getServer(), level));
        Events.LEVEL_TICK_PRE.listen(level -> ServerTickEvents.START_LEVEL_TICK.invoker().onStartTick(level));
        Events.LEVEL_TICK_POST.listen(level -> ServerTickEvents.END_LEVEL_TICK.invoker().onEndTick(level));
        Events.SERVER_TICK_PRE.listen(
            (server, time) -> ServerTickEvents.START_SERVER_TICK.invoker().onStartTick(server));
        Events.SERVER_TICK_POST.listen(
            (server, time) -> ServerTickEvents.END_SERVER_TICK.invoker().onEndTick(server));
        Actions.attach(new FabricGameEvents());
    }
    public boolean handles(Actions.Kind kind) {
        return kind == Actions.Kind.RIGHT_BLOCK && ((SessionEvent<?>)UseBlockCallback.EVENT).subscribed() ||
            kind == Actions.Kind.RIGHT_ITEM && ((SessionEvent<?>)UseItemCallback.EVENT).subscribed();
    }
    public void accept(Actions.Action a) {
        if (a.level.isClientSide() || a.cancelled)
            return;
        var result = a.kind == Actions.Kind.RIGHT_BLOCK
                         ? UseBlockCallback.EVENT.invoker().interact(a.player, a.level, a.hand, a.hit)
                         : UseItemCallback.EVENT.invoker().interact(a.player, a.level, a.hand);
        if (result != InteractionResult.PASS) {
            a.result = result;
            a.cancelled = true;
        }
    }
}
