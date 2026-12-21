package mc.unity.adapter.forge;

import mc.unity.core.SidedFluids;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;

public class FabricFluidChecks {
    private static int checks;
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("check "+checks);
        checks++;
    }
    public static void main(String[] args) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var value=new FluidStack(Fluids.WATER,1000);
        check(value.getChildTag("data")==null);
        value.getOrCreateTag().putString("other","abc");
        check(value.getChildTag("data")==null);
        value.getOrCreateChildTag("data").putInt("x",42);
        check(value.getChildTag("data").getIntOr("x",-1)==42);
        var copy=value.copy();
        var shared=new CompoundTag();
        value.writeToNBT(shared);
        check(copy.isFluidStackIdentical(FluidStack.loadFluidStackFromNBT(shared)));
        value.shrink(1000);
        check(value.equals(FluidStack.EMPTY) && value.hashCode()==FluidStack.EMPTY.hashCode());
        check(value.getTag()==null && !value.hasTag());
        value.writeToNBT(shared);
        check(!shared.contains("Tag") && shared.getIntOr("Amount",-1)==0);
        check(FluidStack.loadFluidStackFromNBT(shared)==FluidStack.EMPTY);
        new FluidStack(Fluids.EMPTY,1000).writeToNBT(shared);
        check(shared.getIntOr("Amount",-1)==0);
        var patch=DataComponentPatch.builder().set(DataComponents.CUSTOM_DATA,CustomData.of(copy.getTag()))
            .set(DataComponents.MAX_STACK_SIZE,21).remove(DataComponents.DAMAGE).build();
        var variant=SidedFluids.Variant.of(Fluids.WATER,patch);
        check(variant.patch().equals(patch));
        var bridged=new FluidStack(variant.fluid(),500,variant.tag(),variant.extra());
        check(bridged.copy().isFluidStackIdentical(bridged));
        check(!bridged.isFluidEqual(copy));
        var encoded=bridged.writeToNBT(new CompoundTag());
        check(FluidStack.loadFluidStackFromNBT(encoded).isFluidStackIdentical(bridged));
        var roundTrip=FluidStack.CODEC.parse(NbtOps.INSTANCE,FluidStack.CODEC.encodeStart(NbtOps.INSTANCE,bridged).getOrThrow()).getOrThrow();
        check(roundTrip.isFluidStackIdentical(bridged));
        var extra=SidedFluids.Variant.of(Fluids.LAVA,DataComponentPatch.builder().remove(DataComponents.CUSTOM_DATA).build());
        check(extra.patch().split().removed().contains(DataComponents.CUSTOM_DATA));
        System.out.println("FLUID_CHECKS "+checks);
    }
}
