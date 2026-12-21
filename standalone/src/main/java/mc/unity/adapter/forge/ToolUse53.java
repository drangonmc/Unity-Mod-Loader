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
    public static BlockState stripped(BlockState s){
        var rule=(net.neoforged.neoforge.registries.datamaps.builtin.Strippable)mc.unity.adapter.neoforge.DataMaps.holder(
            s.getBlock().builtInRegistryHolder(),net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps.STRIPPABLES);
        if(rule!=null)return rule.strippedBlock().withPropertiesOf(s);
        var block=(Block)((Tables)Items.IRON_AXE).unityToolTable().get(s.getBlock());return block==null?null:block.withPropertiesOf(s);}
    public static BlockState flatten(BlockState s){return (BlockState)((Tables)Items.IRON_SHOVEL).unityToolTable().get(s.getBlock());}
    public static BlockState state(BlockState s,UseOnContext ctx,ToolAction action,boolean simulate){
        var block=(IForgeBlock)s.getBlock();
        if (net.minecraftforge.event.level.BlockEvent.BlockToolModificationEvent.BUS.hasListeners()) {
            var result=ForgeEventFactory.onToolUse(s,ctx,action,simulate);
            if (result!=s) return result;
        }
        return block.getToolModifiedState(s,ctx,action,simulate);
    }
    public interface AxeQuery {
        Optional<BlockState> unityEvaluate(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.entity.player.Player player, BlockState state);
    }
    private static final ThreadLocal<UseOnContext> activeUse = new ThreadLocal<>();
    public static Optional<BlockState> evaluate(AxeItem axe, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.entity.player.Player player, BlockState state, UseOnContext context) {
        var previous=activeUse.get();activeUse.set(context);
        try { return ((AxeQuery)axe).unityEvaluate(level,pos,player,state); }
        finally { if (previous==null) activeUse.remove(); else activeUse.set(previous); }
    }
    public static Optional<BlockState> axe(BlockState s,ToolAction action){
        var ctx=activeUse.get();
        if (ctx!=null) return Optional.ofNullable(state(s,ctx,action,false));
        if (action==ToolActions.AXE_STRIP) return Optional.ofNullable(stripped(s));
        if (action==ToolActions.AXE_SCRAPE) return WeatheringCopper.getPrevious(s);
        return mc.unity.adapter.neoforge.DataMaps.unwax(s);
    }
    public static BlockState shovel(UseOnContext ctx){return state(ctx.getLevel().getBlockState(ctx.getClickedPos()),ctx,ToolActions.SHOVEL_FLATTEN,false);}
    public static Pair<Predicate<UseOnContext>,Consumer<UseOnContext>> hoe(UseOnContext ctx){
        var selected=state(ctx.getLevel().getBlockState(ctx.getClickedPos()),ctx,ToolActions.HOE_TILL,false);
        return selected==null?null:Pair.of(c->true,HoeItem.changeIntoState(selected));
    }
    public static boolean allowTrample(net.minecraft.world.entity.Entity entity,BlockState state,net.minecraft.world.level.Level world,net.minecraft.core.BlockPos pos,double distance){
        return !(world instanceof net.minecraft.server.level.ServerLevel server) ||
            mc.unity.adapter.common.WorldEvents.trample(entity,server,pos,state,distance,
                ForgeEventFactory.fireFarmlandTrampleEvent(server,pos,state,distance,entity));
    }

    private ToolUse53(){}
}
