package net.neoforged.neoforge.transfer.fluid;

import net.minecraft.core.*;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.fluids.FluidStack;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.*;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/** Native bucket exchange against an opted-in NeoForge block capability. One bucket is 1,000 mB. */
public final class FluidUtil {
    public interface BucketContents { Fluid unityContainedFluid(); }
    private FluidUtil(){}
    public static FluidStack getStack(ResourceHandler<FluidResource> handler, int index) {
        var resource = handler.getResource(index);
        if (resource.isEmpty()) {
            return FluidStack.EMPTY;
        }
        return resource.toStack(handler.getAmountAsInt(index));
    }
    public static FluidStack getFirstStackContained(ItemStack stack) {
        if (stack.isEmpty()) {
            return FluidStack.EMPTY;
        }
        var handler = ItemAccess.forStack(stack).oneByOne().getCapability(Capabilities.Fluid.ITEM);
        if (handler == null) {
            if(stack.getItem() instanceof BucketItem bucket && (Object)bucket instanceof BucketContents contents){
                var fluid=contents.unityContainedFluid();
                return fluid==Fluids.EMPTY?FluidStack.EMPTY:new FluidStack(fluid,net.neoforged.neoforge.fluids.FluidType.BUCKET_VOLUME);
            }
            return FluidStack.EMPTY;
        }
        int size = handler.size();
        for (int index = 0; index < size; ++index) {
            var fluidStack = getStack(handler, index);
            if (!fluidStack.isEmpty()) {
                return fluidStack;
            }
        }
        return FluidStack.EMPTY;
    }
    public static boolean interactWithFluidHandler(Player player,InteractionHand hand,Level level,BlockPos pos,Direction side) {
        var handler=Capabilities.Fluid.BLOCK.getCapability(level,pos,null,null,side);
        if(handler==null)return false;
        var held=player.getItemInHand(hand);
        var container=ItemAccess.forPlayerInteraction(player,hand).oneByOne().getCapability(Capabilities.Fluid.ITEM);
        if (container!=null) {
            try (var tx=Transaction.open(Transaction.getCurrentOpenedTransaction())) {
                int moved=net.neoforged.neoforge.transfer.ResourceHandlerUtil.move(container,handler,r->true,Integer.MAX_VALUE,tx);
                if(moved==0)moved=net.neoforged.neoforge.transfer.ResourceHandlerUtil.move(handler,container,r->true,Integer.MAX_VALUE,tx);
                if(moved==0)return false;
                if(!level.isClientSide())tx.commit();
                return true;
            }
        }
        try(var tx=Transaction.open(Transaction.getCurrentOpenedTransaction())) {
            Item result=null;
            if(held.is(Items.BUCKET)) {
                for(int i=0;i<handler.size();i++) {
                    var fluid=handler.getResource(i);
                    if(fluid.isEmpty() || !fluid.getComponentsPatch().isEmpty() || handler.getAmountAsLong(i)<1000)continue;
                    var filled=fluid.getFluid().getBucket();
                    if(filled==Items.AIR)continue;
                    try(var attempt=Transaction.open(tx)){
                        if(handler.extract(i,fluid,1000,attempt)!=1000)continue;
                        attempt.commit();result=filled;break;
                    }
                }
            }else{
                if (held.getItem() instanceof BucketItem bucket && (Object)bucket instanceof BucketContents contents) {
                    Fluid liquid=contents.unityContainedFluid();
                    if(liquid!=Fluids.EMPTY && handler.insert(FluidResource.of(liquid),1000,tx)==1000)result=Items.BUCKET;
                }
            }
            if(result==null)return false;
            if(!level.isClientSide()) {
                tx.commit();
                player.setItemInHand(hand,ItemUtils.createFilledResult(held,player,result.getDefaultInstance()));
            }
            return true;
        }
    }
}
