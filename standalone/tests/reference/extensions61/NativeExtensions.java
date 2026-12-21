package qa.target54;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

public final class NativeExtensions {
    static boolean dropping,armed;
    static Player user;
    static int ended,damageCallbacks;
    static LivingEntity lastWearer;
    static final Set<BlockPos> notices=new HashSet<>();
    static final class SignalBlock extends Block {
        SignalBlock(BlockBehaviour.Properties props){super(props);}
        public boolean isStickyBlock(BlockState state){return true;}
        public boolean canStickTo(BlockState state,BlockState neighbor){return neighbor.is(Blocks.STONE);}
        public void onNeighborChange(BlockState state,LevelReader world,BlockPos pos,BlockPos source){
            if(armed)notices.add(pos.immutable());
        }
        public boolean getWeakChanges(BlockState state,LevelReader world,BlockPos pos){return true;}
    }
    static void verify(ServerPlayer player){
        var world=player.level();var item=BuiltInRegistries.ITEM.getValue(CommonChecks.ID);
        var stack=new ItemStack(item);var original=player.getMainHandItem();user=player;
        try{
            player.setItemInHand(InteractionHand.MAIN_HAND,stack);
            dropping=false;player.drop(false);
            if(player.getMainHandItem()!=stack || stack.getCount()!=1)throw new AssertionError("vetoed selected drop");
            player.startUsingItem(InteractionHand.MAIN_HAND);player.stopUsingItem();player.stopUsingItem();
            if(ended!=1)throw new AssertionError("stopUsingItem count="+ended);
            // Add durability to the stack only. The registered test item also supplies ordinary rendered stacks.
            stack.set(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE,1);
            stack.set(net.minecraft.core.component.DataComponents.MAX_DAMAGE,20);
            stack.set(net.minecraft.core.component.DataComponents.DAMAGE,0);
            var animal=new net.minecraft.world.entity.monster.Ravager(net.minecraft.world.entity.EntityTypes.RAVAGER,world);
            stack.hurtAndBreak(5,animal,net.minecraft.world.entity.EquipmentSlot.MAINHAND);
            if(lastWearer!=animal || stack.getDamageValue()!=3 || damageCallbacks!=1)throw new AssertionError("living owner and modified damage");
            var origin=player.blockPosition().offset(4,4,0);
            var signal=BuiltInRegistries.BLOCK.getValue(CommonChecks.ID).defaultBlockState();
            world.setBlockAndUpdate(origin.above(),signal);world.setBlockAndUpdate(origin.east(),signal);
            armed=true;notices.clear();world.updateNeighbourForOutputSignal(origin,Blocks.CHEST);armed=false;
            if(!notices.contains(origin.above())||!notices.contains(origin.east()))throw new AssertionError("missing analog notifications "+notices);
            var pist=origin.offset(0,3,0);
            world.setBlockAndUpdate(pist.relative(Direction.EAST),signal);
            world.setBlockAndUpdate(pist.relative(Direction.EAST).above(),Blocks.STONE.defaultBlockState());
            world.setBlockAndUpdate(pist.relative(Direction.EAST).south(),Blocks.DIRT.defaultBlockState());
            var resolver=new net.minecraft.world.level.block.piston.PistonStructureResolver(world,pist,Direction.EAST,true);
            if(!resolver.resolve()||!resolver.getToPush().contains(pist.east().above())||resolver.getToPush().contains(pist.east().south()))
                throw new AssertionError("asymmetric adhesion: "+resolver.getToPush());
            System.out.println("U61 EXTENSIONS selected drop veto, stop once, living-owner wear=3, two analog directions and mutual adhesion");
        }finally{
            armed=false;dropping=true;user=null;player.setItemInHand(InteractionHand.MAIN_HAND,original);
        }
    }
}
