/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.minecraftforge.fluids;
import java.util.*;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.material.*;
public class FluidStack {
    public static final FluidStack EMPTY = new FluidStack(Fluids.EMPTY, 0);
    public static final Codec<FluidStack> CODEC = RecordCodecBuilder.create(
            instance -> instance.group(
                    BuiltInRegistries.FLUID.byNameCodec().fieldOf("FluidName").forGetter(FluidStack::getFluid),
                    Codec.INT.fieldOf("Amount").forGetter(FluidStack::getAmount),
                    CompoundTag.CODEC.optionalFieldOf("Tag").forGetter(stack -> Optional.ofNullable(stack.getTag()))
            ).apply(instance, (fluid, amount, tag) -> {
                FluidStack stack = new FluidStack(fluid, amount);
                tag.ifPresent(stack::setTag);
                return stack;
            })
    );

    private boolean empty;
    private final Fluid fluid;
    private int amount;
    private CompoundTag tag;
    public FluidStack(Fluid fluid, int amount) {
        this.fluid = Objects.requireNonNull(fluid);
        this.amount = amount;
        updateEmpty();
    }
    public FluidStack(Fluid fluid, int amount, CompoundTag tag) {
        this(fluid, amount);
        this.tag = tag == null ? null : tag.copy();
    }
    public FluidStack(FluidStack stack, int amount) { this(stack.fluid, amount, stack.tag); }
    public net.minecraft.network.chat.Component getDisplayName(){return ((mc.unity.adapter.forge.FluidTypeAccess)getFluid()).getFluidType().getDescription(this);}
    public String getTranslationKey(){return ((mc.unity.adapter.forge.FluidTypeAccess)getFluid()).getFluidType().getDescriptionId(this);}
    public final Fluid getRawFluid() { return fluid; }
    public final Fluid getFluid() { return isEmpty() ? Fluids.EMPTY : fluid; }
    public boolean isEmpty() { return empty; }
    protected void updateEmpty() { empty = fluid == Fluids.EMPTY || amount <= 0; }
    public int getAmount() { return isEmpty() ? 0 : amount; }
    public void setAmount(int n) {
        if (this == EMPTY)
            throw new IllegalStateException("Empty fluid");
        amount = n;
        updateEmpty();
    }
    public void grow(int n) { setAmount(Math.addExact(amount, n)); }
    public void shrink(int n) { setAmount(amount - n); }
    public boolean hasTag() { return tag != null; }
    public CompoundTag getTag() { return tag; }
    public void setTag(CompoundTag value) {
        if (this == EMPTY)
            throw new IllegalStateException("Empty fluid");
        tag = value;
    }
    public CompoundTag getOrCreateTag() {
        if (tag == null)
            setTag(new CompoundTag());
        return tag;
    }
    public CompoundTag getChildTag(String childName) {
        if (tag == null)
            return null;
        return tag.getCompoundOrEmpty(childName);
    }

    public CompoundTag getOrCreateChildTag(String childName) {
        getOrCreateTag();
        var optional = tag.getCompound(childName);
        if (optional.isEmpty()) {
            var child = new CompoundTag();
            tag.put(childName, child);
            return child;
        }

        return optional.get();
    }

    public void removeChildTag(String childName) {
        if (tag != null)
            tag.remove(childName);
    }

    public static FluidStack loadFluidStackFromNBT(CompoundTag nbt) {
        if (nbt == null) return EMPTY;
        return fromStorage(nbt.getStringOr("FluidName", ""), nbt.getIntOr("Amount", 0), nbt.getCompound("Tag"));
    }

    public static FluidStack loadFluidStackFrom(ValueInput input) {
        if (input == null) return EMPTY;
        return fromStorage(input.getStringOr("FluidName", ""), input.getIntOr("Amount", 0), input.read("Tag", CompoundTag.CODEC));
    }

    private static FluidStack fromStorage(String name, int amount, Optional<CompoundTag> tag) {
        Identifier id = Identifier.tryParse(name);
        if (id == null || !BuiltInRegistries.FLUID.containsKey(id)) return EMPTY;
        return new FluidStack(BuiltInRegistries.FLUID.getValue(id), amount, tag.orElse(null));
    }

    public CompoundTag writeToNBT(CompoundTag output) {
        output.putString("FluidName", BuiltInRegistries.FLUID.getKey(getFluid()).toString());
        output.putInt("Amount", amount);
        if (tag == null) output.remove("Tag");
        else output.put("Tag", tag.copy());
        return output;
    }

    public void writeTo(ValueOutput output) {
        output.putString("FluidName", BuiltInRegistries.FLUID.getKey(getFluid()).toString());
        output.putInt("Amount", amount);
        if (tag == null) output.discard("Tag");
        else output.store("Tag", CompoundTag.CODEC, tag);
    }

    public boolean isFluidEqual(ItemStack stack) {
        return FluidUtil.getFluidContained(stack).map(this::isFluidEqual).orElse(false);
    }

    public FluidStack copy() { return isEmpty() ? EMPTY : new FluidStack(this, amount); }
    public boolean isFluidEqual(FluidStack other) {
        return other != null && getFluid() == other.getFluid() && areFluidStackTagsEqual(this, other);
    }
    public static boolean areFluidStackTagsEqual(FluidStack a, FluidStack b) {
        return Objects.equals(a.tag, b.tag);
    }
    public boolean containsFluid(FluidStack other) {
        return isFluidEqual(other) && getAmount() >= other.getAmount();
    }
    public boolean isFluidStackIdentical(FluidStack other) {
        return isFluidEqual(other) && getAmount() == other.getAmount();
    }
    public final boolean equals(Object other) { return other instanceof FluidStack s && isFluidEqual(s); }
    public final int hashCode() { return Objects.hash(getFluid(), tag); }
}
