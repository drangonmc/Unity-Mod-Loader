import com.google.gson.Gson;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.*;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import net.minecraftforge.fluids.capability.wrappers.FluidBlockWrapper;
import net.minecraftforge.fluids.capability.wrappers.FluidBucketWrapper;
import net.minecraftforge.items.ItemStackHandler;
import static net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.*;

/** Exercise the common block adapter and the container fallback without starting a game world. */
public final class ForgeApiContainers {
    private static final Map<String, Object> results = new TreeMap<>();

    private static void check(String name, Object actual, Object expected) {
        if (!expected.equals(actual)) throw new AssertionError(name + ": " + actual + " != " + expected);
        if (results.put(name, actual) != null) throw new AssertionError(name);
    }

    private static final class Reservoir implements IFluidBlock {
        private int amount = 375;
        public Fluid getFluid() { return Fluids.WATER; }
        public int place(Level world, BlockPos pos, FluidStack stack, FluidAction action) {
            if (stack.getFluid() != getFluid()) return 0;
            int accepted = Math.min(750 - amount, stack.getAmount());
            if (action.execute()) amount += accepted;
            return accepted;
        }
        public FluidStack drain(Level world, BlockPos pos, FluidAction action) {
            var result = new FluidStack(getFluid(), amount);
            if (action.execute()) amount = 0;
            return result;
        }
        public boolean canDrain(Level world, BlockPos pos) { return amount > 0; }
        public float getFilledPercentage(Level world, BlockPos pos) { return amount / 750f; }
    }

    private static void block() {
        var block = new Reservoir();
        var adapter = new FluidBlockWrapper(block, null, BlockPos.ZERO);
        var water = new FluidStack(Fluids.WATER, 1000);
        var lava = new FluidStack(Fluids.LAVA, 1000);
        check("block.size", adapter.getTanks(), 1);
        check("block.content", adapter.getFluidInTank(0).getAmount(), 375);
        check("block.capacity", adapter.getTankCapacity(0), 750);
        check("block.outside", adapter.getFluidInTank(1).isEmpty(), true);
        check("block.accept", adapter.isFluidValid(0, water), true);
        check("block.refuse", adapter.isFluidValid(0, lava), false);
        check("block.previewFill", adapter.fill(water, SIMULATE), 375);
        check("block.afterPreview", block.amount, 375);
        check("block.fill", adapter.fill(water, EXECUTE), 375);
        check("block.afterFill", block.amount, 750);
        check("block.full", adapter.fill(water, EXECUTE), 0);
        check("block.wrongDrain", adapter.drain(lava, EXECUTE).isEmpty(), true);
        check("block.insufficient", adapter.drain(749, EXECUTE).isEmpty(), true);
        check("block.previewDrain", adapter.drain(water, SIMULATE).getAmount(), 750);
        check("block.drain", adapter.drain(900, EXECUTE).getAmount(), 750);
        check("block.afterDrain", block.amount, 0);
        check("block.repeatDrain", adapter.drain(water, EXECUTE).isEmpty(), true);
    }

