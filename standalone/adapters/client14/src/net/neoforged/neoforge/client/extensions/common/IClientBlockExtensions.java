package net.neoforged.neoforge.client.extensions.common;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import it.unimi.dsi.fastutil.ints.IntList;
public interface IClientBlockExtensions {
    IClientBlockExtensions DEFAULT=new IClientBlockExtensions(){};
    static IClientBlockExtensions of(BlockState state){return RegisterClientExtensionsEvent.of(state.getBlock());}
    default void collectDynamicTintValues(BlockState state,BlockAndTintGetter world,BlockPos pos,IntList out){}
}
