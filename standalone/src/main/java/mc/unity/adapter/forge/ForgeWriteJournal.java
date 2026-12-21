package mc.unity.adapter.forge;

import java.util.ArrayList;
import java.util.ConcurrentModificationException;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * Undo log for a root commit spanning ordinary Forge handlers. Insertion into a
 * routing slot may change several backing slots, leaving the named slot empty.
 * Record the observed item deltas, never restore an entire block entity or network.
 */
final class ForgeWriteJournal {
    private record Delta(IItemHandler handler, int slot, ItemResource item, int change,
                         ItemStack before, ItemStack after) {
        void undoRemaining() {
            if (!ItemStack.matches(before, handler.getStackInSlot(slot))) undo();
        }

        void undo() {
            if (!ItemStack.matches(after, handler.getStackInSlot(slot)))
                throw new ConcurrentModificationException("Backing slot changed during compensation: " + slot);
            int amount = Math.abs(change);
            boolean insert = change < 0;
            if (PlainItemTransactions.move(handler, slot, item, amount, insert, true) != amount ||
                PlainItemTransactions.move(handler, slot, item, amount, insert, false) != amount ||
                !ItemStack.matches(before, handler.getStackInSlot(slot)))
                throw new IllegalStateException("Forge compensation refused by " +
                    handler.getClass().getName() + " at slot " + slot + ", change " + change);
        }
    }

    private final ArrayList<Runnable> applied = new ArrayList<>();

    void apply(IItemHandler handler, int slot, ItemResource item, int count, boolean insert) {
        ItemStack[] before = new ItemStack[handler.getSlots()];
        for (int i = 0; i < before.length; i++) before[i] = handler.getStackInSlot(i).copy();
        int reported;
        var backing = new BackingWrites();
        try (backing) {
            reported = PlainItemTransactions.move(handler, slot, item, count, insert, false);
        } catch (RuntimeException | Error failure) {
            try { record(handler, before, item, count, insert, backing); }
            catch (RuntimeException | Error inspection) { failure.addSuppressed(inspection); }
            throw failure;
        }
        int observed = record(handler, before, item, count, insert, backing);
        if (reported != count || observed != count)
            throw new ConcurrentModificationException("Forge transfer changed at slot " + slot +
                ": expected " + count + ", reported " + reported + ", observed " + observed);
    }

    private int record(IItemHandler handler, ItemStack[] before, ItemResource item, int limit, boolean insert,
                       BackingWrites backing) {
        var privateUndo = new ArrayList<Runnable>();
        int captured = backing.record(item, limit, insert, privateUndo);
        if (captured == limit) {
            applied.addAll(privateUndo);
            return captured;
        }

        // A combined handler can route one operation into both a captured container
        // and an ordinary opaque slot. Unwind the backing mutations first. Public
        // slots already restored by those mutations must not be inverted again.
        int total = 0;
        boolean changedLayout = before.length != handler.getSlots();
        int size = Math.min(before.length, handler.getSlots());
        try {
            for (int i = 0; i < size; i++) {
                var old = before[i];
                var now = handler.getStackInSlot(i);
                if (ItemStack.matches(old, now)) continue;
                int delta = now.getCount() - old.getCount();
                int amount = insert ? delta : -delta;
                if (amount <= 0 || amount > limit - total ||
                    (!old.isEmpty() && !item.matches(old)) || (!now.isEmpty() && !item.matches(now))) {
                    changedLayout = true;
                    continue;
                }
                var change = new Delta(handler, i, item, delta, old, now.copy());
                applied.add(captured == 0 ? change::undo : change::undoRemaining);
                total += amount;
            }
        } finally {
            applied.addAll(privateUndo);
        }
        if (changedLayout)
            throw new IllegalStateException("Forge provider changed unrelated slots or layout: " + handler.getClass().getName());
        return Math.max(captured, total);
    }

    void rollback(Throwable failure) {
        for (var delta : applied.reversed()) {
            try { delta.run(); }
            catch (RuntimeException | Error rollback) {
                if (failure != rollback) failure.addSuppressed(rollback);
            }
        }
        applied.clear();
    }
}
