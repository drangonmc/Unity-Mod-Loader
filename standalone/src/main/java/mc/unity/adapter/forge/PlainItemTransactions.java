package mc.unity.adapter.forge;

import java.util.*;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.*;

/** Simulate ordinary sided handlers on an isolated block entity. Only the root commit touches the world. */
public final class PlainItemTransactions {
    private static final ThreadLocal<LinkedHashMap<BlockEntity, Store>> active = new ThreadLocal<>();
    private record Step(Direction face, LazyOptional<?> token, IItemHandler original, int slot,
                        ItemResource resource, int amount, boolean insert, int moved) {}
    private record Checkpoint(CompoundTag data, BlockEntity shadow, int length) {}
    private static final ThreadLocal<Set<BlockEntity>> probing = new ThreadLocal<>();
    private static final ClassValue<java.util.concurrent.atomic.AtomicBoolean> reported = new ClassValue<>() {
        protected java.util.concurrent.atomic.AtomicBoolean computeValue(Class<?> type) {
            return new java.util.concurrent.atomic.AtomicBoolean();
        }
    };

    private static IItemHandler handler(BlockEntity owner, Direction side) {
        var token = ((ICapabilityProvider) owner).getCapability(ForgeCapabilities.ITEM_HANDLER, side);
        return token == null ? null : token.orElse(null);
    }
    private static boolean same(IItemHandler a, IItemHandler b) {
        if (a == null || b == null || a.getClass() != b.getClass() || a.getSlots() != b.getSlots()) return false;
        for (int i = 0; i < a.getSlots(); i++)
            if (!ItemStack.matches(a.getStackInSlot(i), b.getStackInSlot(i))) return false;
        return true;
    }
    private static int move(IItemHandler slots, Step op, boolean simulate) {
        if (!op.insert && !op.resource.matches(slots.getStackInSlot(op.slot))) return 0;
        ItemStack result = op.insert ? slots.insertItem(op.slot, op.resource.toStack(op.amount), simulate)
                                    : slots.extractItem(op.slot, op.amount, simulate);
        int count = result.getCount();
        if (count < 0 || count > op.amount || !result.isEmpty() && !op.resource.matches(result))
            throw new IllegalStateException("Invalid Forge item transfer result");
        return op.insert ? op.amount - count : count;
    }

    private static final class Store extends SnapshotJournal<Checkpoint> {
        final BlockEntity owner;
        final CompoundTag initial;
        final List<Step> steps = new ArrayList<>();
        final net.minecraft.core.HolderLookup.Provider registries;
        CompoundTag data;
        BlockEntity shadow;

