import com.google.gson.Gson;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraftforge.fluids.*;
import net.minecraftforge.fluids.capability.templates.*;
import static net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.*;

/** Standalone tank checks, independent of any author machine or custom provider. */
public final class ForgeApiFluid {
    private static final Map<String,Object> checks = new TreeMap<>();
    private static void check(String key, Object actual, Object expected) {
        if (!expected.equals(actual)) throw new AssertionError(key + " expected " + expected + " got " + actual);
        if (checks.put(key, actual) != null) throw new AssertionError(key);
    }
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var source = new FluidTank(1000, resource -> resource.getFluid() == Fluids.WATER);
        var target = new FluidTank(721);
        var water = new FluidStack(Fluids.WATER, 1200);
        var lava = new FluidStack(Fluids.LAVA, 300);
        water.getOrCreateChildTag("test").putInt("number", 9);
        check("initial", source.isEmpty(), true);
        check("slots", source.getTanks(), 1);
        check("deny", source.fill(lava, EXECUTE), 0);
        check("simulate", source.fill(water, SIMULATE), 1000);
        check("noMutation", source.getFluidAmount(), 0);
        check("accept", source.fill(water, EXECUTE), 1000);
        check("callerRetainsStack", water.getAmount(), 1200);
        check("capacity", source.getSpace(), 0);
        check("drainWrongType", source.drain(lava, EXECUTE).getAmount(), 0);
        check("drainPreview", source.drain(15, SIMULATE).getAmount(), 15);
        check("preview", FluidUtil.tryFluidTransfer(target, source, water, false).getAmount(), 721);
        check("previewSource", source.getFluidAmount(), 1000);
        check("previewTarget", target.getFluidAmount(), 0);
        check("transferred", FluidUtil.tryFluidTransfer(target, source, 800, true).getAmount(), 721);
        check("remainder", source.getFluidAmount(), 279);
        check("tagged", target.getFluid().getChildTag("test").getIntOr("number", -1), 9);
        check("full", target.fill(water, EXECUTE), 0);
        check("void", VoidFluidHandler.INSTANCE.fill(water, EXECUTE), 1200);
        check("empty", EmptyFluidHandler.INSTANCE.fill(water, EXECUTE), 0);
        check("voidRetainsNone", VoidFluidHandler.INSTANCE.getFluidInTank(0).isEmpty(), true);
        var serialized = target.writeToNBT(new CompoundTag());
        check("nbtId", serialized.getStringOr("FluidName",""), "minecraft:water");
        check("nbtAmount", serialized.getIntOr("Amount", -1), 721);
        check("nbtRoundTrip", new FluidTank(800).readFromNBT(serialized).getFluid().isFluidStackIdentical(target.getFluid()), true);
        var lookup = HolderLookup.Provider.create(java.util.stream.Stream.of(BuiltInRegistries.FLUID));
        var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, lookup);
        source.writeTo(output);
        var input = TagValueInput.create(ProblemReporter.DISCARDING, lookup, output.buildResult());
        check("valueRoundTrip", new FluidTank(1000).readFrom(input).getFluid().isFluidStackIdentical(source.getFluid()), true);
        var tag = FluidStack.CODEC.encodeStart(NbtOps.INSTANCE, water).getOrThrow();
        check("codecRoundTrip", FluidStack.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow().isFluidStackIdentical(water), true);
        var copy = water.copy();
        copy.removeChildTag("test");
        check("copyIsolation", water.getChildTag("test").getIntOr("number", -1), 9);
        check("differentTags", copy.isFluidEqual(water), false);
        check("drainAll", target.drain(9000, EXECUTE).getAmount(), 721);
        check("drainedEmpty", target.isEmpty(), true);
        check("table", FluidActionResult.FAILURE.isSuccess(), false);
        Files.writeString(Path.of(args[0]), new Gson().toJson(checks));
    }
}
