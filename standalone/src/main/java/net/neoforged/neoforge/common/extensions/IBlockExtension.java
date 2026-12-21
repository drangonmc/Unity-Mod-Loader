/* Portions copyright NeoForged and contributors. SPDX-License-Identifier: LGPL-2.1-only */
package net.neoforged.neoforge.common.extensions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.neoforged.neoforge.common.util.BlockRelocability;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
public interface IBlockExtension extends mc.unity.adapter.common.Mining.MiningBlock {
    default float getEnchantPowerBonus(BlockState state, BlockGetter level, BlockPos pos) {
        return state.is(BlockTags.ENCHANTMENT_POWER_PROVIDER) ? 1 : 0;
    }

    default boolean ignitedByLava(BlockState state,BlockGetter level,net.minecraft.core.BlockPos pos,net.minecraft.core.Direction face){return state.ignitedByLava();}
    default boolean hasDynamicLightEmission(net.minecraft.world.level.block.state.BlockState state){return false;}

    default net.minecraft.world.level.block.state.BlockState getAppearance(net.minecraft.world.level.block.state.BlockState state,net.minecraft.world.level.BlockAndLightGetter level,net.minecraft.core.BlockPos pos,net.minecraft.core.Direction side,net.minecraft.world.level.block.state.BlockState queryState,net.minecraft.core.BlockPos queryPos) { return state; }

    default int getExpDrop(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.LevelAccessor level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.entity.BlockEntity blockEntity, net.minecraft.world.entity.Entity breaker, net.minecraft.world.item.ItemStack tool) { return 0; }

    default boolean onDestroyedByPlayer(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level,
            net.minecraft.core.BlockPos pos, net.minecraft.world.entity.player.Player player, net.minecraft.world.item.ItemStack tool,
            boolean willHarvest, net.minecraft.world.level.material.FluidState fluid) {
        return level.isClientSide() ? level.setBlock(pos,fluid.createLegacyBlock(),11) : level.removeBlock(pos,false);
    }
    default net.minecraft.world.item.ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader world,net.minecraft.core.BlockPos pos,
        net.minecraft.world.level.block.state.BlockState state,boolean includeData,net.minecraft.world.entity.player.Player player){
        return state.getCloneItemStack(world,pos,includeData);
    }

    default BlockRelocability getRelocability(LevelReader level, BlockPos pos, BlockState state) {
        return state.is(net.neoforged.neoforge.common.Tags.Blocks.RELOCATION_NOT_SUPPORTED)
            ? BlockRelocability.No.INSTANCE : BlockRelocability.Yes.INSTANCE;
    }
}
