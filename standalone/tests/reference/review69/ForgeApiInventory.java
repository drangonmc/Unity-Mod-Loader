import com.google.gson.Gson;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.items.*;
import net.minecraftforge.items.wrapper.*;

/** Compile once against the unmodified public SDK, then compare the exact same consumer on both classpaths. */
public final class ForgeApiInventory {
    private static final Map<String, Object> observations = new TreeMap<>();

    private static final class TwoFaces extends SimpleContainer implements WorldlyContainer {
        int changes;
        TwoFaces() { super(5); }
        @Override public int[] getSlotsForFace(Direction side) {
            return side == Direction.EAST ? new int[]{3, 1} : new int[]{1, 4};
        }
        @Override public boolean canPlaceItem(int slot, ItemStack item) { return slot != 4; }
        @Override public boolean canPlaceItemThroughFace(int slot, ItemStack item, Direction side) {
            return slot == 3 && side == Direction.EAST;
        }
        @Override public boolean canTakeItemThroughFace(int slot, ItemStack item, Direction side) {
            return slot == 1 && side == Direction.WEST;
        }
        @Override public void setChanged() { changes++; }
    }

    private static void check(String key, Object actual, Object expected) {
        if (!actual.equals(expected)) throw new AssertionError(key + " got " + actual + ", expected " + expected);
        if (observations.put(key, actual) != null) throw new AssertionError("Duplicate case " + key);
    }

    private static ItemStack apples(int count) { return new ItemStack(Items.APPLE, count); }

    private static void combined() {
        var left = new ItemStackHandler(2);
        var right = new ItemStackHandler(3);
        var range = new RangedWrapper(right, 1, 3);
        var joined = new CombinedInvWrapper(left, (IItemHandlerModifiable) EmptyHandler.INSTANCE, range);
        check("combined.size", joined.getSlots(), 4);
        check("combined.invalid", joined.getStackInSlot(-1).isEmpty(), true);
        check("combined.limit", joined.getSlotLimit(4), 0);
        check("combined.overflow", joined.insertItem(99, apples(9), false).getCount(), 9);
        check("range.size", range.getSlots(), 2);
        check("range.exclusive", range.isItemValid(2, apples(2)), false);
        joined.setStackInSlot(2, apples(57));
        check("range.offset", right.getStackInSlot(1).getCount(), 57);
        check("range.guard", right.getStackInSlot(0).isEmpty(), true);
        var input = apples(64);
        check("combined.simulatedRemainder", joined.insertItem(2, input, true).getCount(), 57);
        check("combined.simulation", right.getStackInSlot(1).getCount(), 57);
        check("combined.remainder", joined.insertItem(2, input, false).getCount(), 57);
        check("combined.inputOwnedByCaller", input.getCount(), 64);
        check("combined.peek", joined.extractItem(2, 50, true).getCount(), 50);
        check("combined.peekUnchanged", right.getStackInSlot(1).getCount(), 64);
        check("combined.extract", joined.extractItem(2, 7, false).getCount(), 7);
        check("combined.backing", right.getStackInSlot(1).getCount(), 57);
        check("stacked.result", ItemHandlerHelper.insertItemStacked(joined, apples(16), false).isEmpty(), true);
        check("stacked.merge", right.getStackInSlot(1).getCount(), 64);
        check("stacked.next", left.getStackInSlot(0).getCount(), 9);
        check("stacked.redstone", ItemHandlerHelper.calcRedstoneFromInventory(joined), 4);
        var recipe = new RecipeWrapper(joined);
        check("recipe.size", recipe.getContainerSize(), 4);
        check("recipe.pop", recipe.removeItem(0, 4).getCount(), 4);
        check("recipe.split", left.getStackInSlot(0).getCount(), 5);
        check("recipe.noUpdate", recipe.removeItemNoUpdate(2).getCount(), 64);
        check("recipe.removed", right.getStackInSlot(1).isEmpty(), true);
        recipe.clearContent();
        check("recipe.cleared", recipe.isEmpty(), true);
        check("empty.accepts", EmptyHandler.INSTANCE.isItemValid(0, input), false);
        check("empty.extract", EmptyHandler.INSTANCE.extractItem(0, 1, false).isEmpty(), true);
    }

    private static void sided() {
        var inv = new TwoFaces();
        var values = SidedInvWrapper.create(inv, Direction.EAST, Direction.WEST);
        var east = values[0].resolve().orElseThrow();
        var west = values[1].resolve().orElseThrow();
        check("side.same", east.equals(new SidedInvWrapper(inv, Direction.EAST)), true);
        check("side.different", east.equals(west), false);
        check("side.size", east.getSlots(), 2);
        check("side.remapping", SidedInvWrapper.getSlot(inv, 0, Direction.EAST), 3);
        check("side.hole", SidedInvWrapper.getSlot(inv, 2, Direction.EAST), -1);
        check("side.denied", east.insertItem(1, apples(8), false).getCount(), 8);
        check("side.westInvalid", west.isItemValid(1, apples(1)), false);
        check("side.simulation", east.insertItem(0, apples(40), true).getCount(), 0);
        check("side.changes", inv.changes, 0);
        check("side.insert", east.insertItem(0, apples(57), false).getCount(), 0);
        check("side.remainder", east.insertItem(0, apples(32), false).getCount(), 25);
        check("side.actual", inv.getItem(3).getCount(), 64);
        check("side.denyExtract", east.extractItem(0, 1, false).isEmpty(), true);
        east.setStackInSlot(1, apples(29));
        check("side.crossFace", west.getStackInSlot(0).getCount(), 29);
        check("side.peek", west.extractItem(0, 32, true).getCount(), 29);
        check("side.take", west.extractItem(0, 13, false).getCount(), 13);
        check("side.underlying", inv.getItem(1).getCount(), 16);
        check("side.dirty", inv.changes > 0, true);
        var normal = new InvWrapper(inv);
        check("ordinary.same", normal.equals(new InvWrapper(inv)), true);
        check("ordinary.faces", normal.getSlots(), 5);
        check("ordinary.denySlot", normal.insertItem(4, apples(2), false).getCount(), 2);
        var named = apples(3);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Keep separate"));
        check("ordinary.distinctComponents", normal.insertItem(1, named, false).getCount(), 3);
        check("ordinary.simulate", normal.insertItem(1, apples(60), true).getCount(), 12);
        check("ordinary.noWrite", inv.getItem(1).getCount(), 16);
        check("ordinary.take", normal.extractItem(1, 32, false).getCount(), 16);
        check("ordinary.empty", normal.getStackInSlot(1).isEmpty(), true);
        check("ordinary.backing", normal.getInv() == inv, true);
    }

    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        // A standalone vanilla bootstrap has no datapack reload. Bind only our test item.
        var holder = Items.APPLE.builtInRegistryHolder();
        if (!holder.areComponentsBound())
            holder.bindComponents(DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, 64).build());
        combined();
        sided();
        Files.writeString(Path.of(args[0]), new Gson().toJson(observations));
        System.out.println("Forge inventory checks passed: " + observations.size());
    }
}
