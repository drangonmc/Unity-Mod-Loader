package qa.review69;

import com.google.gson.Gson;
import com.mojang.serialization.Codec;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.util.*;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.*;
import net.neoforged.neoforge.items.*;
import net.neoforged.neoforge.items.wrapper.*;
import net.neoforged.neoforge.transfer.*;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.resource.ResourceStack;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.joml.Vector3f;

/** Run identical SDK-compiled bytecode twice against the pinned upstream API and Unity. */
@SuppressWarnings("removal")
public final class NeoApiCases {
    private static final Map<String, Object> results = new TreeMap<>();
    private static void check(String key, Object observed, Object expected) {
        if (!Objects.equals(observed, expected)) throw new AssertionError(key + " " + observed + " expected " + expected);
        if (results.put(key, observed) != null) throw new AssertionError(key);
    }
    private static ItemStack stack(int count) { return new ItemStack(Items.APPLE, count); }

    private static final class Sided extends SimpleContainer implements WorldlyContainer {
        Sided() { super(4); }
        public int[] getSlotsForFace(Direction side) { return new int[]{3, 1}; }
        public boolean canPlaceItemThroughFace(int slot, ItemStack item, Direction side) { return slot == 1; }
        public boolean canTakeItemThroughFace(int slot, ItemStack item, Direction side) { return side == Direction.DOWN; }
    }

    private static void wrappers() {
        var first = new ItemStackHandler(2);
        var second = new ItemStackHandler(3);
        var combined = new CombinedInvWrapper(first, new RangedWrapper(second, 1, 3));
        check("combined.size", combined.getSlots(), 4);
        combined.setStackInSlot(2, stack(57));
        check("combined.offset", second.getStackInSlot(1).getCount(), 57);
        check("combined.preview", combined.insertItem(2, stack(64), true).getCount(), 57);
        check("combined.unchanged", second.getStackInSlot(1).getCount(), 57);
        check("combined.remainder", combined.insertItem(2, stack(64), false).getCount(), 57);
        check("combined.extract", combined.extractItem(2, 32, false).getCount(), 32);
        check("combined.left", second.getStackInSlot(1).getCount(), 32);
        var views = new ForwardingItemHandler(() -> combined);
        check("stacking.remainder", ItemHandlerHelper.insertItemStacked(views, stack(64), false).getCount(), 0);
        check("stacking.existingFirst", second.getStackInSlot(1).getCount(), 64);
        check("stacking.next", first.getStackInSlot(0).getCount(), 32);
        check("recipe.view", new RecipeWrapper(views).getItem(0).getCount(), 32);
        var slot = new SlotItemHandler(combined, 2, 1, 2);
        check("slot.sameOwner", slot.isSameInventory(new SlotItemHandler(combined, 0, 4, 1)), true);
        check("slot.otherOwner", slot.isSameInventory(new SlotItemHandler(first, 0, 4, 1)), false);
        check("slot.remove", slot.remove(12).getCount(), 12);
        check("slot.copy", new ItemHandlerCopySlot(combined, 2, 1, 2).getItem().getCount(), 52);
        var raw = new Sided();
        var top = new SidedInvWrapper(raw, Direction.UP);
        var bottom = new SidedInvWrapper(raw, Direction.DOWN);
        check("sided.size", top.getSlots(), 2);
        check("sided.refused", top.insertItem(0, stack(5), false).getCount(), 5);
        check("sided.accepted", top.insertItem(1, stack(5), false).getCount(), 0);
        check("sided.mapped", new InvWrapper(raw).getStackInSlot(1).getCount(), 5);
        check("sided.blockedExtraction", top.extractItem(1, 5, false).getCount(), 0);
        check("sided.preview", bottom.extractItem(1, 3, true).getCount(), 3);
        check("sided.extract", bottom.extractItem(1, 3, false).getCount(), 3);
        check("sided.remaining", raw.getItem(1).getCount(), 2);
    }

