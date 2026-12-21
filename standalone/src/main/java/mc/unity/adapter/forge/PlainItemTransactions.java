package mc.unity.adapter.forge;

import java.util.*;
import java.util.function.BooleanSupplier;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.items.IItemHandler;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.*;

/** A Forge inventory may be a remote network. Only simulate during preparation, on the real route. */
public final class PlainItemTransactions {
    private static final ThreadLocal<Batch> current = new ThreadLocal<>();
    // A standalone call returns the actual count. An enclosing transaction instead owns
    // a promise: either the entire staged amount settles or the root is aborted.
    private static final ThreadLocal<Counted> counted = new ThreadLocal<>();
    private static final class Counted {
        Change authorized;
        int settled;
    }

    static int independent(ResourceHandler<ItemResource> handler,int slot,ItemResource item,int amount,
                           boolean insert,boolean simulate) {
        if(counted.get()!=null)throw new IllegalStateException("Reentrant independent transfer");
        try(var root=Transaction.openRoot()){
            int moved=move(handler,slot,item,amount,insert,root);
            if(moved<0 || moved>amount)throw new IllegalStateException("Invalid native transfer amount");
            if(simulate || moved==0)return moved;
            var batch=current.get();
            if(batch!=null && batch.changes.size()==1 && root.unityOwnsOnly(batch)){
                var only=batch.changes.getFirst();
                if(only.slot.port.forge && only.count==moved && only.item.equals(item) && only.insert==insert){
                    var receipt=new Counted();
                    receipt.authorized=only;
                    counted.set(receipt);
                    try { root.commit(); return receipt.settled; }
                    finally { counted.remove(); }
                }
            }
            root.commit();
            return moved;
        }
    }
    record Port(BlockEntity owner, Direction face, boolean forge) {
        boolean live() {
            return !owner.isRemoved() && owner.getLevel() instanceof ServerLevel world &&
                world.getServer().isSameThread() && world.isLoaded(owner.getBlockPos()) &&
                world.getBlockEntity(owner.getBlockPos()) == owner;
        }
        IItemHandler forgeHandler() {
            var ref=((ICapabilityProvider)owner).getCapability(ForgeCapabilities.ITEM_HANDLER,face);
            return ref==null ? null : ref.orElse(null);
        }
        ResourceHandler<ItemResource> neoHandler() {
            return Capabilities.Item.BLOCK.unityRegistered(owner.getLevel(),owner.getBlockPos(),owner.getBlockState(),owner,face);
        }
    }
    private record Slot(Port port,int index) {}
    private record Change(Slot slot, ItemStack before, long initialAmount, int size, Class<?> implementation,
                          ItemResource item, int count, boolean insert, BooleanSupplier valid,
                          InventoryRoutes.Watch route) {
        void validateRoute(){route.validate();}
        ItemStack after() {
            long quantity = insert ? (initialAmount > Long.MAX_VALUE-count ? Long.MAX_VALUE : initialAmount+count) : initialAmount-count;
            return quantity<=0 ? ItemStack.EMPTY : item.toStack((int)Math.min(quantity,Integer.MAX_VALUE));
        }
        private boolean unchanged(int slots,ItemStack stack,Class<?> type) {
            return slots==size && implementation==type && ItemStack.matches(stack,before);
        }
        void checkOwner() {
            validateRoute();
            if(!valid.getAsBoolean() || !slot.port.live())throw conflict();
        }
        IItemHandler checkedForge() {
            checkOwner();
            var handler=slot.port.forgeHandler();
            int index=slot.index;
            if(handler==null || handler.getSlots()!=size ||
                    !unchanged(size,handler.getStackInSlot(index),handler.getClass()) ||
                    move(handler,index,item,count,insert,true)!=count)throw conflict();
            checkOwner();
            return handler;
        }
        void applyNative(Transaction tx) {
            checkOwner();
            var handler=slot.port.neoHandler();
            int index=slot.index;
            if(handler==null || handler.size()!=size || handler.getAmountAsLong(index)!=initialAmount ||
                    !unchanged(size,stack(handler,index),handler.getClass()))throw conflict();
            if(move(handler,index,item,count,insert,tx)!=count)throw conflict();
        }
    }
    private static ConcurrentModificationException conflict() {
        return new ConcurrentModificationException("Item transfer route or stock changed before commit");
    }
    private static ItemStack stack(ResourceHandler<ItemResource> h,int i) {
        return h.getResource(i).toStack(h.getAmountAsInt(i));
    }
    static int move(IItemHandler h,int i,ItemResource item,int count,boolean insert,boolean simulate) {
        ItemStack result=insert ? h.insertItem(i,item.toStack(count),simulate) : h.extractItem(i,count,simulate);
        if(result.getCount()<0 || result.getCount()>count || !result.isEmpty() && !item.matches(result))
            throw new IllegalStateException("Invalid Forge inventory result");
        return insert ? count-result.getCount() : result.getCount();
    }
    // The provider has just simulated this exact request on the server thread. A short
    // write breaks the quote. Restore only a verified delta, never an entire container.
    static void settleExact(IItemHandler handler,int index,ItemResource item,int count,
                            boolean insert,ItemStack before) {
        int actual=move(handler,index,item,count,insert,false);
        if(actual==count)return;
        if(actual>0){
            var now=handler.getStackInSlot(index);
            long expected=(long)before.getCount()+(insert ? actual : -actual);
            if(now.getCount()!=expected || !now.isEmpty() && !item.matches(now) ||
                    move(handler,index,item,actual,!insert,true)!=actual ||
                    move(handler,index,item,actual,!insert,false)!=actual ||
                    !ItemStack.matches(before,handler.getStackInSlot(index)))
                throw new IllegalStateException("Forge provider changed its quote and could not reverse the exact delta: "+
                    handler.getClass().getName()+" slot "+index+" expected "+count+" actual "+actual);
        }
        throw conflict();
    }
    private static int move(ResourceHandler<ItemResource> h,int i,ItemResource item,int count,boolean insert,TransactionContext tx) {
        return insert ? h.insert(i,item,count,tx) : h.extract(i,item,count,tx);
    }
    private static final class Batch extends SnapshotJournal<List<Change>> {
        final ArrayList<Change> changes=new ArrayList<>();
        boolean preparing, resolvingNative;
        protected List<Change> createSnapshot(){return List.copyOf(changes);}
        protected void revertToSnapshot(List<Change> snapshot){
            changes.clear();
            changes.addAll(snapshot);
        }
        Change prior(Slot slot) {
            for(var change:changes)
                if(change.slot.equals(slot))return change;
            return null;
        }
        boolean accepts(Slot slot,ItemResource item,boolean insert){
            if(preparing && !(resolvingNative && slot.port.forge))return false;
            var prior=prior(slot);
            // Different sides can expose the same inventory with different permissions.
            // Coalesce only matching quotes from the exact same side and slot.
            return prior==null || prior.item.equals(item) && prior.insert==insert;
        }
        protected void onRootCommit(List<Change> initial) {
            var dirty=Collections.newSetFromMap(new IdentityHashMap<BlockEntity,Boolean>());
            for(var change:changes) {
                var port=change.slot.port;
                if(port.forge && dirty.add(port.owner) && port.live())port.owner.setChanged();
            }
        }
    }
    static boolean pendingForge() {
        var batch = current.get();
        return batch != null && batch.changes.stream().anyMatch(c -> c.slot.port.forge);
    }
    static ItemStack projected(Port port,int index,ItemStack actual) {
        var b=current.get();
        if(b!=null && !b.preparing) for(var c:b.changes)
            if(c.slot.index==index && c.slot.port.equals(port)) return c.after();
        return actual;
    }
    static int stage(Port port,BooleanSupplier valid,int i,ItemResource item,int requested,
                     boolean insert,boolean simulate,TransactionContext context) {
        if(context==null || context!=Transaction.getCurrentOpenedTransaction())
            throw new IllegalStateException("Expected the current transaction");
        if(requested<=0 || item.isEmpty() || !port.live() || !valid.getAsBoolean())return 0;
        var slot=new Slot(port,i);
        var batch=current.get();
        if(batch!=null && !batch.accepts(slot,item,insert))return 0;
        var previous=batch==null ? null : batch.prior(slot);
        var route=previous==null ? InventoryRoutes.watch(port.owner) : previous.route;
        route.validate();
        int reserved=previous==null ? 0 : previous.count;
        int limit=port.forge ? Math.min(Item.ABSOLUTE_MAX_STACK_SIZE,item.toStack().getMaxStackSize()) : Integer.MAX_VALUE;
        int remaining=Math.min(requested,limit-reserved);
        if(remaining<=0)return 0;

        ItemStack before;
        Class<?> type;
        int size,offered;
        long initialAmount;
        if(port.forge) {
            var handler=port.forgeHandler();
            if(handler==null || i<0 || i>=handler.getSlots())return 0;
            type=handler.getClass();
            size=handler.getSlots();
            before=handler.getStackInSlot(i).copy();
            initialAmount=before.getCount();
            if(!suitable(before,item,insert))return 0;
            offered=move(handler,i,item,reserved+remaining,insert,true);
            if(offered>reserved && offered<reserved+remaining &&
                move(handler,i,item,offered,insert,true)!=offered)return 0;
        } else {
            var handler=port.neoHandler();
            if(handler==null || i<0 || i>=handler.size())return 0;
            type=handler.getClass();
            size=handler.size();
            before=stack(handler,i).copy();
            initialAmount=handler.getAmountAsLong(i);
            if(!suitable(before,item,insert))return 0;
            try(var probe=Transaction.open(context)){
                offered=move(handler,i,item,reserved+remaining,insert,probe);
            }
        }
        if(previous!=null && (!previous.valid.getAsBoolean() || !previous.unchanged(size,before,type)
                || previous.initialAmount!=initialAmount))throw conflict();
        if(offered<0 || offered>reserved+remaining)throw new IllegalStateException("Invalid simulated item count");
        if(offered<=reserved)return 0;
        int delta=offered-reserved;
        if(simulate)return delta;

        batch=current.get();
        if(batch==null){batch=new Batch();current.set(batch);}
        if(!batch.accepts(slot,item,insert) || batch.prior(slot)!=previous)return 0;
        batch.updateSnapshots(context);
        BooleanSupplier tokens=previous==null ? valid : ()->previous.valid.getAsBoolean() && valid.getAsBoolean();
        var change=new Change(slot,before,initialAmount,size,type,item,offered,insert,tokens,route);
        if(previous==null)batch.changes.add(change);
        else batch.changes.set(batch.changes.indexOf(previous),change);
        return delta;
    }
    private static boolean suitable(ItemStack stack,ItemResource value,boolean insert) {
        return stack.isEmpty() ? insert : value.matches(stack);
    }

