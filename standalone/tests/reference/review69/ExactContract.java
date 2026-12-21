package mc.unity.adapter.forge;

import java.util.ConcurrentModificationException;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import net.minecraftforge.items.IItemHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.*;

/** Isolated adversarial return counts. No capabilities are installed on any game object. */
public final class ExactContract {
    private static ItemStack apple(int amount){
        if(amount==0)return ItemStack.EMPTY;
        var stack=new ItemStack(Items.APPLE,amount);
        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Settlement check"));
        return stack;
    }
    private static final class Shrinking implements IItemHandler {
        private final boolean deposit;
        private final int accepted;
        private int stock;
        Shrinking(boolean deposit,int accepted){
            this.deposit=deposit;
            this.accepted=accepted;
            stock=deposit?0:64;
        }
        public int getSlots(){return 1;}
        public ItemStack getStackInSlot(int slot){return apple(stock);}
        public int getSlotLimit(int slot){return 64;}
        public boolean isItemValid(int slot,ItemStack item){return item.is(Items.APPLE);}
        public ItemStack insertItem(int slot,ItemStack input,boolean simulate){
            int n=Math.min(input.getCount(),64-stock);
            if(!simulate){
                if(deposit)n=Math.min(n,accepted);
                stock+=n;
            }
            return input.copyWithCount(input.getCount()-n);
        }
        public ItemStack extractItem(int slot,int amount,boolean simulate){
            int n=Math.min(amount,stock);
            if(!simulate){
                if(!deposit)n=Math.min(n,accepted);
                stock-=n;
            }
            return apple(n);
        }
    }
    private static final class Other extends SnapshotJournal<Integer> {
        int stock;
        protected Integer createSnapshot(){return stock;}
        protected void revertToSnapshot(Integer previous){stock=previous;}
    }
    public static void main(String[] args){
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        // Standalone vanilla bootstrap has no datapack reload. Bind the one test item only.
        var holder=Items.APPLE.builtInRegistryHolder();
        if(!holder.areComponentsBound())holder.bindComponents(net.minecraft.core.component.DataComponentMap.EMPTY);
        var apple=ItemResource.of(ItemStackTemplate.fromNonEmptyStack(apple(1)));
        int cases=0;
        for(boolean deposit:new boolean[]{false,true})for(int actual=0;actual<=64;actual++){
            var forge=new Shrinking(deposit,actual);
            var other=new Other();
            boolean committed=false;
            try(var root=Transaction.openRoot()){
                other.updateSnapshots(root);other.stock=64;
                PlainItemTransactions.settleExact(forge,0,apple,64,deposit,forge.getStackInSlot(0));
                root.commit();committed=true;
            } catch(ConcurrentModificationException rejected) {
                if(actual==64)throw rejected;
            }
            if(committed!=(actual==64) || other.stock!=(committed?64:0) || forge.stock!=(committed==deposit?64:0))
                throw new AssertionError("direction="+deposit+" accepted="+actual);
            cases++;
        }
        int grouped=0;
        for(boolean deposit:new boolean[]{false,true})for(int actual=0;actual<64;actual++){
            var source=new Shrinking(false,64);
            var destination=new Shrinking(true,64);
            var last=new Shrinking(deposit,actual);
            var journal=new ForgeWriteJournal();
            boolean refused=false;
            try{
                journal.apply(source,0,apple,32,false);
                journal.apply(destination,0,apple,32,true);
                journal.apply(last,0,apple,64,deposit);
            }catch(ConcurrentModificationException conflict){
                journal.rollback(conflict);
                if(conflict.getSuppressed().length!=0)throw new AssertionError(conflict);
                refused=true;
            }
            if(!refused || source.stock!=64 || destination.stock!=0 || last.stock!=(deposit?0:64))
                throw new AssertionError("rollback prefix "+actual);
            grouped++;
        }
        System.out.println("PASS grouped cases="+grouped);
        System.out.println("PASS exact cases="+cases);
    }
}
