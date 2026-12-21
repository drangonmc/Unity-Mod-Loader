package mc.unity.adapter.forge;

import java.util.ArrayList;
import java.util.ConcurrentModificationException;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;

/**
 * A public automation view can be read-only in the direction needed for undo.
 * During a real Forge write, enlist the actual backing slot at the mutation site.
 * No handler fields are inspected and no permission is granted to the public view.
 */
public final class BackingWrites implements AutoCloseable {
    private static final ThreadLocal<BackingWrites> active = new ThreadLocal<>();
    private final ArrayList<Slot> slots = new ArrayList<>();
    private final BackingWrites previous;

    BackingWrites() {
        previous = active.get();
        active.set(this);
    }

    @Override public void close() {
        if (previous == null) active.remove();
        else active.set(previous);
    }

    public static void before(ItemStackHandler store, int index) {
        var scope = active.get();
        if (scope != null) scope.enlist(store, index);
    }

    public static void before(Container store, int index) {
        var scope = active.get();
        if (scope != null) scope.enlist(store, index);
    }

    private void enlist(Object owner, int index) {
        for (var slot : slots) if (slot.owner == owner && slot.index == index) return;
        slots.add(new Slot(owner, index));
    }

    static final class Slot {
        final Object owner;
        final int index;
        final ItemStack before;
        final ItemStack original;
        ItemStack after;

        Slot(Object owner, int index) {
            this.owner = owner;
            this.index = index;
            original = read();
            before = original.copy();
        }

        private ItemStack read() {
            if (owner instanceof ItemStackHandler handler) return handler.getStackInSlot(index);
            return ((Container)owner).getItem(index);
        }

        void restore() {
            if (ItemStack.matches(before, read())) return;
            if (!ItemStack.matches(after, read()))
                throw new ConcurrentModificationException("Backing inventory changed before rollback at " + index);
            if (owner instanceof ItemStackHandler handler) {
                handler.setStackInSlot(index, before.copy());
            } else {
                var container = (Container)owner;
                container.setItem(index, before.copy());
                container.setChanged();
            }
            if (!ItemStack.matches(before, read()))
                throw new IllegalStateException("Backing inventory rejected restoration at " + index);
        }
    }

    record Captured(long amount, boolean unexpected) {
        boolean accountsFor(long visible, int reported) {
            return Math.max(amount, visible) == reported || amount + visible == reported;
        }
    }

    Captured record(ItemResource resource, boolean insert, ArrayList<Runnable> undo) {
        long amount = 0;
        boolean unexpected = false;
        var seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<ItemStack,Boolean>());
        for (var slot : slots) {
            var before=slot.before;
            var after=slot.read();
            if (ItemStack.matches(before,after)) continue;
            slot.after=after.copy();
            undo.add(slot::restore);
            // Two wrappers can access the same NonNullList. Empty stacks are shared
            // singletons, so identify a physical change by its non-empty endpoint.
            if (!seen.add(after.isEmpty() ? slot.original : after)) continue;
            int delta = insert ? after.getCount()-before.getCount() : before.getCount()-after.getCount();
            if (delta<=0 || !before.isEmpty() && !resource.matches(before) ||
                    !after.isEmpty() && !resource.matches(after)) unexpected=true;
            else amount+=delta;
        }
        return new Captured(amount,unexpected);
    }
}
