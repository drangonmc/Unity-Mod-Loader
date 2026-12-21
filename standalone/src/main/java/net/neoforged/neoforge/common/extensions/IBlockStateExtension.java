package net.neoforged.neoforge.common.extensions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;

/** Player-sensitive pick-block query used by HUDs and item picking. */
public interface IBlockStateExtension extends mc.unity.core.Extensions.StateBehavior {
    default ItemStack getCloneItemStack(BlockPos pos,LevelReader world,boolean includeData,Player player){
        var state=(BlockState)(Object)this;
        return ((IBlockExtension)state.getBlock()).getCloneItemStack(world,pos,state,includeData,player);
    }
}
