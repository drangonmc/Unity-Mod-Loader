package mc.unity.adapter.forge;

import java.util.*;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.transfer.item.ItemResource;

/** A sole terminal sink can consume or transform items. Earlier writes must be reversible. */
final class ForgeWriteJournal {
    private record Delta(IItemHandler handler, int index, ItemStack before, ItemStack after) {
        void undo() {
            var live = handler.getStackInSlot(index);
            if (ItemStack.matches(before, live)) return; // alias already restored
            if (!ItemStack.matches(after, live))
                throw new ConcurrentModificationException("Slot changed during compensation: " + index);
            if (handler instanceof IItemHandlerModifiable writable) {
                writable.setStackInSlot(index, before.copy());
            } else {
                boolean same = ItemStack.isSameItemSameComponents(before, after);
                int remove = after.getCount() - (same ? before.getCount() : 0);
                int add = before.getCount() - (same ? after.getCount() : 0);
                if (remove > 0) {
                    var preview = handler.extractItem(index, remove, true);
                    if (preview.getCount() != remove || !ItemStack.isSameItemSameComponents(after, preview))
                        throw rejected();
                    var removed = handler.extractItem(index, remove, false);
                    if (removed.getCount() != remove || !ItemStack.isSameItemSameComponents(after, removed))
                        throw rejected();
                }
                if (add > 0 && (!handler.insertItem(index, before.copyWithCount(add), true).isEmpty() ||
                                !handler.insertItem(index, before.copyWithCount(add), false).isEmpty()))
                    throw rejected();
            }
            if (!ItemStack.matches(before,handler.getStackInSlot(index))) throw rejected();
        }
        private IllegalStateException rejected() {
            return new IllegalStateException("Forge compensation refused by " +
                handler.getClass().getName() + " at slot " + index);
        }
    }

    private final ArrayList<Runnable> applied = new ArrayList<>();

    void apply(IItemHandler handler, int slot, ItemResource item, int count, boolean insert) {
        write(handler,slot,item,count,insert,false,false);
    }

    int terminal(IItemHandler handler, int slot, ItemResource item, int count, boolean insert, boolean partial) {
        return write(handler,slot,item,count,insert,true,partial);
    }

    private int write(IItemHandler handler, int slot, ItemResource item, int count, boolean insert,
                      boolean terminal, boolean partial) {
        var before = new ItemStack[handler.getSlots()];
        var references = new ItemStack[before.length];
        for (int i=0; i<before.length; i++) {
            var stack=handler.getStackInSlot(i);
            references[i]=stack;
            before[i]=stack.copy();
        }
        var backing = new BackingWrites();
        int reported;
        try (backing) {
            reported=PlainItemTransactions.move(handler,slot,item,count,insert,false);
        } catch (RuntimeException | Error failure) {
            try { record(handler,before,references,item,-1,insert,backing,true); }
            catch (RuntimeException | Error inspection) {
                if (inspection!=failure) failure.addSuppressed(inspection);
            }
            throw failure;
        }
        record(handler,before,references,item,reported,insert,backing,terminal);
        if (!partial && reported!=count)
            throw new ConcurrentModificationException("Expected " + count + " items, handler accepted " + reported);
        return reported;
    }

    private void record(IItemHandler handler, ItemStack[] before, ItemStack[] references, ItemResource item, int reported,
                        boolean insert, BackingWrites backing, boolean terminal) {
        var privateUndo = new ArrayList<Runnable>();
        try {
            var captured = backing.record(item,insert,privateUndo);
            boolean transformed=before.length!=handler.getSlots();
            long visible=0;
            var counted=Collections.newSetFromMap(new IdentityHashMap<ItemStack,Boolean>());
            int size=Math.min(before.length,handler.getSlots());
            for(int i=0;i<size;i++) {
                var old=before[i];
                var now=handler.getStackInSlot(i);
                if(ItemStack.matches(old,now))continue;
                var change=new Delta(handler,i,old,now.copy());
                applied.add(change::undo);
                // The same slot can be exposed twice by a combined inventory. Every
                // projection retains its undo, but one live stack counts only once.
                if (!counted.add(now.isEmpty() ? references[i] : now)) continue;
                int amount=insert ? now.getCount()-old.getCount() : old.getCount()-now.getCount();
                if(amount<=0 || (!old.isEmpty()&&!item.matches(old)) || (!now.isEmpty()&&!item.matches(now)))
                    transformed=true;
                else visible+=amount;
            }
            if (reported<0) return; // Original failure already aborts; keep every undo without a second size failure.
            // Captured storage is concrete, so a wrong resource or an excessive delta
            // is never explained by a public projection, even for a terminal sink.
            if(captured.unexpected() || captured.amount()>reported)
                throw new ConcurrentModificationException("An enlisted storage changed outside the transfer");
            if(terminal && captured.amount()==0 && !(handler instanceof IItemHandlerModifiable) &&
                    (reported>0 || !transformed && visible==0)) return;
            // Projected slots may mirror all or part of the captured inventory.
            // Only disjoint deltas are additive; a repeated view is counted once.
            if(transformed || visible>reported || !captured.accountsFor(visible,reported))
                throw new ConcurrentModificationException("Unverifiable multi-write Forge layout for " +
                    handler.getClass().getName() + ": reported " + reported + ", visible " + visible +
                    ", backing " + captured.amount());
        } finally {
            // Reverse order restores concrete contents before the public view of any alias.
            applied.addAll(privateUndo);
        }
    }

    void rollback(Throwable failure) {
        for (var undo:applied.reversed()) {
            try { undo.run(); }
            catch (RuntimeException | Error rollback) {
                if (failure!=rollback) failure.addSuppressed(rollback);
            }
        }
        applied.clear();
    }
}
