/*
 * Copyright (c) 2016, 2017, 2018, 2019 FabricMC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

// Adapted by Unity for scoped lookup registries and shared block capability invalidation.
package net.fabricmc.fabric.impl.lookup.block;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import mc.unity.adapter.neoforge.CapabilityChanges;
import net.neoforged.neoforge.capabilities.ICapabilityInvalidationListener;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiCache;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiLookup;

public final class BlockApiCacheImpl<A, C> implements BlockApiCache<A, C>, ICapabilityInvalidationListener {
    private final BlockApiLookupImpl<A, C> lookup;
    private final ServerLevel level;
    private final BlockPos pos;
    /**
     * We always cache the block entity, even if it's null. We rely on BE load and unload events to invalidate the cache when necessary.
     * blockEntityCacheValid maintains whether the cache is valid or not.
     */
    private boolean blockEntityCacheValid = false;
    private BlockEntity cachedBlockEntity = null;
    /**
     * We also cache the BlockApiProvider at the target position. We check if the block state has changed to invalidate the cache.
     * lastState maintains for which block state the cachedProvider is valid.
     */
    private BlockState lastState = null;
    private BlockApiLookup.BlockApiProvider<A, C> cachedProvider = null;

    public BlockApiCacheImpl(BlockApiLookupImpl<A, C> lookup, ServerLevel level, BlockPos pos) {
        this.lookup = lookup;
        this.level = level;
        this.pos = pos.immutable();
        CapabilityChanges.listen(level, this.pos, this);
    }

    public void invalidate() {
        blockEntityCacheValid = false;
        cachedBlockEntity = null;
        lastState = null;
        cachedProvider = null;
    }

    @Nullable
    @Override
    public A find(@Nullable BlockState state, C context) {
        LevelChunk chunk = loadedChunk();
        if (chunk == null) return null;
        refresh(chunk);

        // Get block state
        if (state == null) {
            if (cachedBlockEntity != null) {
                state = cachedBlockEntity.getBlockState();
            } else {
                state = chunk.getBlockState(pos);
            }
        }

        // Get provider
        if (lastState != state) {
            cachedProvider = lookup.getProvider(state.getBlock());
            lastState = state;
        }

        // Query the provider
        A instance = null;

        if (cachedProvider != null) {
            instance = cachedProvider.find(level, pos, state, cachedBlockEntity, context);
        }

        if (instance != null) {
            return instance;
        }

        // Query the fallback providers
        for (BlockApiLookup.BlockApiProvider<A, C> fallbackProvider : lookup.getFallbackProviders()) {
            instance = fallbackProvider.find(level, pos, state, cachedBlockEntity, context);

            if (instance != null) {
                return instance;
            }
        }

        return null;
    }

    @Override
    @Nullable
    public BlockEntity getBlockEntity() {
        var chunk = loadedChunk();
        if (chunk == null) return null;
        refresh(chunk);
        return cachedBlockEntity;
    }

    @Nullable
    private LevelChunk loadedChunk() {
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) invalidate();
        return chunk;
    }

    private void refresh(LevelChunk chunk) {
        if (!blockEntityCacheValid || cachedBlockEntity != null && cachedBlockEntity.isRemoved()) {
            cachedBlockEntity = chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.IMMEDIATE);
            blockEntityCacheValid = true;
        }
    }

    @Override
    public BlockApiLookupImpl<A, C> getLookup() {
        return lookup;
    }

    @Override
    public ServerLevel getLevel() {
        return level;
    }

    @Override
    public BlockPos getPos() {
        return pos;
    }

    @Override
    public boolean onInvalidate() {
        invalidate();
        return true;
    }
}