    private static void bind(Item item, int capacity) {
        var holder = item.builtInRegistryHolder();
        if (!holder.areComponentsBound())
            holder.bindComponents(DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, capacity).build());
    }

    private static void buckets() {
        bind(Items.BUCKET, 16);
        bind(Items.WATER_BUCKET, 1);
        bind(Items.LAVA_BUCKET, 1);
        bind(Items.APPLE, 64);
        var empty = new ItemStack(Items.BUCKET);
        var water = new FluidStack(Fluids.WATER, 1000);
        var lava = new FluidStack(Fluids.LAVA, 1000);
        var handler = new FluidBucketWrapper(empty);
        check("bucket.capacity", handler.getTankCapacity(0), 1000);
        check("bucket.refuseShort", handler.fill(new FluidStack(Fluids.WATER, 999), EXECUTE), 0);
        check("bucket.preview", handler.fill(water, SIMULATE), 1000);
        check("bucket.afterPreview", handler.getContainer().is(Items.BUCKET), true);
        check("bucket.fill", handler.fill(water, EXECUTE), 1000);
        check("bucket.original", empty.is(Items.BUCKET), true);
        check("bucket.water", handler.getContainer().is(Items.WATER_BUCKET), true);
        check("bucket.occupied", handler.fill(lava, EXECUTE), 0);
        check("bucket.wrongFluid", handler.drain(lava, EXECUTE).isEmpty(), true);
        check("bucket.refuseSplit", handler.drain(999, EXECUTE).isEmpty(), true);
        check("bucket.drainPreview", handler.drain(water, SIMULATE).getAmount(), 1000);
        check("bucket.drain", handler.drain(1000, EXECUTE).getAmount(), 1000);
        check("bucket.emptied", handler.getContainer().is(Items.BUCKET), true);
        check("bucket.lava", handler.fill(lava, EXECUTE), 1000);
        check("lookup.lava", FluidUtil.getFluidContained(handler.getContainer()).orElseThrow().isFluidEqual(lava), true);
        check("lookup.empty", FluidUtil.getFluidContained(empty).isEmpty(), true);
        check("lookup.item", FluidUtil.getFluidHandler(new ItemStack(Items.APPLE)).isPresent(), false);
        var stacked = new ItemStack(Items.BUCKET, 3);
        check("stack.guard", new FluidBucketWrapper(stacked).fill(water, EXECUTE), 0);
        var rejecting = new ItemStackHandler(1) {
            @Override public ItemStack insertItem(int index, ItemStack stack, boolean simulate) {
                return simulate ? ItemStack.EMPTY : stack;
            }
        };
        var recovery = new FluidTank(2000);
        recovery.fill(water, EXECUTE);
        check("rollback.fill.refused", FluidUtil.tryFillContainerAndStow(stacked, recovery, rejecting, 1000, null, true).isSuccess(), false);
        check("rollback.fill.source", recovery.getFluid().isFluidStackIdentical(water), true);
        check("rollback.fill.containerCount", stacked.getCount(), 3);
        var filledStack = new ItemStack(Items.WATER_BUCKET, 2);
        check("rollback.drain.refused", FluidUtil.tryEmptyContainerAndStow(filledStack, recovery, rejecting, 1000, null, true).isSuccess(), false);
        check("rollback.drain.destination", recovery.getFluid().isFluidStackIdentical(water), true);
        check("rollback.drain.containerCount", filledStack.getCount(), 2);
        check("rollback.noItem", rejecting.getStackInSlot(0).isEmpty(), true);
        var tank = new FluidTank(2000);
        tank.fill(water, EXECUTE);
        var dest = new ItemStackHandler(1);
        dest.setStackInSlot(0, new ItemStack(Items.APPLE));
        check("stow.blocked", FluidUtil.tryFillContainerAndStow(stacked, tank, dest, 1000, null, true).isSuccess(), false);
        check("stow.unchangedTank", tank.getFluidAmount(), 1000);
        dest.setStackInSlot(0, ItemStack.EMPTY);
        var simulated = FluidUtil.tryFillContainerAndStow(stacked, tank, dest, 1000, null, false);
        check("stow.simulatedRemainder", simulated.getResult().getCount(), 2);
        check("stow.simulatedSlot", dest.getStackInSlot(0).isEmpty(), true);
        check("stow.simulatedTank", tank.getFluidAmount(), 1000);
        var transfer = FluidUtil.tryFillContainerAndStow(stacked, tank, dest, 1000, null, true);
        check("stow.remaining", transfer.getResult().getCount(), 2);
        check("stow.received", dest.getStackInSlot(0).is(Items.WATER_BUCKET), true);
        check("stow.source", stacked.getCount(), 3);
        check("stow.tank", tank.getFluidAmount(), 0);
        check("empty.cantSplit", FluidUtil.tryEmptyContainer(dest.getStackInSlot(0), new FluidTank(700), 1000, null, false).isSuccess(), false);
        var returned = FluidUtil.tryEmptyContainerAndStow(dest.getStackInSlot(0), tank, dest, 1000, null, true);
        check("empty.container", returned.getResult().is(Items.BUCKET), true);
        check("empty.tank", tank.getFluidAmount(), 1000);
        check("empty.conservation", tank.getFluid().isFluidStackIdentical(water), true);
    }

    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if ("blocks".equals(args[0])) block();
        else if ("buckets".equals(args[0])) buckets();
        else throw new IllegalArgumentException(args[0]);
        Files.writeString(Path.of(args[1]), new Gson().toJson(results));
    }
}