        Store(BlockEntity owner) {
            this.owner = owner;
            registries = owner.getLevel().registryAccess();
            initial = save(owner);
            data = initial;
        }
        CompoundTag save(BlockEntity entity) {
            return entity.saveWithoutMetadata(registries).copy();
        }
        void restore(BlockEntity entity, CompoundTag data) {
            entity.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING,
                registries, data.copy()));
        }
        BlockEntity copy(CompoundTag data) {
            BlockEntity result = owner.getType().create(owner.getBlockPos(), owner.getBlockState());
            if (result == null || result == owner || result.getClass() != owner.getClass() || result.hasLevel()) return null;
            restore(result, data);
            return result;
        }
        protected Checkpoint createSnapshot() { return new Checkpoint(data, shadow, steps.size()); }
        protected void revertToSnapshot(Checkpoint snapshot) {
            steps.subList(snapshot.length, steps.size()).clear();
            data = snapshot.data;
            shadow = snapshot.shadow;
        }
        void validate() {
            if (owner.isRemoved() || owner.getLevel().getBlockEntity(owner.getBlockPos()) != owner ||
                !initial.equals(save(owner))) throw new ConcurrentModificationException("Forge inventory changed before commit");
            for (Step op : steps)
                if (!op.token.isPresent() || !same(handler(owner, op.face), op.original))
                    throw new ConcurrentModificationException("Forge item capability changed before commit");
        }
        void apply() {
            for (Step op : steps)
                if (move(handler(owner, op.face), op, false) != op.moved)
                    throw new IllegalStateException("Forge inventory did not accept the prepared transfer");
            for (Step op : steps)
                if (!same(handler(owner, op.face), handler(shadow, op.face)))
                    throw new IllegalStateException("Forge inventory differs from the prepared result");
        }
    }

    static IItemHandler view(BlockEntity owner, Direction side, IItemHandler original) {
        var stores = active.get();
        var store = stores == null ? null : stores.get(owner);
        if (store == null || store.shadow == null || store.steps.isEmpty()) return original;
        var sided = handler(store.shadow, side);
        return sided != null && sided.getClass() == original.getClass() ? sided : original;
    }

    static int stage(BlockEntity owner, Direction side, LazyOptional<?> token, IItemHandler original, int slot,
                     ItemResource resource, int amount, boolean insert, TransactionContext transaction) {
        if (transaction == null || transaction != Transaction.getCurrentOpenedTransaction())
            throw new IllegalStateException("Expected the current NeoForge transaction");
        var pending = probing.get();
        if (pending == null) {
            pending = Collections.newSetFromMap(new IdentityHashMap<>());
            probing.set(pending);
        }
        if (!pending.add(owner)) return 0;
        try {
            return prepare(owner, side, token, original, slot, resource, amount, insert, transaction);
        } finally {
            pending.remove(owner);
            if (pending.isEmpty()) probing.remove();
        }
    }

    private static int prepare(BlockEntity owner, Direction side, LazyOptional<?> token, IItemHandler original,
                               int slot, ItemResource resource, int amount, boolean insert, TransactionContext tx) {
        var stores = active.get();
        if (stores == null) { stores = new LinkedHashMap<>(); active.set(stores); }
        var store = stores.get(owner);
        BlockEntity candidate;
        CompoundTag after;
        Step step;
        try {
            if (store == null) {
                store = new Store(owner);
                stores.put(owner, store);
            }
            candidate = store.copy(store.data);
            if (candidate == null) return 0;
            var target = handler(candidate, side);
            if (target == null || target == original || target.getClass() != original.getClass()) return 0;
            if (store.steps.isEmpty() && !same(target, original)) return 0;
            var proposal = new Step(side, token, original, slot, resource, amount, insert, 0);
            int preview = move(target, proposal, true);
            if (preview == 0) return 0;
            int moved = move(target, proposal, false);
            after = store.save(candidate);
            var restored = store.copy(after);
            if (moved != preview || store.data.equals(after) || restored == null ||
                !same(target, handler(restored, side))) return 0;
            step = new Step(side, token, original, slot, resource, amount, insert, moved);
        } catch (RuntimeException unavailable) {
            if (reported.get(owner.getClass()).compareAndSet(false, true))
                System.getLogger(PlainItemTransactions.class.getName()).log(System.Logger.Level.WARNING,
                    "Forge inventory cannot be simulated on an isolated " + owner.getClass().getName(), unavailable);
            return 0;
        }
        store.updateSnapshots(tx);
        store.data = after;
        store.shadow = candidate;
        store.steps.add(step);
        return step.moved;
    }

    /** Called after the transaction is marked closing and before any participant discards its undo journal. */
    public static void finish(boolean aborted) {
        var stores = active.get();
        active.remove();
        if (aborted || stores == null) return;
        var touched = new ArrayList<Store>();
        for (var store : stores.values()) if (!store.steps.isEmpty()) store.validate();
        try {
            for (var store : stores.values()) {
                if (store.steps.isEmpty()) continue;
                touched.add(store);
                store.apply();
            }
            for (var store : touched) store.owner.setChanged();
        } catch (RuntimeException | Error failure) {
            for (var store : touched.reversed()) {
                try { store.restore(store.owner, store.initial); store.owner.setChanged(); }
                catch (RuntimeException | Error rollback) { failure.addSuppressed(rollback); }
            }
            throw failure;
        }
    }
}
