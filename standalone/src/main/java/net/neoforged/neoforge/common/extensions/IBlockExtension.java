package net.neoforged.neoforge.common.extensions;
public interface IBlockExtension extends mc.unity.core.Extensions.BlockBehavior {
    default net.minecraft.world.item.ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader world,net.minecraft.core.BlockPos pos,
        net.minecraft.world.level.block.state.BlockState state,boolean includeData,net.minecraft.world.entity.player.Player player){
        return state.getCloneItemStack(world,pos,includeData);
    }
}
