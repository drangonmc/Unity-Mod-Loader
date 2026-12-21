/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.minecraftforge.fluids.capability.wrappers;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.templates.VoidFluidHandler;

/**
 * Wrapper around any block, only accounts for fluid placement, otherwise the block acts a void.
 * If the block in question inherits from the Forge implementations,
 * consider using {@link FluidBlockWrapper}.
 */
public class BlockWrapper extends VoidFluidHandler {
    protected final BlockState state;
    protected final Level world;
    protected final BlockPos blockPos;

    public BlockWrapper(BlockState state, Level world, BlockPos blockPos) {
        this.state = state;
        this.world = world;
        this.blockPos = blockPos;
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        // NOTE: "Filling" means placement in this context!
        if (resource.getAmount() < FluidType.BUCKET_VOLUME || !world.isInWorldBounds(blockPos) || !world.isLoaded(blockPos) || world.getBlockState(blockPos)==state)
            return 0;

        if (action.execute()) {
            FluidUtil.destroyBlockOnFluidPlacement(world, blockPos);
            if (!world.setBlock(blockPos, state, Block.UPDATE_ALL_IMMEDIATE)) return 0;
        }

        return FluidType.BUCKET_VOLUME;
    }

    public static class LiquidContainerBlockWrapper extends VoidFluidHandler {
        protected final LiquidBlockContainer liquidContainer;
        protected final Level world;
        protected final BlockPos blockPos;

        private final net.minecraft.world.entity.player.Player player;

        public LiquidContainerBlockWrapper(LiquidBlockContainer liquidContainer, Level world, BlockPos blockPos) {
            this(liquidContainer, world, blockPos, null);
        }
        public LiquidContainerBlockWrapper(LiquidBlockContainer liquidContainer, Level world, BlockPos blockPos,
                                           net.minecraft.world.entity.player.Player player) {
            this.player = player;
            this.liquidContainer = liquidContainer;
            this.world = world;
            this.blockPos = blockPos;
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            // NOTE: "Filling" means placement in this context!
            if (resource.getAmount() >= FluidType.BUCKET_VOLUME && world.isInWorldBounds(blockPos) && world.isLoaded(blockPos)) {
                BlockState state = world.getBlockState(blockPos);
                if (state.getBlock()==liquidContainer && liquidContainer.canPlaceLiquid(player, world, blockPos, state, resource.getFluid())) {
                    if (action.execute() && !liquidContainer.placeLiquid(world, blockPos, state,
                            FluidType.resolve(resource.getFluid()).getStateForPlacement(world, blockPos, resource))) return 0;
                    return FluidType.BUCKET_VOLUME;
                }
            }
            return 0;
        }
    }
}
