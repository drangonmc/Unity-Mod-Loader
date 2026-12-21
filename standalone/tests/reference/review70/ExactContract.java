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
    /** A publicly one-way port over an actual setter-capable backing slot. */
    private static final class OneWay implements IItemHandler {
        private final IItemHandler store;
        private final boolean deposit,fail;
        private final int accepted;
        OneWay(IItemHandler store,boolean deposit,int accepted,boolean fail){
            this.store=store;this.deposit=deposit;this.accepted=accepted;this.fail=fail;
        }
        public int getSlots(){return 1;}
        public ItemStack getStackInSlot(int i){return store.getStackInSlot(0);}
        public int getSlotLimit(int i){return 64;}
        public boolean isItemValid(int i,ItemStack stack){return deposit;}
        public ItemStack insertItem(int i,ItemStack stack,boolean simulate){
            if(!deposit)return stack;
            if(simulate)return ItemStack.EMPTY;
            int n=Math.min(stack.getCount(),accepted);
            var left=store.insertItem(0,stack.copyWithCount(n),false);
            if(fail)throw new IllegalArgumentException("after write");
            return stack.copyWithCount(stack.getCount()-n+left.getCount());
        }
        public ItemStack extractItem(int i,int n,boolean simulate){
            if(deposit)return ItemStack.EMPTY;
            if(simulate)return store.extractItem(0,n,true);
            var result=store.extractItem(0,Math.min(n,accepted),false);
            if(fail)throw new IllegalArgumentException("after write");
            return result;
        }
    }
    private static int testOneWay(ItemResource item){
        int cases=0;
        for(boolean deposit:new boolean[]{false,true})for(boolean fail:new boolean[]{false,true})
            for(int n:new int[]{1,7,32,63,64}){
                var storage=new net.minecraftforge.items.ItemStackHandler(2);
                storage.setStackInSlot(1,apple(13));
                if(!deposit)storage.setStackInSlot(0,apple(64));
                var journal=new ForgeWriteJournal();
                var control=new Shrinking(false,64);
                journal.apply(control,0,item,12,false);
                var source=new OneWay(storage,deposit,n,fail);
                RuntimeException cause=null;
                try{journal.apply(source,0,item,64,deposit);}
                catch(ConcurrentModificationException rejected){if(n==64 || fail)throw rejected;cause=rejected;}
                catch(IllegalArgumentException injected){if(!fail || !"after write".equals(injected.getMessage()))throw injected;cause=injected;}
                if(cause==null){
                    if(fail || n!=64)throw new AssertionError("short operation accepted");
                    cause=new ConcurrentModificationException("later participant refused");
                }
                journal.rollback(cause);
                if(cause.getSuppressed().length!=0 || control.stock!=64 ||
                   !ItemStack.matches(storage.getStackInSlot(0),apple(deposit?0:64)) ||
                   !ItemStack.matches(storage.getStackInSlot(1),apple(13)))throw new AssertionError(cause);
                cases++;
            }
        return cases;
    }
    /** Virtual slot zero fans out into a one-way tracked slot and an opaque reversible slot. */
    private static final class SplitPort implements IItemHandler {
        final IItemHandler tracked;
        final Shrinking opaque;
        final boolean deposit;
        SplitPort(IItemHandler backing, boolean deposit) {
            this.deposit=deposit;
            this.tracked=new OneWay(backing,deposit,64,false);
            this.opaque=new Shrinking(deposit,64);
        }
        public int getSlots(){return 3;}
        public int getSlotLimit(int slot){return 64;}
        public boolean isItemValid(int slot,ItemStack stack){return true;}
        public ItemStack getStackInSlot(int slot){
            if(slot==0)return ItemStack.EMPTY;
            return slot==1 ? tracked.getStackInSlot(0) : opaque.getStackInSlot(0);
        }
        public ItemStack insertItem(int slot,ItemStack stack,boolean simulate){
            if(slot==2)return opaque.insertItem(0,stack,simulate);
            if(!deposit || slot!=0 || stack.getCount()!=64)return stack;
            if(!tracked.insertItem(0,apple(32),simulate).isEmpty() ||
               !opaque.insertItem(0,apple(32),simulate).isEmpty())throw new AssertionError("partial split");
            return ItemStack.EMPTY;
        }
        public ItemStack extractItem(int slot,int n,boolean simulate){
            if(slot==2)return opaque.extractItem(0,n,simulate);
            if(deposit || slot!=0 || n!=64)return ItemStack.EMPTY;
            if(tracked.extractItem(0,32,simulate).getCount()!=32 ||
               opaque.extractItem(0,32,simulate).getCount()!=32)throw new AssertionError("partial split");
            return apple(64);
        }
    }
    private static int splitCases(ItemResource item) {
        int cases=0;
        for(boolean vanilla:new boolean[]{false,true})for(boolean deposit:new boolean[]{false,true}){
            var backing=vanilla ? new net.minecraftforge.items.wrapper.InvWrapper(new net.minecraft.world.SimpleContainer(2))
                : new net.minecraftforge.items.ItemStackHandler(2);
            backing.setStackInSlot(0,apple(deposit?0:64));
            backing.setStackInSlot(1,apple(3));
            var port=new SplitPort(backing,deposit);
            var journal=new ForgeWriteJournal();
            journal.apply(port,0,item,64,deposit);
            if(port.getStackInSlot(1).getCount()!=32 || port.getStackInSlot(2).getCount()!=32)
                throw new AssertionError("wrong visible split");
            var conflict=new ConcurrentModificationException("cancel");
            journal.rollback(conflict);
            if(conflict.getSuppressed().length!=0 || !ItemStack.matches(backing.getStackInSlot(1),apple(3))
                || !ItemStack.matches(port.getStackInSlot(1),apple(deposit?0:64))
                || !ItemStack.matches(port.getStackInSlot(2),apple(deposit?0:64)))throw new AssertionError(conflict);
            cases++;
        }
        return cases;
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
        if(!holder.areComponentsBound())holder.bindComponents(net.minecraft.core.component.DataComponentMap.builder().set(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE,64).build());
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
        System.out.println("PASS split cases="+splitCases(apple));
        System.out.println("PASS one-way cases="+testOneWay(apple));
        System.out.println("PASS grouped cases="+grouped);
        System.out.println("PASS exact cases="+cases);
    }
}
