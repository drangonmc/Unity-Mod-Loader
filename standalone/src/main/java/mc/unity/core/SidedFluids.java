package mc.unity.core;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.block.entity.BlockEntity;
public final class SidedFluids {
    /** Split CUSTOM_DATA for legacy Forge tag mutation and preserve every other addition/removal. */
    public record Variant(Fluid fluid, CompoundTag tag, DataComponentPatch extra) {
        public Variant(Fluid fluid, CompoundTag tag) { this(fluid, tag, DataComponentPatch.EMPTY); }
        public static Variant of(Fluid fluid, DataComponentPatch patch) {
            var custom=patch.split().added().get(DataComponents.CUSTOM_DATA);
            if(custom==null)return new Variant(fluid,null,patch);
            return new Variant(fluid,custom.copyTag(),patch.forget(key->key==DataComponents.CUSTOM_DATA));
        }
        public DataComponentPatch patch() {
            if(tag==null)return extra;
            var diff=extra.split();
            var result=DataComponentPatch.builder().set(diff.added());
            diff.removed().forEach(result::remove);
            return result.set(DataComponents.CUSTOM_DATA,CustomData.of(tag)).build();
        }
    }
    public interface Tanks {
        int size();
        Variant variant(int tank);
        int amount(int tank);
        int capacity(int tank);
        boolean accepts(int tank, Variant resource);
        int move(Variant resource, int millibuckets, boolean insert, boolean simulate);
    }
    public interface Provider {
        Tanks find(BlockEntity entity, Direction side);
        default Tanks find(BlockEntity entity, Direction side, Tanks previous) { return find(entity, side); }
    }
    @FunctionalInterface
    public interface ReusableProvider extends Provider {
        Tanks find(BlockEntity entity, Direction side, Tanks previous);
        default Tanks find(BlockEntity entity, Direction side) { return find(entity, side, null); }
    }
    private static Provider provider;
    public static void bind(Provider p) { provider = p; }
    public static Tanks find(BlockEntity e, Direction side) { return find(e, side, null); }
    private static Tanks find(BlockEntity e, Direction side, Tanks previous) {
        if (e.isRemoved() || !(e.getLevel() instanceof net.minecraft.server.level.ServerLevel world) ||
            !world.getServer().isSameThread())
            return null;
        return provider == null ? null : provider.find(e, side, previous);
    }
    public static java.util.function.Supplier<Tanks> lookup(BlockEntity e, Direction side) {
        return new java.util.function.Supplier<>() {
            private Tanks previous;
            public Tanks get() { return previous = find(e, side, previous); }
        };
    }
}
