package mc.unity.adapter.common;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Fabric wraps the vanilla pick invocation while NeoForge wraps its player-aware overload.
 * Propagate the player-aware result through the vanilla call without cloning block data twice.
 */
public final class PickedStack {
    private record Pick(BlockState state,LevelReader level,BlockPos pos,boolean data,ItemStack result,Pick parent){}
    private static final ThreadLocal<Pick> ACTIVE=new ThreadLocal<>();
    public static void enter(ItemStack result,BlockState state,LevelReader level,BlockPos pos,boolean data){
        ACTIVE.set(new Pick(state,level,pos,data,java.util.Objects.requireNonNull(result),ACTIVE.get()));
    }
    public static ItemStack current(Object state,LevelReader level,BlockPos pos,boolean data){
        var pick=ACTIVE.get();
        if(pick==null){ACTIVE.remove();return null;}
        return pick.state==state && pick.level==level && pick.pos.equals(pos) && pick.data==data?pick.result:null;
    }
    public static void exit(){
        var entry=ACTIVE.get();
        if(entry==null || entry.parent==null)ACTIVE.remove();else ACTIVE.set(entry.parent);
    }
    private PickedStack(){}
}
