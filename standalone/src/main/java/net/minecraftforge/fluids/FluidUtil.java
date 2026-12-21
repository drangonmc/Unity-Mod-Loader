/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.minecraftforge.fluids;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class FluidUtil {
    public static LazyOptional<IFluidHandlerItem> getFluidHandler(ItemStack stack) {
        if (!stack.isEmpty() && (Object) stack instanceof ICapabilityProvider provider)
            return provider.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM, null);
        return LazyOptional.empty();
    }

    public static LazyOptional<IFluidHandler> getFluidHandler(Level level, BlockPos pos, @Nullable Direction side) {
        if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof ICapabilityProvider provider)
            return provider.getCapability(ForgeCapabilities.FLUID_HANDLER, side);
        return LazyOptional.empty();
    }

    public static Optional<FluidStack> getFluidContained(@NotNull ItemStack container)
    {
        if (!container.isEmpty())
        {
            container = ItemHandlerHelper.copyStackWithSize(container, 1);
            Optional<FluidStack> fluidContained = getFluidHandler(container)
                    .map(handler -> handler.drain(Integer.MAX_VALUE, IFluidHandler.FluidAction.SIMULATE));
            if (fluidContained.isPresent() && !fluidContained.get().isEmpty())
            {
                return fluidContained;
            }
        }
        return Optional.empty();
    }

    public static FluidStack tryFluidTransfer(IFluidHandler fluidDestination, IFluidHandler fluidSource, int maxAmount, boolean doTransfer)
    {
        FluidStack drainable = fluidSource.drain(maxAmount, IFluidHandler.FluidAction.SIMULATE);
        if (!drainable.isEmpty())
        {
            return transferDrainable(fluidDestination, fluidSource, drainable, doTransfer);
        }
        return FluidStack.EMPTY;
    }

    /**
     * Fill a destination fluid handler from a source fluid handler using a specific fluid.
     * To specify a max amount to transfer instead of specific fluid, use {@link #tryFluidTransfer(IFluidHandler, IFluidHandler, int, boolean)}
     * To transfer as much as possible, use {@link Integer#MAX_VALUE} for resource.amount.
     *
     * @param fluidDestination The fluid handler to be filled.
     * @param fluidSource      The fluid handler to be drained.
     * @param resource         The fluid that should be transferred. Amount represents the maximum amount to transfer.
     * @param doTransfer       True if the transfer should actually be done, false if it should be simulated.
     * @return the fluidStack that was transferred from the source to the destination. null on failure.
     */
    @NotNull
    public static FluidStack tryFluidTransfer(IFluidHandler fluidDestination, IFluidHandler fluidSource, FluidStack resource, boolean doTransfer)
    {
        FluidStack drainable = fluidSource.drain(resource, IFluidHandler.FluidAction.SIMULATE);
        if (!drainable.isEmpty() && resource.isFluidEqual(drainable))
        {
            return transferDrainable(fluidDestination, fluidSource, drainable, doTransfer);
        }
        return FluidStack.EMPTY;
    }

    private static FluidStack transferDrainable(IFluidHandler destination, IFluidHandler source,
                                                         FluidStack simulated, boolean execute) {
        int amount = destination.fill(simulated, IFluidHandler.FluidAction.SIMULATE);
        if (amount <= 0) return FluidStack.EMPTY;
        if (amount > simulated.getAmount()) throw new IllegalStateException("Fluid handler overreported capacity");
        var request = new FluidStack(simulated, amount);
        if (!execute) return request;

        var drained = source.drain(request, IFluidHandler.FluidAction.EXECUTE);
        if (drained.isEmpty()) return FluidStack.EMPTY;
        int accepted = destination.fill(drained, IFluidHandler.FluidAction.EXECUTE);
        if (accepted < 0 || accepted > drained.getAmount())
            throw new IllegalStateException("Invalid committed fluid quantity");
        // A live destination may accept less than its preview. Return only the unaccepted delta.
        int remainder = drained.getAmount() - accepted;
        if (remainder != 0 && source.fill(new FluidStack(drained, remainder), IFluidHandler.FluidAction.EXECUTE) != remainder)
            throw new IllegalStateException("Source rejected the unaccepted fluid remainder");
        return accepted == 0 ? FluidStack.EMPTY : new FluidStack(drained, accepted);
    }
}
