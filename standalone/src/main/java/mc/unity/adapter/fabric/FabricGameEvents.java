package mc.unity.adapter.fabric;
import mc.unity.core.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
public final class FabricGameEvents implements Actions.Adapter {
    private static final class Conditions {
        static final boolean READY=register();
        private static boolean register(){new net.fabricmc.fabric.impl.resource.conditions.ResourceConditionsImpl().onInitialize();return true;}
    }
    public static void wire() {
        PlayNetwork.beforeFreeze(LightRecipes::freeze);
        Events.INIT.listen(ignored->{if(!Conditions.READY)throw new IllegalStateException("Condition registration failed");});
        Events.RESTORED.listen(r->ServerPlayerEvents.COPY_FROM.invoker().copyFromPlayer(r.old(),r.player(),r.alive()));
        Events.RESPAWNED.listen(r->ServerPlayerEvents.AFTER_RESPAWN.invoker().afterRespawn(r.old(),r.player(),r.alive()));
        Events.PLAY_INIT.listen(h->ServerPlayConnectionEvents.INIT.invoker().onPlayInit(h,h.getPlayer().level().getServer()));
        Events.PLAYER_LOGIN.listen(p->{ServerPlayerEvents.JOIN.invoker().onJoin(p);ServerPlayConnectionEvents.JOIN.invoker().onPlayReady(p.connection,ServerPlayNetworking.getSender(p),p.level().getServer());});
        Events.PLAYER_LOGOUT.listen(p->{ServerPlayConnectionEvents.DISCONNECT.invoker().onPlayDisconnect(p.connection,p.level().getServer());ServerPlayerEvents.LEAVE.invoker().onLeave(p);});
        Events.SERVER_ABOUT_TO_START.listen(
            s -> ServerLifecycleEvents.SERVER_STARTING.invoker().onServerStarting(s));
        Events.SERVER_STARTED.listen(net.fabricmc.fabric.impl.lookup.entity.EntityApiLookupImpl::checkSelfImplementingTypes);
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
    /** Negative skips the packet, zero continues vanilla, positive sends only the packet. */
    public static int clientAttack(Player player, Entity target) {
        if (LoaderView.upstream() || !((SessionEvent<?>)AttackEntityCallback.EVENT).subscribed()) return 0;
        var result = AttackEntityCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, target, null);
        if (result == InteractionResult.PASS) return 0;
        return result == InteractionResult.SUCCESS ? 1 : -1;
    }
    public boolean handles(Actions.Kind kind) {
        return switch (kind) {
            case LEFT_BLOCK -> ((SessionEvent<?>)AttackBlockCallback.EVENT).subscribed();
            case INTERACT_ENTITY -> ((SessionEvent<?>)UseEntityCallback.EVENT).subscribed();
            case ATTACK_ENTITY -> ((SessionEvent<?>)AttackEntityCallback.EVENT).subscribed();
            case RIGHT_BLOCK -> ((SessionEvent<?>)UseBlockCallback.EVENT).subscribed();
            case RIGHT_ITEM -> ((SessionEvent<?>)UseItemCallback.EVENT).subscribed();
            default -> false;
        };
    }
    public void accept(Actions.Action a) {
        if (a.cancelled) return;
        if (a.level.isClientSide() && a.kind!=Actions.Kind.INTERACT_ENTITY && a.kind!=Actions.Kind.LEFT_BLOCK)
            return;
        if (a.kind == Actions.Kind.ATTACK_ENTITY && !(a.player instanceof net.minecraft.server.level.ServerPlayer))
            return;
        var result = switch (a.kind) {
            case LEFT_BLOCK -> AttackBlockCallback.EVENT.invoker().interact(a.player, a.level, InteractionHand.MAIN_HAND, a.pos, a.face);
            case ATTACK_ENTITY -> AttackEntityCallback.EVENT.invoker().interact(a.player, a.level, InteractionHand.MAIN_HAND, a.target, null);
            case INTERACT_ENTITY -> UseEntityCallback.EVENT.invoker().interact(a.player, a.level, a.hand, a.target,
                a.location == null ? null : new net.minecraft.world.phys.EntityHitResult(a.target,a.target.position().add(a.location)));
            case RIGHT_BLOCK -> UseBlockCallback.EVENT.invoker().interact(a.player, a.level, a.hand, a.hit);
            case RIGHT_ITEM -> UseItemCallback.EVENT.invoker().interact(a.player, a.level, a.hand);
            default -> InteractionResult.PASS;
        };
        if (result != InteractionResult.PASS) {
            a.result = result;
            a.cancelled = true;
        }
    }
}
