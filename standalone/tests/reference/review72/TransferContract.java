package mc.unity.adapter.forge;

import java.util.ConcurrentModificationException;
import net.minecraft.SharedConstants;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import net.minecraftforge.items.*;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.*;

/** Isolated mutation and journal faults. No test handler is registered on a game object. */
public final class TransferContract {
    private static ItemStack stack(Item item, int count) {
        if (count==0) return ItemStack.EMPTY;
        var stack=new ItemStack(item,count);
        stack.set(DataComponents.CUSTOM_NAME,Component.literal("Journal verification"));
        return stack;
    }
    private static ItemStack apple(int count){ return stack(Items.APPLE,count); }
    private static void require(boolean condition,String reason){ if(!condition)throw new AssertionError(reason); }

    private static final class Router implements IItemHandler {
        final ItemStackHandler backing;
        final String mode;
        int publicAmount;
        Router(String mode) {
            this.mode=mode;
            backing=new ItemStackHandler(3);
            backing.setStackInSlot(1,apple(9));
        }
        public int getSlots(){return 2;}
        public int getSlotLimit(int i){return 64;}
        public boolean isItemValid(int i,ItemStack stack){return true;}
        public ItemStack getStackInSlot(int slot){
            return switch(mode) {
                case "split" -> slot==0?ItemStack.EMPTY:apple(publicAmount);
                case "void" -> ItemStack.EMPTY;
                case "converted" -> slot==0?apple(publicAmount):stack(Items.STICK,publicAmount*2);
                default -> slot==0?backing.getStackInSlot(0):ItemStack.EMPTY;
            };
        }
        public ItemStack insertItem(int slot, ItemStack item, boolean simulate) {
            if (simulate) return ItemStack.EMPTY;
            int n=item.getCount();
            switch(mode) {
                case "hidden" -> { backing.setStackInSlot(0,item); backing.setStackInSlot(1,stack(Items.STICK,4)); }
                case "extra" -> { backing.setStackInSlot(0,item); backing.setStackInSlot(1,apple(10)); }
                case "opposite" -> { backing.setStackInSlot(0,item); backing.setStackInSlot(1,apple(5)); }
                case "throw" -> { backing.setStackInSlot(0,item); backing.setStackInSlot(1,ItemStack.EMPTY); throw new IllegalArgumentException("post-write"); }
                case "split" -> { backing.setStackInSlot(0,apple(n/2)); publicAmount=n-n/2; }
                case "short" -> { backing.setStackInSlot(0,apple(5)); return apple(n-5); }
                case "invalid" -> { backing.setStackInSlot(0,item); return stack(Items.STICK,2); }
                case "converted" -> publicAmount=n;
                case "void" -> { }
                default -> throw new AssertionError(mode);
            }
            return ItemStack.EMPTY;
        }
        public ItemStack extractItem(int i,int n,boolean simulate){
            if(!mode.equals("split") || i!=1 || n>publicAmount)return ItemStack.EMPTY;
            if(!simulate) publicAmount-=n;
            return apple(n);
        }
    }

    private static void abnormal(ItemResource key,String mode) {
        var router=new Router(mode);
        var journal=new ForgeWriteJournal();
        Throwable error;
        try { journal.terminal(router,0,key,32,true,false);throw new AssertionError(mode+" was accepted"); }
        catch (RuntimeException rejected){ error=rejected; }
        journal.rollback(error);
        require(error.getSuppressed().length==0,"compensation failed "+mode);
        require(router.backing.getStackInSlot(0).isEmpty(),"unrestored primary "+mode);
        require(ItemStack.matches(router.backing.getStackInSlot(1),apple(9)),"unrestored secondary "+mode);
    }

    private static void alias(ItemResource key) {
        var list=NonNullList.withSize(1,ItemStack.EMPTY);
        var first=new ItemStackHandler(list);
        var second=new ItemStackHandler(list);
        var writes=new BackingWrites();
        try(writes) {
            BackingWrites.before(first,0);
            second.setStackInSlot(0,apple(17));
        }
        var undo=new java.util.ArrayList<Runnable>();
        var capture=writes.record(key,true,undo);
        require(!capture.unexpected() && capture.amount()==17,"shared list counted twice");
        undo.reversed().forEach(Runnable::run);
        require(first.getStackInSlot(0).isEmpty() && second.getStackInSlot(0).isEmpty(),"alias undo");
        var combined=new net.minecraftforge.items.wrapper.CombinedInvWrapper(first,second);
        var journal=new ForgeWriteJournal();
        journal.apply(combined,0,key,17,true);
        var failure=new ConcurrentModificationException();
        journal.rollback(failure);
        require(failure.getSuppressed().length==0 && first.getStackInSlot(0).isEmpty(),"visible alias undo");
        first.setStackInSlot(0,apple(17));
        journal.apply(combined,1,key,17,false);
        journal.rollback(failure);
        require(failure.getSuppressed().length==0 && first.getStackInSlot(0).getCount()==17,"visible alias removal");
    }

    private static void callbackError(boolean abort) {
        var journal=new SnapshotJournal<Boolean>() {
            protected Boolean createSnapshot(){return true;}
            protected void revertToSnapshot(Boolean value){throw new AssertionError("abort");}
            protected void onRootCommit(Boolean value){throw new AssertionError("commit");}
        };
        boolean failed=false;
        try (var tx=Transaction.openRoot()) {
            journal.updateSnapshots(tx);
            if(!abort)tx.commit();
        } catch(AssertionError expected) {
            failed=expected.getMessage().equals(abort?"abort":"commit");
        }
        require(failed,"error disappeared");
        require(Transaction.getLifecycle()==Transaction.Lifecycle.NONE,"transaction manager stayed occupied");
        var healthy=new SnapshotJournal<Boolean>() {
            protected Boolean createSnapshot(){return true;}
            protected void revertToSnapshot(Boolean value){}
            protected void onRootCommit(Boolean value){ran=true;}
            boolean ran;
        };
        try(var fresh=Transaction.openRoot()){
            healthy.updateSnapshots(fresh);
            fresh.commit();
        }
        require(healthy.ran,"commit queue was stranded");
    }

    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        for (var item:new Item[]{Items.APPLE,Items.STICK}) {
            var holder=item.builtInRegistryHolder();
            if(!holder.areComponentsBound())holder.bindComponents(DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE,64).build());
        }
        var key=ItemResource.of(ItemStackTemplate.fromNonEmptyStack(apple(1)));
        for(String mode:new String[]{"hidden","extra","opposite","throw","short","invalid"})abnormal(key,mode);
        alias(key);
        var split=new Router("split");
        var journal=new ForgeWriteJournal();
        journal.apply(split,0,key,32,true);
        var failure=new ConcurrentModificationException();
        journal.rollback(failure);
        require(failure.getSuppressed().length==0 && split.publicAmount==0 && split.backing.getStackInSlot(0).isEmpty(),"split undo");
        for(String mode:new String[]{"void","converted"})
            require(new ForgeWriteJournal().terminal(new Router(mode),0,key,32,true,false)==32,"terminal "+mode);
        callbackError(true);
        callbackError(false);
        System.out.println("PASS transfer edge cases=14");
    }
}