    private enum Unit implements Resource {
        EMPTY, IRON, GOLD;
        public boolean isEmpty() { return this == EMPTY; }
    }
    private static final class Store extends ResourceStacksResourceHandler<Unit> {
        int changes;
        Store() { super(2, Unit.EMPTY, Codec.INT.xmap(n -> new ResourceStack<>(n == 0 ? Unit.EMPTY : Unit.IRON, n), ResourceStack::amount)); }
        protected int getCapacity(int index, Unit resource) { return index == 0 ? 7 : 64; }
        protected void onContentsChanged(int index, ResourceStack<Unit> old) { changes++; }
    }
    private static void transactions() {
        var store = new Store();
        var source = new InfiniteResourceHandler<>(Unit.IRON);
        check("infinite.offered", source.getAmountAsLong(0), Long.MAX_VALUE);
        check("infinite.filter", source.isValid(0, Unit.GOLD), false);
        try (var root = Transaction.openRoot()) {
            check("transfer.splice", ResourceHandlerUtil.move(source, store, r -> true, 64, root), 64);
            check("transfer.first", store.getAmountAsInt(0), 7);
            check("transfer.second", store.getAmountAsInt(1), 57);
            try (var child = Transaction.open(root)) {
                check("transfer.child", store.extract(1, Unit.IRON, 8, child), 8);
                child.commit();
            }
            check("transfer.childCommit", store.getAmountAsInt(1), 49);
        }
        check("transfer.rootRollback", store.getAmountAsInt(0) + store.getAmountAsInt(1), 0);
        check("transfer.noNotifications", store.changes, 0);
        try (var root = Transaction.openRoot()) {
            check("transfer.capacity", store.insert(Unit.GOLD, 100, root), 71);
            try (var inner = Transaction.open(root)) {
                check("transfer.inner", store.extract(Unit.GOLD, 22, inner), 22);
            }
            check("transfer.innerRollback", store.getAmountAsInt(0) + store.getAmountAsInt(1), 71);
            root.commit();
        }
        check("transfer.commits", store.changes, 2);
    }

    private static void fluids() {
        var water = new FluidStack(Fluids.WATER, 700);
        var lava = new FluidStack(Fluids.LAVA, 1000);
        var tank = new FluidTank(1000, resource -> resource.getFluid() == Fluids.WATER);
        check("tank.reject", tank.fill(lava, FluidAction.EXECUTE), 0);
        check("tank.preview", tank.fill(water, FluidAction.SIMULATE), 700);
        check("tank.empty", tank.getFluidAmount(), 0);
        check("tank.fill", tank.fill(water, FluidAction.EXECUTE), 700);
        check("tank.partial", tank.fill(water, FluidAction.EXECUTE), 300);
        var saved = SimpleFluidContent.copyOf(tank.getFluid());
        check("tank.drainPreview", tank.drain(200, FluidAction.SIMULATE).getAmount(), 200);
        check("tank.drain", tank.drain(800, FluidAction.EXECUTE).getAmount(), 800);
        check("tank.retained", tank.getFluidAmount(), 200);
        check("tank.componentCopy", saved.getAmount(), 1000);
        check("tank.void", VoidFluidHandler.INSTANCE.fill(lava, FluidAction.EXECUTE), 1000);
        check("tank.blocked", EmptyFluidHandler.INSTANCE.fill(lava, FluidAction.EXECUTE), 0);
        var set = FluidStackLinkedSet.createTypeAndComponentsSet();
        set.add(water);set.add(water.copyWithAmount(90));set.add(lava);
        check("tank.componentKey", set.size(), 2);
    }
    private static void utilities() {
        var counter = new AtomicInteger();
        var cached = MemoizedFunction.<Integer,Integer>of(i -> counter.incrementAndGet());
        cached.apply(5);cached.apply(5);
        check("memoize.hits", counter.get(), 1);
        cached.clear();
        check("memoize.clear", cached.apply(5), 2);
        var joined = new BlockRelocability.Multiblock(Set.of(BlockPos.ZERO, BlockPos.ZERO.above()));
        check("relocation.partial", joined.isRelocatable(Set.of(BlockPos.ZERO)), false);
        check("relocation.complete", joined.isRelocatable(joined.requiredPositions()), true);
        check("transform.lerp", TransformationHelper.lerp(new Vector3f(), new Vector3f(2, 4, 8), .5f).z, 4f);
        var sorted = new SortedProperties();
        sorted.put("z", "last"); sorted.put("a", "first");
        check("properties.sorted", List.copyOf(sorted.keySet()), List.of("a", "z"));
        var table = new TextTable(List.of(TextTable.column("Amount")));
        table.add(17);
        check("table.recorded", table.build("\n").contains("17"), true);
        table.clear();
        check("table.cleared", table.build("\n").contains("17"), false);
    }
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        // A server normally binds component maps during datapack load. This standalone fixture
        // only needs a stack size for apples and the two empty built-in fluid maps.
        var apple = Items.APPLE.builtInRegistryHolder();
        if (!apple.areComponentsBound()) apple.bindComponents(DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, 64).build());
        for (var fluid : List.of(Fluids.WATER, Fluids.LAVA)) {
            var holder = fluid.builtInRegistryHolder();
            if (!holder.areComponentsBound()) holder.bindComponents(DataComponentMap.EMPTY);
        }
        wrappers();
        transactions();
        fluids();
        utilities();
        Files.writeString(Path.of(args[0]), new Gson().toJson(results));
    }
}
