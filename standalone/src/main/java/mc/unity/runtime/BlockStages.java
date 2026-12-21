package mc.unity.runtime;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class BlockStages {
    private BlockStages() {}

    public static boolean physics(LevelAccessor access, BlockPos pos, BlockPos source) {
        if (!(access instanceof ServerLevel world) || !world.getServer().isSameThread()) return true;
        var host = ServerHooks.pluginHost();
        return host == null || host.blockPhysics(world,pos,world.getBlockState(pos),source);
    }

    public static BlockState change(LevelAccessor access, BlockPos pos, BlockState next, boolean grow) {
        if (!(access instanceof ServerLevel world) || !world.getServer().isSameThread()) return next;
        var host = ServerHooks.pluginHost();
        if (host == null) return next;
        var stable = pos.immutable();
        var old = world.getBlockState(stable);
        if (old == next) return next;
        BlockState changed = host.blockStage(world,stable,next,grow);
        return world.getBlockState(stable) == old ? changed : null;
    }

    static final ThreadLocal<Entity> portalActor = new ThreadLocal<>();
    private record Write(BlockPos pos, BlockState state, int flags) {}

    /** One vanilla portal operation owns one local batch. Cancellation precedes every write and drop. */
    public static final class Portal {
        private final ServerLevel world;
        private final String reason;
        private final Entity actor;
        private final LinkedHashMap<BlockPos,BlockState> original = new LinkedHashMap<>();
        private final LinkedHashMap<BlockPos,BlockState> proposed = new LinkedHashMap<>();
        private final List<Write> writes = new ArrayList<>();
        private final Set<BlockPos> destroy = new HashSet<>();
        private Portal(ServerLevel world,String reason) {
            this.world = world;
            this.reason = reason;
            this.actor = portalActor.get();
        }
        private void include(BlockPos pos, BlockState state) {
            var key = pos.immutable();
            original.computeIfAbsent(key,world::getBlockState);
            proposed.put(key,state);
        }
        private void add(BlockPos pos,BlockState state,int flags) {
            include(pos,state);
            writes.add(new Write(pos.immutable(),state,flags));
        }
        private boolean commit() {
            if (writes.isEmpty()) return true;
            var host = ServerHooks.pluginHost();
            if (host != null && !host.createPortalBlocks(world,proposed,actor,reason)) return false;
            for (var entry : original.entrySet())
                if (world.getBlockState(entry.getKey()) != entry.getValue()) return false;
            var remaining = new HashMap<BlockPos,Integer>();
            for (var write : writes) remaining.merge(write.pos,1,Integer::sum);
            for (var write : writes) {
                boolean last = remaining.merge(write.pos,-1,Integer::sum) == 0;
                var state = last ? proposed.get(write.pos) : write.state;
                if (destroy.remove(write.pos)) world.destroyBlock(write.pos,true,null);
                world.setBlock(write.pos,state,write.flags);
            }
            return true;
        }
    }

    public static Portal begin(LevelAccessor access,String reason) {
        if (!(access instanceof ServerLevel world) || !world.getServer().isSameThread()) return null;
        var host = ServerHooks.pluginHost();
        return host == null || !host.watchesPortals() ? null : new Portal(world,reason);
    }
    public static boolean place(LevelAccessor level,BlockPos pos,BlockState state,int flags,Portal batch) {
        if (batch == null) return level.setBlock(pos,state,flags);
        batch.add(pos,state,flags);
        return true;
    }
    public static boolean placeUpdated(ServerLevel level,BlockPos pos,BlockState state,Portal batch) {
        if (batch == null) return level.setBlockAndUpdate(pos,state);
        return place(level,pos,state,Block.UPDATE_ALL,batch);
    }
    public static boolean remove(ServerLevelAccessor level,BlockPos pos,boolean drops,Entity entity,Portal batch) {
        if (batch == null) return level.destroyBlock(pos,drops,entity);
        if (drops) batch.destroy.add(pos.immutable());
        return true;
    }
    public static Optional<?> finishPair(Optional<?> result,Portal batch) {
        return batch == null || result.isEmpty() || batch.commit() ? result : Optional.empty();
    }
    public static void finishEnd(Portal batch) {
        if (batch != null) batch.commit();
    }
    public static boolean fire(Iterable<BlockPos> positions,LevelAccessor access,BlockState state) {
        var batch=begin(access,"FIRE");
        if (batch == null) return false;
        var axis=state.getValue(BlockStateProperties.HORIZONTAL_AXIS);
        for(var pos:positions) {
            batch.add(pos,state,Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            for(var face:Direction.values()){
                if (face.getAxis()!=axis && face.getAxis()!=Direction.Axis.Y) continue;
                var frame=pos.relative(face);
                var border=access.getBlockState(frame);
                if (border.is(Blocks.OBSIDIAN)) batch.include(frame,border);
            }
        }
        batch.commit();
        return true;
    }
}
