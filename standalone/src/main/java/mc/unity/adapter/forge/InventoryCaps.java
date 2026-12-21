package mc.unity.adapter.forge;

import java.util.*;
import mc.unity.core.SidedItems;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;

public final class InventoryCaps {
    public interface Owner extends AttachedCapabilities.Owner {
        InventoryCaps unity$items();
        default<T> LazyOptional<T> getCapability(Capability<T> type, Direction side) {
            var attached=AttachedCapabilities.find(this,type,side);
            if(attached.isPresent())return attached;
            if (!valid((BlockEntity)this))
                return LazyOptional.empty();
            return unity$items().get((BlockEntity)this, side, type);
        }
    }
    private volatile boolean live = true;
    private volatile long generation;
    private net.neoforged.neoforge.capabilities.ICapabilityInvalidationListener invalidation;
    private boolean current(long captured) { return live && generation==captured; }
    private record Side(Direction face, Capability<?> capability) {}
    private final Map<Side, LazyOptional<?>> handles = new HashMap<>();
    private <T> LazyOptional<T> get(BlockEntity be, Direction face, Capability<T> capability) {
        if (!live) return LazyOptional.empty();
        if (invalidation==null) {
            invalidation=()->{
                if (!live) return false;
                refresh();
                return live;
            };
            mc.unity.adapter.neoforge.CapabilityChanges.listen((ServerLevel)be.getLevel(),be.getBlockPos(),invalidation);
        }
        long captured=generation;
        var key = new Side(face, capability);
        var previous = handles.get(key);
        if (previous != null && previous.isPresent())
            return previous.cast();
        LazyOptional<?> result;
        if (capability == ForgeCapabilities.ITEM_HANDLER) {
            var neo=ItemTransfers.fromNeo(be,face,()->current(captured));
            if(neo!=null) result=LazyOptional.of(()->neo);
            else if(SidedItems.find(be,face)!=null)result=LazyOptional.of(()->new Handler(be,face,this,captured));
            else return LazyOptional.empty();
        }
        else if (capability == ForgeCapabilities.ENERGY && ResourceCaps.energy(be, face) != null)
            result = LazyOptional.of(()
                                         -> new ResourceCaps.Energy(
                                             () -> current(captured) && valid(be) ? ResourceCaps.energy(be, face) : null));
        else if (capability == ForgeCapabilities.FLUID_HANDLER) {
            var lookup = mc.unity.core.SidedFluids.lookup(be, face);
            if (lookup.get() == null)
                return LazyOptional.empty();
            result =
                LazyOptional.of(() -> new ResourceCaps.Fluids(() -> current(captured) && valid(be) ? lookup.get() : null));
        } else
            return LazyOptional.empty();
        if (!current(captured)) {
            result.invalidate();
            return LazyOptional.empty();
        }
        handles.put(key, result);
        return result.cast();
    }
    private static boolean valid(BlockEntity be) {
        return !be.isRemoved() && be.getLevel() instanceof ServerLevel level &&
            level.getServer().isSameThread();
    }
    public void invalidate() {
        live = false;
        refresh();
    }
    private void refresh() {
        generation++;
        var old = List.copyOf(handles.values());
        handles.clear();
        for (var cap : old)
            cap.invalidate();
    }
    static boolean synthesized(IItemHandler handler){return handler instanceof Handler;}
    private record Handler(BlockEntity be, Direction face, InventoryCaps owner,long captured) implements IItemHandler {
        private SidedItems.Slots slots() { return owner.current(captured) ? SidedItems.find(be, face) : null; }
        public int getSlots() {
            var s = slots();
            return s == null ? 0 : s.size();
        }
        public int getSlotLimit(int i) {
            var s = slots();
            return s == null ? 0 : s.limit(i);
        }
        public boolean isItemValid(int i, ItemStack input) {
            var s = slots();
            return s != null && s.accepts(i, input);
        }
        public ItemStack getStackInSlot(int i) {
            var s = slots();
            return s == null ? ItemStack.EMPTY : s.stack(i);
        }
        public ItemStack insertItem(int i, ItemStack input, boolean simulate) {
            var s = slots();
            if (s == null || input.isEmpty())
                return input;
            int used = s.insert(i, input, simulate);
            return used == 0 ? input : input.copyWithCount(input.getCount() - used);
        }
        public ItemStack extractItem(int i, int amount, boolean simulate) {
            var s = slots();
            return s == null ? ItemStack.EMPTY : s.extract(i, amount, simulate);
        }
    }
}
