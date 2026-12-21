/* Portions copyright Forge Development LLC and NeoForged contributors. SPDX-License-Identifier: LGPL-2.1-only */
package net.minecraftforge.common.extensions;
public interface IForgeBlockState extends mc.unity.adapter.common.Mining.MiningState {
    default net.minecraft.world.level.block.state.BlockState getAppearance(net.minecraft.client.renderer.block.BlockAndTintGetter level,net.minecraft.core.BlockPos pos,net.minecraft.core.Direction side,net.minecraft.world.level.block.state.BlockState queryState,net.minecraft.core.BlockPos queryPos) {
        var state=(net.minecraft.world.level.block.state.BlockState)(Object)this;
        return ((IForgeBlock)state.getBlock()).getAppearance(state,level,pos,side,queryState,queryPos);
    }

    default boolean onDestroyedByPlayer(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, net.minecraft.world.entity.player.Player player, boolean harvest, net.minecraft.world.level.material.FluidState fluid) {
        var state=(net.minecraft.world.level.block.state.BlockState)(Object)this;
        return ((IForgeBlock)state.getBlock()).onDestroyedByPlayer(state,level,pos,player,harvest,fluid);
    }

    default int getExpDrop(net.minecraft.world.level.LevelReader level, net.minecraft.util.RandomSource random, net.minecraft.core.BlockPos pos, int fortune, int silk) {
        var state=(net.minecraft.world.level.block.state.BlockState)(Object)this;
        return ((IForgeBlock)state.getBlock()).getExpDrop(state,level,random,pos,fortune,silk);
    }
}
