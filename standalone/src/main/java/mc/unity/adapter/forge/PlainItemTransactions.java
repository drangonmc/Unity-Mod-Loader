package mc.unity.adapter.forge;

import java.util.*;
import java.util.function.BooleanSupplier;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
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
    private static volatile Map<Level,java.util.concurrent.atomic.AtomicLong> revisions=Map.of();
    private static java.util.concurrent.atomic.AtomicLong watch(Level world) {
        var revision=revisions.get(world);
        if(revision!=null)return revision;
        synchronized(PlainItemTransactions.class) {
            var copy=new IdentityHashMap<>(revisions);
            revision=copy.computeIfAbsent(world,unused->new java.util.concurrent.atomic.AtomicLong());
            revisions=Map.copyOf(copy);
            return revision;
        }
    }
    public static synchronized void unloaded(Level world) {
        var revision=revisions.get(world);
        if(revision==null)return;
        revision.incrementAndGet();
        var copy=new IdentityHashMap<>(revisions);
        copy.remove(world);revisions=Map.copyOf(copy);
    }
    public static synchronized void clear() {
        revisions.values().forEach(java.util.concurrent.atomic.AtomicLong::incrementAndGet);
        revisions=Map.of();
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
                          java.util.concurrent.atomic.AtomicLong revision, long at) {
        void validateRoute(){if(revision.get()!=at)throw new ConcurrentModificationException("Inventory network topology changed");}
        ItemStack after() {
            long quantity = insert ? (initialAmount > Long.MAX_VALUE-count ? Long.MAX_VALUE : initialAmount+count) : initialAmount-count;
            return quantity<=0 ? ItemStack.EMPTY : item.toStack((int)Math.min(quantity,Integer.MAX_VALUE));
        }
        private boolean unchanged(int slots,ItemStack stack,Class<?> type) {
            return slots==size && implementation==type && ItemStack.matches(stack,before);
        }
        void apply(Transaction tx) {
            validateRoute();
            Port port=slot.port;
            if(!valid.getAsBoolean() || !port.live())throw conflict();
            int i=slot.index;
            if(port.forge) {
                var handler=port.forgeHandler();
                if(handler==null || handler.getSlots()!=size || !unchanged(size,handler.getStackInSlot(i),handler.getClass()) ||
                    move(handler,i,item,count,insert,true)!=count)throw conflict();
                // The only non-journaled write is the final one, with two possible valid returns (0 or 1).
                if(move(handler,i,item,count,insert,false)!=count)throw conflict();
            } else {
                var handler=port.neoHandler();
                if(handler==null || handler.size()!=size || handler.getAmountAsLong(i)!=initialAmount || !unchanged(size,stack(handler,i),handler.getClass()))throw conflict();
                if(move(handler,i,item,count,insert,tx)!=count)throw conflict();
            }
        }
    }
    private static ConcurrentModificationException conflict() {
        return new ConcurrentModificationException("Item transfer route or stock changed before commit");
    }
    private static ItemStack stack(ResourceHandler<ItemResource> h,int i) {
        return h.getResource(i).toStack(h.getAmountAsInt(i));
    }
    private static int move(IItemHandler h,int i,ItemResource item,int count,boolean insert,boolean simulate) {
        ItemStack result=insert ? h.insertItem(i,item.toStack(count),simulate) : h.extractItem(i,count,simulate);
        if(result.getCount()<0 || result.getCount()>count || !result.isEmpty() && !item.matches(result))
            throw new IllegalStateException("Invalid Forge inventory result");
        return insert ? count-result.getCount() : result.getCount();
    }
    private static int move(ResourceHandler<ItemResource> h,int i,ItemResource item,int count,boolean insert,TransactionContext tx) {
        return insert ? h.insert(i,item,count,tx) : h.extract(i,item,count,tx);
    }
    private static final class Batch extends SnapshotJournal<Integer> {
        final ArrayList<Change> changes=new ArrayList<>();
        boolean preparing, resolvingNative;
        protected Integer createSnapshot(){return changes.size();}
        protected void revertToSnapshot(Integer length){changes.subList(length,changes.size()).clear();}
        boolean accepts(Slot slot) {
            return (!preparing || resolvingNative && slot.port.forge) && !reserves(slot);
        }
        boolean reserves(Slot slot) {
            // Forge does not promise independent slots, reversibility, or a stable identity across faces.
            return changes.stream().anyMatch(c->slot.port.forge && c.slot.port.forge || c.slot.equals(slot));
        }
        protected void onRootCommit(Integer initial) {
            for(var change:changes) if(change.slot.port.forge && change.slot.port.live()) change.slot.port.owner.setChanged();
        }
    }
    /** Losing connectivity invalidates outstanding quotes in the affected world even if a mod caches its route. */
    public static void invalidate(Level world) {
        var revision=revisions.get(world);
        if(revision!=null)revision.incrementAndGet();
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
        if(batch!=null && !batch.accepts(slot)) return 0;
        var revision=watch(port.owner.getLevel());
        long at=revision.get();
        ItemStack before; Class<?> type; int size,count; long initialAmount;
        if(port.forge) {
            var h=port.forgeHandler();if(h==null)return 0;
            size=h.getSlots();if(i<0 || i>=size)return 0;
            type=h.getClass();before=h.getStackInSlot(i).copy();initialAmount=before.getCount();
            if(!suitable(before,item,insert))return 0;
            count=move(h,i,item,1,insert,true);
        } else {
            var h=port.neoHandler();if(h==null)return 0;
            size=h.size();if(i<0 || i>=size)return 0;
            type=h.getClass();before=stack(h,i).copy();initialAmount=h.getAmountAsLong(i);
            if(!suitable(before,item,insert))return 0;
            try(var probe=Transaction.open(context)){ count=move(h,i,item,requested,insert,probe); }
        }
        if(count<0 || count>requested)throw new IllegalStateException("Invalid simulated item count");
        if(count==0 || simulate)return count;
        batch=current.get();
        if(batch==null){batch=new Batch();current.set(batch);}
        if(!batch.accepts(slot))return 0;
        batch.updateSnapshots(context);
        batch.changes.add(new Change(slot,before,initialAmount,size,type,item,count,insert,valid,revision,at));
        return count;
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
        public void commit() {
            checkThread();
            if(closed)throw new IllegalStateException("Reservation already closed");
            closed=true;
            if(player!=null && (player.connection==null || !player.connection.isAcceptingMessages() ||
                player.level().getServer().getPlayerList().getPlayer(player.getUUID())!=player))
                throw new ConcurrentModificationException("Transfer initiator disconnected");
            changes.forEach(Change::validateRoute);
            try(var tx=Transaction.openRoot()){
                var b=new Batch();b.updateSnapshots(tx);b.changes.addAll(changes);current.set(b);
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

    /** All reversible native operations enlist in the still-open root before the final Forge operation. */
    public static void finish(Transaction root,boolean aborted) {
        var b=current.get();
        try {
            if(b==null)return;
            if(aborted || b.changes.isEmpty())return;
            if(b.preparing)throw new IllegalStateException("Recursive inventory commit");
            b.preparing=true;
            b.changes.forEach(Change::validateRoute);
            // A native network may itself route into one ordinary Forge handler.
            // Let that final delegate join the same journal during the native call.
            int staged=b.changes.size();
            b.resolvingNative=true;
            try {
                for(int i=0;i<staged;i++){
                    Change change=b.changes.get(i);
                    if(!change.slot.port.forge)change.apply(root);
                }
            } finally { b.resolvingNative=false; }
            b.changes.forEach(Change::validateRoute);
            for(var change:b.changes) if(change.slot.port.forge)change.apply(root);
        } finally {current.remove();ItemTransfers.endRoot();}
    }
}
