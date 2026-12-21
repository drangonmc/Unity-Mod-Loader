package mc.unity.adapter.forge;
import com.mojang.datafixers.util.Pair;
import java.util.*;
import java.util.function.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.*;
import net.minecraftforge.common.extensions.IForgeBlock;
import net.minecraftforge.event.ForgeEventFactory;
public final class ToolUse53 {
    public interface Stack {boolean canPerformAction(ToolAction action);}
    public interface Tables {Map<?,?> unityToolTable();}
    public static boolean allowed(ItemStack stack,ToolAction action){return ((Stack)(Object)stack).canPerformAction(action);}
    public static BlockState stripped(BlockState s){var block=(Block)((Tables)Items.IRON_AXE).unityToolTable().get(s.getBlock());return block==null?null:block.defaultBlockState().setValue(RotatedPillarBlock.AXIS,s.getValue(RotatedPillarBlock.AXIS));}
    public static BlockState flatten(BlockState s){return (BlockState)((Tables)Items.IRON_SHOVEL).unityToolTable().get(s.getBlock());}
    public static BlockState state(BlockState s,UseOnContext ctx,ToolAction action,boolean simulate){
        var modified=ForgeEventFactory.onToolUse(s,ctx,action,simulate);
        return modified!=s?modified:((IForgeBlock)s.getBlock()).getToolModifiedState(s,ctx,action,simulate);
    }
    public static Optional<BlockState> axe(BlockState s,UseOnContext ctx,ToolAction action){return Optional.ofNullable(state(s,ctx,action,false));}
    public static BlockState shovel(UseOnContext ctx){return state(ctx.getLevel().getBlockState(ctx.getClickedPos()),ctx,ToolActions.SHOVEL_FLATTEN,false);}
    public static Pair<Predicate<UseOnContext>,Consumer<UseOnContext>> hoe(UseOnContext ctx){
        var selected=state(ctx.getLevel().getBlockState(ctx.getClickedPos()),ctx,ToolActions.HOE_TILL,false);
        return selected==null?null:Pair.of(c->true,HoeItem.changeIntoState(selected));
    }
    public static boolean allowTrample(net.minecraft.world.entity.Entity entity,BlockState state,net.minecraft.world.level.Level world,net.minecraft.core.BlockPos pos,double distance){
        return !(world instanceof net.minecraft.server.level.ServerLevel server) || !ForgeEventFactory.fireFarmlandTrampleEvent(server,pos,state,distance,entity);
    }
    public static boolean supportsEnchantment(ItemStack stack,net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment){
        return stack.is(Items.ENCHANTED_BOOK)||enchantment.value().isSupportedItem(stack);
    }
    private ToolUse53(){}
}
