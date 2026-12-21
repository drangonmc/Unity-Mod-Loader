/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.minecraftforge.items;

import mc.unity.core.HopperTransfers;
import mc.unity.core.HopperTransfers.Clock;
import net.minecraft.world.Container;

import net.minecraft.world.level.block.DropperBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import org.apache.commons.lang3.tuple.ImmutablePair;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

public class VanillaInventoryCodeHooks {
    /**
     * Use the common hopper transaction and cancellation path before the Forge fallback.
     * @return Null if we did nothing {no IItemHandler}, True if we moved an item, False if we moved no items
     */
    @Nullable
    public static Boolean extractHook(Level level, Hopper dest) {
        var above = BlockPos.containing(dest.getLevelX(), dest.getLevelY() + 1, dest.getLevelZ());
        if (!level.isLoaded(above))
            return null;
        var source = level.getBlockEntity(above);
        int moved = HopperTransfers.pull(source instanceof Container c ? c : null, level, above, dest);
        if (moved >= 0)
            return moved == 1;

        var handler = getItemHandlerBlock(level, above, Direction.DOWN).orElse(null);
        if (handler == null)
            return null;

        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack extractItem = handler.extractItem(i, 1, true);
            if (!extractItem.isEmpty()) {
                for (int j = 0; j < dest.getContainerSize(); j++) {
                    ItemStack destStack = dest.getItem(j);
                    if (dest.canPlaceItem(j, extractItem) && (destStack.isEmpty() || destStack.getCount() < destStack.getMaxStackSize() && destStack.getCount() < dest.getMaxStackSize() && ItemHandlerHelper.canItemStacksStack(extractItem, destStack))) {
                        extractItem = handler.extractItem(i, 1, false);
                        if (extractItem.isEmpty())
                            continue;
                        if (destStack.isEmpty())
                            dest.setItem(j, extractItem);
                        else {
                            destStack.grow(1);
                            dest.setItem(j, destStack);
                        }
                        dest.setChanged();
                        return true;
                    }
                }
            }
        }

