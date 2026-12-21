package mc.unity.plugins;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import mc.unity.api.PluginHost;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.world.PortalCreateEvent;

interface BukkitBlockStages extends PluginHost {
    private Host stageHost() { return (Host)this; }

    @Override
    default boolean blockPhysics(ServerLevel world, BlockPos at, BlockState state, BlockPos source) {
        var host = stageHost();
        if (host.views == null || BlockPhysicsEvent.getHandlerList().getRegisteredListeners().length == 0) return true;
        var affected = host.views.blocks.block(world,at.immutable());
        var origin = source == null ? affected : host.views.blocks.block(world,source.immutable());
        var event = new BlockPhysicsEvent(affected,BlockViews.data(state),origin);
        host.fire(event);
        return !event.isCancelled();
    }

    @Override
    default BlockState blockStage(ServerLevel world, BlockPos pos, BlockState state, boolean grow) {
        var host = stageHost();
        var handlers = grow ? BlockGrowEvent.getHandlerList() : BlockFormEvent.getHandlerList();
        if (host.views == null || handlers.getRegisteredListeners().length == 0) return state;
        var next = new AtomicReference<>(state);
        var block = host.views.blocks.block(world,pos);
        var snapshot = host.views.blocks.snapshot(world,pos,next);
        BlockGrowEvent event = grow ? new BlockGrowEvent(block,snapshot) : new BlockFormEvent(block,snapshot);
        host.fire(event);
        return event.isCancelled() ? null : next.get();
    }

    @Override
    default boolean watchesPortals() {
        return stageHost().views != null && PortalCreateEvent.getHandlerList().getRegisteredListeners().length > 0;
    }

    @Override
    default boolean createPortalBlocks(ServerLevel world, Map<BlockPos,BlockState> states, Entity actor, String reason) {
        var host = stageHost();
        var edits = new LinkedHashMap<BlockPos,AtomicReference<BlockState>>();
        var list = new ArrayList<org.bukkit.block.BlockState>();
        states.forEach((pos, state) -> {
            var value = new AtomicReference<>(state);
            edits.put(pos,value);
            list.add(host.views.blocks.snapshot(world,pos,value));
        });
        var event = new PortalCreateEvent(list, host.views.world(world),
            actor == null ? null : host.views.entity(actor), PortalCreateEvent.CreateReason.valueOf(reason));
        host.fire(event);
        if (event.isCancelled()) return false;
        edits.forEach((pos,value) -> states.put(pos,value.get()));
        return true;
    }
}
