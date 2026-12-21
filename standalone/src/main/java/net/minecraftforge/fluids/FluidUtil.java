/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.minecraftforge.fluids;

import java.util.Optional;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.SoundActions;
import net.minecraftforge.fluids.capability.wrappers.BlockWrapper;
import net.minecraftforge.fluids.capability.wrappers.BucketPickupHandlerWrapper;
import net.minecraftforge.fluids.capability.wrappers.FluidBlockWrapper;
import net.minecraftforge.items.IItemHandler;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.fluids.capability.wrappers.FluidBucketWrapper;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;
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
    private FluidUtil() {}

    public static LazyOptional<IFluidHandlerItem> getFluidHandler(ItemStack stack) {
        if (stack.isEmpty()) return LazyOptional.empty();
        if ((Object) stack instanceof ICapabilityProvider provider) {
            var cap = provider.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM, null);
            if (cap.isPresent()) return cap;
        }
        // Keep entity-bearing and other specialized buckets under their own item capability.
        if (stack.getItem().getClass() == BucketItem.class)
            return LazyOptional.of(() -> new FluidBucketWrapper(stack));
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
        var available = source.drain(request, IFluidHandler.FluidAction.SIMULATE);
        if (!request.isFluidStackIdentical(available)) return FluidStack.EMPTY;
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

    public static boolean interactWithFluidHandler(Player player, InteractionHand hand, Level level, BlockPos pos, @Nullable Direction side) {
        return getFluidHandler(level, pos, side).map(handler -> interactWithFluidHandler(player, hand, handler)).orElse(false);
    }

    public static boolean interactWithFluidHandler(Player player, InteractionHand hand, IFluidHandler handler) {
        ItemStack held = player.getItemInHand(hand);
        if (held.isEmpty()) return false;
        IItemHandler inventory = ((ICapabilityProvider) player).getCapability(ForgeCapabilities.ITEM_HANDLER, null)
            .orElseGet(() -> new PlayerMainInvWrapper(player.getInventory()));
        var result = tryFillContainerAndStow(held, handler, inventory, Integer.MAX_VALUE, player, true);
        if (!result.isSuccess()) result = tryEmptyContainerAndStow(held, handler, inventory, Integer.MAX_VALUE, player, true);
        if (result.isSuccess()) player.setItemInHand(hand, result.getResult());
        return result.isSuccess();
    }

    public static FluidActionResult tryFillContainer(ItemStack container, IFluidHandler source, int maxAmount,
                                                     @Nullable Player player, boolean execute) {
        return exchange(container, source, maxAmount, player, execute, true).result();
    }

    public static FluidActionResult tryEmptyContainer(ItemStack container, IFluidHandler destination, int maxAmount,
                                                      @Nullable Player player, boolean execute) {
        return exchange(container, destination, maxAmount, player, execute, false).result();
    }

    private record Exchange(FluidActionResult result, FluidStack moved) {
        static final Exchange FAILED = new Exchange(FluidActionResult.FAILURE, FluidStack.EMPTY);

        void restore(IFluidHandler storage, boolean filledContainer) {
            if (filledContainer) {
                if (storage.fill(moved.copy(), IFluidHandler.FluidAction.EXECUTE) == moved.getAmount()) return;
            } else {
                var recovered = storage.drain(moved.copy(), IFluidHandler.FluidAction.EXECUTE);
                if (moved.isFluidStackIdentical(recovered)) return;
            }
            throw new IllegalStateException("Container storage changed and the fluid handler rejected rollback");
        }
    }

    private static Exchange exchange(ItemStack container, IFluidHandler storage, int maxAmount,
                                                        @Nullable Player player, boolean execute, boolean fill) {
        if (container.isEmpty() || maxAmount <= 0) return Exchange.FAILED;
        var single = getFluidHandler(container.copyWithCount(1)).orElse(null);
        if (single == null) return Exchange.FAILED;
        FluidStack moved = fill ? tryFluidTransfer(single, storage, maxAmount, execute)
                                : tryFluidTransfer(storage, single, maxAmount, execute);
        if (moved.isEmpty()) return Exchange.FAILED;
        if (!execute) {
            // Compute the resulting container on the single-item copy only.
            int preview = fill ? single.fill(moved, IFluidHandler.FluidAction.EXECUTE)
                               : single.drain(moved, IFluidHandler.FluidAction.EXECUTE).getAmount();
            if (preview != moved.getAmount()) return Exchange.FAILED;
        } else if (player != null) {
            SoundEvent sound = FluidType.resolve(moved.getFluid()).getSound(moved, fill ? SoundActions.BUCKET_FILL : SoundActions.BUCKET_EMPTY);
            if (sound != null) player.level().playSound(null, player.getX(), player.getY() + 0.5, player.getZ(), sound, SoundSource.BLOCKS, 1, 1);
        }
        return new Exchange(new FluidActionResult(single.getContainer()), moved.copy());
    }

    public static FluidActionResult tryFillContainerAndStow(ItemStack container, IFluidHandler source, IItemHandler inventory,
                                                            int maxAmount, @Nullable Player player, boolean execute) {
        return stow(container, source, inventory, maxAmount, player, execute, true);
    }

    public static FluidActionResult tryEmptyContainerAndStow(ItemStack container, IFluidHandler destination, IItemHandler inventory,
                                                             int maxAmount, @Nullable Player player, boolean execute) {
        return stow(container, destination, inventory, maxAmount, player, execute, false);
    }

    private static FluidActionResult stow(ItemStack container, IFluidHandler storage, IItemHandler inventory,
                                           int maxAmount, @Nullable Player player, boolean execute, boolean fill) {
        boolean creative = player != null && player.getAbilities().instabuild;
        if (creative || container.getCount() <= 1) {
            var transfer = exchange(container, storage, maxAmount, player, execute, fill).result();
            return creative && transfer.isSuccess() ? new FluidActionResult(container) : transfer;
        }
        var preview = exchange(container, storage, maxAmount, player, false, fill).result();
        if (!preview.isSuccess()) return FluidActionResult.FAILURE;
        var overflow = ItemHandlerHelper.insertItemStacked(inventory, preview.getResult(), true);
        if (!overflow.isEmpty() && player == null) return FluidActionResult.FAILURE;
        if (execute) {
            var transfer = exchange(container, storage, maxAmount, player, true, fill);
            if (!transfer.result().isSuccess()) return FluidActionResult.FAILURE;
            ItemStack result = transfer.result().getResult();
            // An unattended operation owns exactly one input container. Reject a changed
            // output before attempting a partial insertion of a multi-item result.
            if (player == null && (result.getCount() > 1 || !ItemStack.matches(result, preview.getResult()))) {
                transfer.restore(storage, fill);
                return FluidActionResult.FAILURE;
            }
            var left = ItemHandlerHelper.insertItemStacked(inventory, result, false);
            if (!left.isEmpty()) {
                if (player == null) {
                    transfer.restore(storage, fill);
                    return FluidActionResult.FAILURE;
                }
                ItemHandlerHelper.giveItemToPlayer(player, left);
            }
        }
        return new FluidActionResult(container.copyWithCount(container.getCount() - 1));
    }

    public static FluidActionResult tryPickUpFluid(@NotNull ItemStack emptyContainer, @Nullable Player playerIn, Level level, BlockPos pos, Direction side)
    {
        if (emptyContainer.isEmpty() || level == null || pos == null || !level.isLoaded(pos))
        {
            return FluidActionResult.FAILURE;
        }

        BlockState state = level.getBlockState(pos);
        Block block = state.getBlock();
        IFluidHandler targetFluidHandler;
        if (block instanceof IFluidBlock)
        {
            targetFluidHandler = new FluidBlockWrapper((IFluidBlock) block, level, pos);
        }
        else if (block instanceof BucketPickup)
        {
            targetFluidHandler = new BucketPickupHandlerWrapper((BucketPickup) block, level, pos);
        }
        else
        {
            Optional<IFluidHandler> fluidHandler = getFluidHandler(level, pos, side).resolve();
            if (!fluidHandler.isPresent())
            {
                return FluidActionResult.FAILURE;
            }
            targetFluidHandler = fluidHandler.get();
        }
        return tryFillContainer(emptyContainer, targetFluidHandler, Integer.MAX_VALUE, playerIn, true);
    }

    /**
     * ItemStack version of {@link #tryPlaceFluid(Player, Level, InteractionHand, BlockPos, IFluidHandler, FluidStack)}.
     * Use the returned {@link FluidActionResult} to update the container ItemStack.
     *
     * @param player    Player who places the fluid. May be null for blocks like dispensers.
     * @param level     Level to place the fluid in
     * @param hand      hand of the player to place the fluid with
     * @param pos       The position in the level to place the fluid block
     * @param container The fluid container holding the fluidStack to place
     * @param resource  The fluidStack to place
     * @return the container's ItemStack with the remaining amount of fluid if the placement was successful, null otherwise
     */
    @NotNull
    public static FluidActionResult tryPlaceFluid(@Nullable Player player, Level level, InteractionHand hand, BlockPos pos, @NotNull ItemStack container, FluidStack resource)
    {
        ItemStack containerCopy = ItemHandlerHelper.copyStackWithSize(container, 1); // do not modify the input
        return getFluidHandler(containerCopy)
            .filter(handler -> tryPlaceFluid(player, level, hand, pos, handler, resource))
            .map(IFluidHandlerItem::getContainer)
            .map(FluidActionResult::new)
            .orElse(FluidActionResult.FAILURE);
    }

    /**
     * Tries to place a fluid resource into the level as a block and drains the fluidSource.
     * Makes a fluid emptying or vaporization sound when successful.
     * Honors the amount of fluid contained by the used container.
     * Checks if water-like fluids should vaporize like in the nether.
     *
     * Modeled after {@link BucketItem#emptyContents(Player, Level, BlockPos, BlockHitResult)}
     *
     * @param player      Player who places the fluid. May be null for blocks like dispensers.
     * @param level       Level to place the fluid in
     * @param hand        hand of the player to place the fluid with
     * @param pos         The position in the level to place the fluid block
     * @param fluidSource The fluid source holding the fluidStack to place
     * @param resource    The fluidStack to place.
     * @return true if the placement was successful, false otherwise
     */
    public static boolean tryPlaceFluid(@Nullable Player player, Level level, InteractionHand hand, BlockPos pos, IFluidHandler fluidSource, FluidStack resource)
    {
        if (level == null || pos == null || !level.isInWorldBounds(pos) || !level.isLoaded(pos))
        {
            return false;
        }

        Fluid fluid = resource.getFluid();
        if (fluid == Fluids.EMPTY || !FluidType.resolve(fluid).canBePlacedInLevel(level, pos, resource))
        {
            return false;
        }

        if (fluidSource.drain(resource, IFluidHandler.FluidAction.SIMULATE).isEmpty())
        {
            return false;
        }

        BlockPlaceContext context = new BlockPlaceContext(level, player, hand, player == null ? ItemStack.EMPTY : player.getItemInHand(hand), new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)) {};

        // check that we can place the fluid at the destination
        BlockState destBlockState = level.getBlockState(pos);
        boolean isDestNonSolid = !destBlockState.isSolid();
        boolean isDestReplaceable = destBlockState.canBeReplaced(context);
        boolean canDestContainFluid = destBlockState.getBlock() instanceof LiquidBlockContainer && ((LiquidBlockContainer) destBlockState.getBlock()).canPlaceLiquid(player, level, pos, destBlockState, fluid);
        if (!level.isEmptyBlock(pos) && !isDestNonSolid && !isDestReplaceable && !canDestContainFluid)
        {
            return false; // Non-air, solid, unreplacable block. We can't put fluid here.
        }

        if (FluidType.resolve(fluid).isVaporizedOnPlacement(level, pos, resource))
        {
            FluidStack result = fluidSource.drain(resource, IFluidHandler.FluidAction.EXECUTE);
            if (!result.isEmpty())
            {
                FluidType.resolve(result.getFluid()).onVaporize(player, level, pos, result);
                return true;
            }
        }
        else
        {
            // This fluid handler places the fluid block when filled
            IFluidHandler handler;
            if (canDestContainFluid)
            {
                handler = new BlockWrapper.LiquidContainerBlockWrapper((LiquidBlockContainer) destBlockState.getBlock(), level, pos, player);
            }
            else
            {
                handler = getFluidBlockHandler(fluid, level, pos);
            }
            FluidStack result = tryFluidTransfer(handler, fluidSource, resource, true);
            if (!result.isEmpty())
            {
                SoundEvent soundevent = FluidType.resolve(resource.getFluid()).getSound(resource, SoundActions.BUCKET_EMPTY);

                if (soundevent != null)
                {
                    level.playSound(player, pos, soundevent, SoundSource.BLOCKS, 1.0F, 1.0F);
                }

                return true;
            }
        }
        return false;
    }

    /**
     * Internal method for getting a fluid block handler for placing a fluid.
     *
     * Modders: Instead of this method, use {@link #tryPlaceFluid(Player, Level, InteractionHand, BlockPos, ItemStack, FluidStack)}
     * or {@link #tryPlaceFluid(Player, Level, InteractionHand, BlockPos, IFluidHandler, FluidStack)}
     */
    private static IFluidHandler getFluidBlockHandler(Fluid fluid, Level level, BlockPos pos)
    {
        BlockState state = FluidType.resolve(fluid).getBlockForFluidState(level, pos, fluid.defaultFluidState());
        return new BlockWrapper(state, level, pos);
    }

    /**
     * Destroys a block when a fluid is placed in the same position.
     * Modeled after {@link BucketItem#emptyContents(Player, Level, BlockPos, BlockHitResult)}
     *
     * This is a helper method for implementing {@link IFluidBlock#place(Level, BlockPos, FluidStack, IFluidHandler.FluidAction)}.
     *
     * @param level the level that the fluid will be placed in
     * @param pos   the location that the fluid will be placed
     */
    public static void destroyBlockOnFluidPlacement(Level level, BlockPos pos)
    {
        if (!level.isClientSide())
        {
            BlockState destBlockState = level.getBlockState(pos);
            boolean isDestNonSolid = !destBlockState.isSolid();
            boolean isDestReplaceable = destBlockState.canBeReplaced();
            if ((isDestNonSolid || isDestReplaceable) && !destBlockState.liquid())
            {
                level.destroyBlock(pos, true);
            }
        }
    }

    /**
     * @param fluidStack contents used to fill the bucket.
     *                   FluidStack is used instead of Fluid to preserve fluid NBT, the amount is ignored.
     * @return a filled vanilla bucket or filled universal bucket.
     *         Returns empty itemStack if none of the enabled buckets can hold the fluid.
     */
    @NotNull
    public static ItemStack getFilledBucket(@NotNull FluidStack fluidStack)
    {
        Fluid fluid = fluidStack.getFluid();

        if (!fluidStack.hasTag() || fluidStack.getTag().isEmpty())
        {
            if (fluid == Fluids.WATER)
            {
                return new ItemStack(Items.WATER_BUCKET);
            }
            else if (fluid == Fluids.LAVA)
            {
                return new ItemStack(Items.LAVA_BUCKET);
            }
        }

        return FluidType.resolve(fluid).getBucket(fluidStack);
    }
}