    /** Keep an optimistic quote across ticks without leaving a NeoForge transaction open on the server thread. */
    public static final class Reservation implements AutoCloseable {
        private final Thread thread=Thread.currentThread();
        private final net.minecraft.server.level.ServerPlayer player;
        private final List<Change> changes;
        private boolean closed;
        private Reservation(Batch b,net.minecraft.server.level.ServerPlayer player) {
            this.player=player;
            changes=List.copyOf(b.changes);
        }
        private void checkThread(){if(thread!=Thread.currentThread())throw new IllegalStateException("Wrong reservation thread");}
        public void close(){checkThread();closed=true;}
        /** Rejoin the caller's current scope after waiting for player input. The quote is single-use. */
        public void enlist(TransactionContext tx) {
            checkThread();
            if(closed)throw new IllegalStateException("Reservation already closed");
            if(tx==null || tx!=Transaction.getCurrentOpenedTransaction())
                throw new IllegalStateException("Expected the current transaction");
            var batch=current.get();
            if(batch!=null){
                if(batch.preparing)throw new IllegalStateException("Inventory commit in progress");
                for(var change:changes)
                    if(batch.prior(change.slot)!=null)
                        throw new IllegalStateException("Reservation overlaps an already staged slot");
            }
            closed=true;
            if(player!=null && (player.connection==null || !player.connection.isAcceptingMessages() ||
                player.level().getServer().getPlayerList().getPlayer(player.getUUID())!=player))
                throw new ConcurrentModificationException("Transfer initiator disconnected");
            changes.forEach(Change::validateRoute);
            if(batch==null){batch=new Batch();current.set(batch);}
            batch.updateSnapshots(tx);
            batch.changes.addAll(changes);
        }
        public void commit() {
            try(var tx=Transaction.openRoot()){
                enlist(tx);
                tx.commit();
            }
        }
    }
    public static Reservation reserve(Transaction root,net.minecraft.server.level.ServerPlayer player) {
        var batch=current.get();
        if(batch==null || batch.preparing || batch.changes.isEmpty() || !root.unityOwnsOnly(batch))
            throw new IllegalStateException("Reservation requires an open root with only staged transfer operations");
        var quote=new Reservation(batch,player);
        root.close();
        return quote;
    }

