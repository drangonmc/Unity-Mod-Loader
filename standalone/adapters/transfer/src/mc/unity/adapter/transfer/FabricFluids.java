package mc.unity.adapter.transfer;
import java.util.*;
import mc.unity.core.SidedFluids;
import net.fabricmc.fabric.api.transfer.v1.fluid.*;
import net.fabricmc.fabric.api.transfer.v1.storage.*;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
public final class FabricFluids implements SidedFluids.Tanks {
    private static final long UNIT = FluidConstants.BUCKET / 1000;
    private final Storage<FluidVariant> storage;
    private final SlottedStorage<FluidVariant> slots;
    private final BlockEntity owner;
    private List<StorageView<FluidVariant>> cached;
    private int lastTick;
    private long version;
    private static final ClassValue<Boolean> VERSIONED = new ClassValue<>() {
        protected Boolean computeValue(Class<?> type) {
            try {
                return type.getMethod("getVersion").getDeclaringClass() != Storage.class;
            } catch (NoSuchMethodException missing) {
                throw new IllegalStateException(missing);
            }
        }
    };
    private FabricFluids(BlockEntity owner, Storage<FluidVariant> storage) {
        this.owner = owner;
        this.storage = storage;
        this.slots = storage instanceof SlottedStorage<FluidVariant> s ? s : null;
    }
    public static SidedFluids.Tanks find(BlockEntity be, Direction face, SidedFluids.Tanks previous) {
        if (be.isRemoved() || !(be.getLevel() instanceof ServerLevel server) || !server.getServer().isSameThread()) return null;
        var storage = FluidStorage.SIDED.find(be.getLevel(), be.getBlockPos(), be.getBlockState(), be, face);
        if (storage == null)
            return null;
        return previous instanceof FabricFluids adapter && adapter.owner == be && adapter.storage == storage
            ? adapter
            : new FabricFluids(be, storage);
    }
    private List<StorageView<FluidVariant>> views() {
        if (!(owner.getLevel() instanceof ServerLevel server) || owner.isRemoved() ||
            !server.getServer().isSameThread()) return List.of();
        boolean reusable = Transaction.getCurrentUnsafe()==null && VERSIONED.get(storage.getClass());
        long currentVersion = reusable ? storage.getVersion() : 0;
        int tick = server.getServer().getTickCount();
        if (reusable && cached!=null && tick==lastTick && version==currentVersion) return cached;
        var result = new ArrayList<StorageView<FluidVariant>>();
        storage.forEach(result::add);
        cached = reusable ? result : null;
        lastTick=tick;
        version=currentVersion;
        return result;
    }
    public int size() { return slots == null ? views().size() : slots.getSlotCount(); }
    private StorageView<FluidVariant> view(int i) {
        if (i < 0)
            return null;
        if (slots != null)
            return i < slots.getSlotCount() ? slots.getSlot(i) : null;
        var list = views();
        return i < list.size() ? list.get(i) : null;
    }
    public int capacity(int i) {
        var v = view(i);
        return v == null ? 0 : toMb(v.getCapacity());
    }
    public int amount(int i) {
        var v = view(i);
        return v == null ? 0 : toMb(v.getAmount());
    }
    private static int toMb(long amount) { return (int)Math.min(Integer.MAX_VALUE, amount / UNIT); }
    public SidedFluids.Variant variant(int i) {
        var view = view(i);
        if (view == null)
            return null;
        var v = view.getResource();
        if (v.isBlank())
            return null;
        return SidedFluids.Variant.of(v.getFluid(), v.getComponentsPatch());
    }
    private static FluidVariant fabric(SidedFluids.Variant v) {
        return FluidVariant.of(v.fluid(),v.patch());
    }
    public boolean accepts(int i, SidedFluids.Variant v) {
        var tank = view(i);
        if (tank == null || v==null || v.fluid()==Fluids.EMPTY || !storage.supportsInsertion())
            return false;
        var variant = fabric(v);
        if (!tank.isResourceBlank()) {
            if (!tank.getResource().equals(variant)) return false;
            if (tank.getCapacity()>0 && tank.getAmount()>=tank.getCapacity()) return true;
        }
        try (var tx = Transaction.openNested(Transaction.getCurrentUnsafe())) {
            if (tank instanceof Storage<?> indexed) {
                @SuppressWarnings("unchecked") var target = (Storage<FluidVariant>)indexed;
                return target.insert(variant, UNIT, tx) > 0;
            }
            long before = tank.getAmount();
            return storage.insert(variant, UNIT, tx) > 0 && tank.getAmount() > before &&
                tank.getResource().equals(variant);
        }
    }
    public int move(SidedFluids.Variant v, int max, boolean insert, boolean simulate) {
        if (max <= 0 || v == null || v.fluid() == Fluids.EMPTY)
            return 0;
        cached = null;
        var variant = fabric(v);
        long requested = UNIT * max;
        try (var tx = Transaction.openNested(Transaction.getCurrentUnsafe())) {
            long moved = move(variant, requested, insert, tx);
            if (moved < 0 || moved > requested)
                throw new IllegalStateException("Invalid Fabric fluid transfer amount " + moved);
            int whole = toMb(moved);
            if (simulate || whole == 0)
                return whole;
            if (moved % UNIT == 0) {
                tx.commit();
                return whole;
            }
        }
        // Roll back the fractional result, then commit only a whole number of millibuckets.
        try (var tx = Transaction.openNested(Transaction.getCurrentUnsafe())) {
            long available;
            try (var probe = tx.openNested()) {
                available = move(variant, requested, insert, probe);
            }
            long whole = available - available % UNIT;
            if (whole <= 0 || whole > requested || move(variant, whole, insert, tx) != whole)
                return 0;
            tx.commit();
            return toMb(whole);
        }
    }
    private long move(FluidVariant variant, long n, boolean insert, Transaction tx) {
        return insert ? storage.insert(variant, n, tx) : storage.extract(variant, n, tx);
    }
}
