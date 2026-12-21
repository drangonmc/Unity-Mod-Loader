/* Copyright (c) Forge Development LLC and contributors. SPDX-License-Identifier: LGPL-2.1-only */
package net.minecraftforge.common.extensions;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelReader;
import java.util.Optional;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraftforge.common.*;
public interface IForgeBlock extends mc.unity.adapter.common.Mining.MiningBlock {
    default float getEnchantPowerBonus(BlockState state, LevelReader level, BlockPos pos) {
        return state.is(BlockTags.ENCHANTMENT_POWER_PROVIDER) ? 1: 0;
    }

    default net.minecraft.world.level.block.state.BlockState getAppearance(net.minecraft.world.level.block.state.BlockState state,net.minecraft.client.renderer.block.BlockAndTintGetter level,net.minecraft.core.BlockPos pos,net.minecraft.core.Direction side,net.minecraft.world.level.block.state.BlockState queryState,net.minecraft.core.BlockPos queryPos) { return state; }

    default boolean onDestroyedByPlayer(BlockState state,net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, net.minecraft.world.entity.player.Player player, boolean harvest, net.minecraft.world.level.material.FluidState fluid) {
        ((Block)this).playerWillDestroy(level,pos,state,player);
        return level.setBlock(pos,fluid.createLegacyBlock(),level.isClientSide()?11:3);
    }

    default int getExpDrop(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.LevelReader level, net.minecraft.util.RandomSource random, net.minecraft.core.BlockPos pos, int fortune, int silk) { return 0; }

    default BlockState getToolModifiedState(BlockState state, UseOnContext context, ToolAction toolAction, boolean simulate) {
        ItemStack itemStack = context.getItemInHand();
        if (!mc.unity.adapter.forge.ToolUse53.allowed(itemStack,toolAction))
            return null;

        if (ToolActions.AXE_STRIP == toolAction) {
            return mc.unity.adapter.forge.ToolUse53.stripped(state);
        } else if (ToolActions.AXE_SCRAPE == toolAction) {
            return WeatheringCopper.getPrevious(state).orElse(null);
        } else if (ToolActions.AXE_WAX_OFF == toolAction) {
            return Optional.ofNullable(HoneycombItem.WAX_OFF_BY_BLOCK.get().get(state.getBlock())).map(block -> block.withPropertiesOf(state)).orElse(null);
        } else if (ToolActions.SHOVEL_FLATTEN == toolAction) {
            return mc.unity.adapter.forge.ToolUse53.flatten(state);
        } else if (ToolActions.HOE_TILL == toolAction) {
            // Logic copied from HoeItem#TILLABLES; needs to be kept in sync during updating
            Block block = state.getBlock();
            if (block == Blocks.ROOTED_DIRT) {
                if (!simulate && !context.getLevel().isClientSide()) {
                    Block.popResourceFromFace(context.getLevel(),context.getClickedPos(),context.getClickedFace(),new ItemStack(Items.HANGING_ROOTS));
                }
                return Blocks.DIRT.defaultBlockState();
            } else if ((block == Blocks.GRASS_BLOCK || block == Blocks.DIRT_PATH || block == Blocks.DIRT || block == Blocks.COARSE_DIRT) &&
                    HoeItem.onlyIfAirAbove(context)) {
                return block == Blocks.COARSE_DIRT ? Blocks.DIRT.defaultBlockState() : Blocks.FARMLAND.defaultBlockState();
            }
        }

        return null;
    }
}
