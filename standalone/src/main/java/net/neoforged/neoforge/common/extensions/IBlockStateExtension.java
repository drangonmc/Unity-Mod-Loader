/* Portions copyright NeoForged and contributors. SPDX-License-Identifier: LGPL-2.1-only */
package net.neoforged.neoforge.common.extensions;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.common.util.BlockRelocability;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;

/** Player-sensitive pick-block query used by HUDs and item picking. */
public interface IBlockStateExtension extends mc.unity.adapter.common.Mining.MiningState {
    default boolean ignitedByLava(net.minecraft.world.level.BlockGetter level,BlockPos pos,net.minecraft.core.Direction face){
        var state=(BlockState)(Object)this;return ((IBlockExtension)state.getBlock()).ignitedByLava(state,level,pos,face);
    }
    default boolean hasDynamicLightEmission(){var state=(BlockState)(Object)this;return ((IBlockExtension)state.getBlock()).hasDynamicLightEmission(state);}

    default net.minecraft.world.level.block.state.BlockState getAppearance(net.minecraft.world.level.BlockAndLightGetter level,net.minecraft.core.BlockPos pos,net.minecraft.core.Direction side,net.minecraft.world.level.block.state.BlockState queryState,net.minecraft.core.BlockPos queryPos) {
        var state=(net.minecraft.world.level.block.state.BlockState)(Object)this;
        return ((IBlockExtension)state.getBlock()).getAppearance(state,level,pos,side,queryState,queryPos);
    }

    default int getExpDrop(net.minecraft.world.level.LevelAccessor level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.entity.BlockEntity blockEntity, net.minecraft.world.entity.Entity breaker, net.minecraft.world.item.ItemStack tool) {
        var state=(net.minecraft.world.level.block.state.BlockState)(Object)this;
        return ((IBlockExtension)state.getBlock()).getExpDrop(state,level,pos,blockEntity,breaker,tool);
    }

    default boolean onDestroyedByPlayer(net.minecraft.world.level.Level level, BlockPos pos, Player player, ItemStack tool,
            boolean willHarvest, net.minecraft.world.level.material.FluidState fluid) {
        var state=(BlockState)(Object)this;
        return ((IBlockExtension)state.getBlock()).onDestroyedByPlayer(state,level,pos,player,tool,willHarvest,fluid);
    }
    default ItemStack getCloneItemStack(BlockPos pos,LevelReader world,boolean includeData,Player player){
        var state=(BlockState)(Object)this;
        return ((IBlockExtension)state.getBlock()).getCloneItemStack(world,pos,state,includeData,player);
    }

    default BlockRelocability getRelocability(LevelReader level, BlockPos pos) {
        var state = (BlockState)(Object)this;
        return ((IBlockExtension)state.getBlock()).getRelocability(level, pos, state);
    }
}
