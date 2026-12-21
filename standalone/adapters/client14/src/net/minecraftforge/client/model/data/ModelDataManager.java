/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.minecraftforge.client.model.data;

import com.google.common.base.Preconditions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;




import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A manager for the lifecycle of all the {@link ModelData} instances in a {@link Level}.
 * <p>
 * Users should not be instantiating or using this themselves unless they know what they're doing.
 */


public class ModelDataManager {
    public interface DataSource {ModelData getModelData();}
    public interface World {ModelDataManager getModelDataManager();}

    private final Level level;
    private final Map<ChunkPos, Set<BlockPos>> needModelDataRefresh = new ConcurrentHashMap<>();
    private final Map<ChunkPos, Map<BlockPos, ModelData>> modelDataCache = new ConcurrentHashMap<>();

    public ModelDataManager(Level level) {
        this.level = level;
    }

    public void requestRefresh(BlockEntity blockEntity) {
        Preconditions.checkNotNull(blockEntity, "Block entity must not be null");
        var pos=blockEntity.getBlockPos().immutable();
        needModelDataRefresh.compute(ChunkPos.containing(pos),(key,positions)->{
            if(positions==null)positions=new HashSet<>();
            positions.add(pos);return positions;
        });
    }

    private void refreshAt(ChunkPos chunk) {
        Set<BlockPos> needUpdate = needModelDataRefresh.remove(chunk);

        if (needUpdate != null) {
            Map<BlockPos, ModelData> data = modelDataCache.computeIfAbsent(chunk, _ -> new ConcurrentHashMap<>());
            for (BlockPos pos : needUpdate) {
                BlockEntity toUpdate = level.getBlockEntity(pos);
                if (toUpdate != null && !toUpdate.isRemoved())
                    data.put(pos, ((DataSource)toUpdate).getModelData());
                else
                    data.remove(pos);
            }
        }
    }

    public  ModelData getAt(BlockPos pos) {
        return getAt(ChunkPos.containing(pos)).get(pos);
    }

    public ModelData getAtOrEmpty(double x, double y, double z) {
        var ret = getAt(BlockPos.containing(x, y, z));
        return ret == null ? ModelData.EMPTY : ret;
    }

    public ModelData getAtOrEmpty(BlockPos pos) {
        var ret = getAt(pos);
        return ret == null ? ModelData.EMPTY : ret;
    }

    public Map<BlockPos, ModelData> getAt(SectionPos pos) {
        return getAt(pos.chunk());
    }

    public Map<BlockPos, ModelData> getAt(ChunkPos pos) {
        Preconditions.checkArgument(level.isClientSide(), "Cannot request model data for server level");
        refreshAt(pos);
        return modelDataCache.getOrDefault(pos, Collections.emptyMap());
    }

    public void unload(ChunkPos chunk){needModelDataRefresh.remove(chunk);modelDataCache.remove(chunk);}
    public static void refresh(BlockEntity be){
        if(be.getLevel() instanceof World w && w.getModelDataManager()!=null)w.getModelDataManager().requestRefresh(be);
    }
}