    private static void commitForge(List<Change> changes) {
        var writes=changes.stream().filter(change->change.slot.port.forge).toList();
        if(writes.isEmpty())return;
        if(writes.size()==1){
            var change=writes.getFirst();
            var handler=change.checkedForge();
            var receipt=counted.get();
            if(receipt!=null && receipt.authorized==change)
                receipt.settled=move(handler,change.slot.index,change.item,change.count,change.insert,false);
            else settleExact(handler,change.slot.index,change.item,change.count,change.insert,change.before);
            return;
        }

        // Check the entire batch before the first ordinary write. Resolve again before each
        // write because an earlier handler may alias a later port or change its routing.
        writes.forEach(Change::checkedForge);
        var journal=new ForgeWriteJournal();
        try {
            for(var change:writes) {
                journal.apply(change.checkedForge(),change.slot.index,change.item,change.count,change.insert);
            }
        } catch(RuntimeException | Error failure) {
            journal.rollback(failure);
            throw failure;
        }
    }

    /** Native participants can still be rolled back when the Forge phase rejects a write. */
    public static void finish(Transaction root,boolean aborted) {
        var b=current.get();
        try {
            if(b==null)return;
            if(aborted || b.changes.isEmpty())return;
            if(b.preparing)throw new IllegalStateException("Recursive inventory commit");
            b.preparing=true;
            b.changes.forEach(Change::validateRoute);
            // A native network can discover further Forge slots while resolving its delegates.
            int staged=b.changes.size();
            b.resolvingNative=true;
            try {
                for(int i=0;i<staged;i++){
                    Change change=b.changes.get(i);
                    if(!change.slot.port.forge)change.applyNative(root);
                }
            } finally { b.resolvingNative=false; }
            b.changes.forEach(Change::validateRoute);
            commitForge(b.changes);
        } finally {
            // The manager permits a new root from an onRootCommit callback.
            current.remove();counted.remove();ItemTransfers.endRoot();
        }
    }
}