        return false;
    }

    /**
     * Copied from DropperBlock#dispenseFrom and added capability support
     */
    public static boolean dropperInsertHook(Level level, BlockPos pos, DispenserBlockEntity dropper, int slot, @NotNull ItemStack stack) {
        var direction = level.getBlockState(pos).getValue(DropperBlock.FACING);
        if (!level.isLoaded(pos.relative(direction)))
            return true;
        var handler = getItemHandlerPair(level, pos.relative(direction), direction.getOpposite());
        if (handler.isEmpty())
            return true;

        var itemHandler = handler.get().getKey();
        var destination = handler.get().getValue();

        ItemStack dispensedStack = stack.copy().split(1);
        ItemStack remainder = putStackInInventoryAllSlots(dropper, destination, itemHandler, dispensedStack);

        if (remainder.isEmpty()) {
            remainder = stack.copy();
            remainder.shrink(1);
        } else
            remainder = stack.copy();

        dropper.setItem(slot, remainder);
        return false;
    }

    /** Preserve the shared transfer rules for both modded and vanilla endpoints. */
    public static boolean insertHook(HopperBlockEntity hopper) {
        var level = hopper.getLevel();
        if (level == null)
            return false;
        var face = hopper.getBlockState().getValue(HopperBlock.FACING);
        var destinationPos = hopper.getBlockPos().relative(face);
        if (!level.isLoaded(destinationPos))
            return false;
        var target = level.getBlockEntity(destinationPos);
        int moved = HopperTransfers.push(target instanceof Container c ? c : null, level, hopper.getBlockPos(), hopper);
        if (moved >= 0)
            return moved == 1;

        var handler = getItemHandlerPair(level, destinationPos, face.getOpposite());
        if (handler.isEmpty())
            return false;

        var itemHandler = handler.get().getKey();
        var destination = handler.get().getValue();

        if (isFull(itemHandler))
            return false;

        for (int i = 0; i < hopper.getContainerSize(); ++i) {
            if (!hopper.getItem(i).isEmpty()) {
                ItemStack originalSlotContents = hopper.getItem(i).copy();
                ItemStack insertStack = hopper.removeItem(i, 1);
                ItemStack remainder = putStackInInventoryAllSlots(hopper, destination, itemHandler, insertStack);

                if (remainder.isEmpty())
                    return true;

                hopper.setItem(i, originalSlotContents);
            }
        }

        return false;
    }

    private static ItemStack putStackInInventoryAllSlots(BlockEntity source, Object destination, IItemHandler destInventory, ItemStack stack) {
        for (int slot = 0; slot < destInventory.getSlots() && !stack.isEmpty(); slot++)
            stack = insertStack(source, destination, destInventory, stack, slot);
        return stack;
    }

    /**
     * Copied from HopperBlockEntity#tryMoveInItem and added capability support
     */
    private static ItemStack insertStack(BlockEntity source, Object destination, IItemHandler destInventory, ItemStack stack, int slot) {
        ItemStack itemstack = destInventory.getStackInSlot(slot);

        if (destInventory.insertItem(slot, stack, true).isEmpty()) {
            boolean insertedItem = false;
            boolean inventoryWasEmpty = isEmpty(destInventory);

            if (itemstack.isEmpty()) {
                stack = destInventory.insertItem(slot, stack, false);
                insertedItem = stack.isEmpty();
            } else if (ItemHandlerHelper.canItemStacksStack(itemstack, stack)) {
                int originalSize = stack.getCount();
                stack = destInventory.insertItem(slot, stack, false);
                insertedItem = originalSize > stack.getCount();
            }

            if (insertedItem) {
                if (inventoryWasEmpty && destination instanceof HopperBlockEntity dHopper) {
                    if (!((Clock) dHopper).unityCustomCooldown()) {
                        int k = 0;
                        if (source instanceof HopperBlockEntity sHopper && ((Clock) dHopper).unityTransferTick() >= ((Clock) sHopper).unityTransferTick())
                            k = 1;
                        ((Clock) dHopper).unityCooldown(8 - k);
                    }
                }
            }
        }

        return stack;
    }

    private static boolean isFull(IItemHandler itemHandler) {
        for (int slot = 0; slot < itemHandler.getSlots(); slot++) {
            ItemStack stackInSlot = itemHandler.getStackInSlot(slot);
            if (stackInSlot.isEmpty() || stackInSlot.getCount() < itemHandler.getSlotLimit(slot))
                return false;
        }
        return true;
    }

    private static boolean isEmpty(IItemHandler itemHandler) {
        for (int slot = 0; slot < itemHandler.getSlots(); slot++) {
            ItemStack stackInSlot = itemHandler.getStackInSlot(slot);
            if (stackInSlot.getCount() > 0)
                return false;
        }
        return true;
    }

    /**
     * Gets the IItemHandler at the given position, checking for both BlockEntities
     * and Entities. If both are present, the BlockEntity is preferred.
     *
     * This is equivalent to HopperBlockEntity#getContainerAt
     *
     * @param level The level to check
     * @param pos   The position to check
     * @param side  The side to check from. Can be null.
     * @return An IItemHandler and the object it was obtained from, or an empty
     *         Optional if none was found.
     */
    public static Optional<IItemHandler> getItemHandler(Level level, BlockPos pos, @Nullable Direction side) {
        var handler = getItemHandlerBlock(level, pos, side);
        if (!handler.isPresent())
            handler = getItemHandlerEntity(level, pos, side);
        return handler;
    }

    public static Optional<IItemHandler> getItemHandlerEntity(Level level, BlockPos pos, @Nullable Direction side) {
        var entities = level.getEntities((Entity)null, new AABB(pos), e -> ((ICapabilityProvider) e).getCapability(ForgeCapabilities.ITEM_HANDLER, side).isPresent());

        if (entities.isEmpty())
            return Optional.empty();

        var rand = level.getRandom().nextInt(entities.size());
        var entity = entities.get(rand);
        return ((ICapabilityProvider) entity).getCapability(ForgeCapabilities.ITEM_HANDLER, side).resolve();
    }

    public static Optional<IItemHandler> getItemHandlerBlock(Level level, BlockPos pos, @Nullable Direction side) {
        if (!level.getBlockState(pos).hasBlockEntity())
            return Optional.empty();

        var entity = level.getBlockEntity(pos);
        if (entity == null)
            return Optional.empty();

        return ((ICapabilityProvider) entity).getCapability(ForgeCapabilities.ITEM_HANDLER, side).resolve();
    }

    private static Optional<Pair<IItemHandler, Object>> getItemHandlerPair(Level level, BlockPos pos, Direction side) {
        var state = level.getBlockState(pos);

        if (state.hasBlockEntity()) {
            BlockEntity blockEntity = level.getBlockEntity(pos);
            if (blockEntity != null) {
                return ((ICapabilityProvider) blockEntity).getCapability(ForgeCapabilities.ITEM_HANDLER, side)
                    .map(capability -> ImmutablePair.<IItemHandler, Object>of(capability, blockEntity));
            }
        }

        return Optional.empty();
    }
}
