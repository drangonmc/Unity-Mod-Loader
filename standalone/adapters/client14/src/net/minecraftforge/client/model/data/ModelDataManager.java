/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.minecraftforge.client.model.data;

import com.google.common.base.Preconditions;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Unity adaptation: the client thread publishes immutable model data to meshing workers. */
public class ModelDataManager {
    public interface DataSource {ModelData getModelData();}
    public interface NeoSource {net.neoforged.neoforge.model.data.ModelData getModelData();}
    public interface World {ModelDataManager getModelDataManager();}

    private record Snapshot(ModelData forge, net.neoforged.neoforge.model.data.ModelData neo) {}
    private final Level level;
    private final Map<ChunkPos, Map<BlockPos, Snapshot>> snapshots = new ConcurrentHashMap<>();

    public ModelDataManager(Level level) { this.level = level; }

    private static ModelDataManager manager(Object view) {
        return view instanceof World world ? world.getModelDataManager() : null;
    }

    public static void refresh(BlockEntity entity) {
        var manager = manager(entity.getLevel());
        if (manager != null) manager.requestRefresh(entity);
    }

    public static void changed(LevelChunk chunk, BlockPos pos) {
        var manager = manager(chunk.getLevel());
        if (manager != null) manager.schedule(pos.immutable(), chunk, false);
    }

    public static void seed(LevelChunk chunk) {
        var manager = manager(chunk.getLevel());
        if (manager == null) return;
        var client = Minecraft.getInstance();
        if (!client.isSameThread()) {
            client.execute(() -> seed(chunk));
            return;
        }
        if (manager.loaded(chunk.getPos()) != chunk) return;
        var data = new ConcurrentHashMap<BlockPos, Snapshot>();
        for (var entity : java.util.List.copyOf(chunk.getBlockEntities().values())) {
            if (!entity.isRemoved()) data.put(entity.getBlockPos().immutable(), capture(entity));
        }
        manager.snapshots.put(chunk.getPos(), data);
    }

    private LevelChunk loaded(ChunkPos pos) {
        if (!(level instanceof ClientLevel local)) return null;
        return local.getChunkSource().getChunk(pos.x(), pos.z(), ChunkStatus.FULL, false);
    }

    public void requestRefresh(BlockEntity entity) {
        Preconditions.checkNotNull(entity, "Block entity must not be null");
        schedule(entity.getBlockPos().immutable(), null, true);
    }

    private static Snapshot capture(BlockEntity entity) {
        return new Snapshot(((DataSource)entity).getModelData(), ((NeoSource)entity).getModelData());
    }

    private void schedule(BlockPos pos, LevelChunk expected, boolean redraw) {
        var client = Minecraft.getInstance();
        if (!client.isSameThread()) {
            client.execute(() -> schedule(pos, expected, redraw));
            return;
        }
        var key = ChunkPos.containing(pos);
        var chunk = loaded(key);
        if (chunk == null || expected != null && chunk != expected) return;
        var entity = chunk.getBlockEntities().get(pos);
        if (entity == null || entity.isRemoved()) {
            var old = snapshots.get(key);
            if (old != null) old.remove(pos);
        } else {
            var value = capture(entity);
            snapshots.computeIfAbsent(key, ignored -> new ConcurrentHashMap<>()).put(pos, value);
            if (redraw) mc.unity.client.StorageClient.redraw(entity);
        }
    }

    private Snapshot snapshot(BlockPos pos) {
        var chunk = snapshots.get(ChunkPos.containing(pos));
        return chunk == null ? null : chunk.get(pos);
    }

    public ModelData getAt(BlockPos pos) {
        var value = snapshot(pos);
        return value == null ? null : value.forge();
    }

    public ModelData getAtOrEmpty(double x, double y, double z) {
        return getAtOrEmpty(BlockPos.containing(x, y, z));
    }

    public ModelData getAtOrEmpty(BlockPos pos) {
        var ret = getAt(pos);
        return ret == null ? ModelData.EMPTY : ret;
    }

    public static net.neoforged.neoforge.model.data.ModelData neoData(BlockAndTintGetter view, BlockPos pos) {
        var manager = manager(view);
        var value = manager == null ? null : manager.snapshot(pos);
        return value == null ? net.neoforged.neoforge.model.data.ModelData.EMPTY : value.neo();
    }

    public Map<BlockPos, ModelData> getAt(SectionPos pos) { return getAt(pos.chunk()); }

    public Map<BlockPos, ModelData> getAt(ChunkPos pos) {
        Preconditions.checkArgument(level.isClientSide(), "Cannot request model data for server level");
        var chunk = snapshots.get(pos);
        if (chunk == null) return Map.of();
        var result = new java.util.HashMap<BlockPos, ModelData>();
        chunk.forEach((key,value) -> result.put(key, value.forge()));
        return Map.copyOf(result);
    }

    public void unload(ChunkPos chunk) { snapshots.remove(chunk); }
}
