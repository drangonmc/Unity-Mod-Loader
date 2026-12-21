/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */
package net.minecraftforge.event.level;
import net.minecraft.core.Direction;
import net.minecraftforge.eventbus.api.event.RecordEvent;
import java.util.*;
import mc.unity.adapter.forge.CancelBus;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.util.*;
import net.minecraftforge.eventbus.api.bus.CancellableEventBus;
import net.minecraftforge.eventbus.api.event.MutableEvent;
import net.minecraftforge.eventbus.api.event.characteristic.Cancellable;
import net.minecraft.world.level.portal.PortalShape;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.eventbus.api.event.RecordEvent;
public interface BlockEvent {
    record FarmlandTrampleEvent(
            LevelAccessor getLevel,
            BlockPos getPos,
            BlockState getState,
            double getFallDistance,
            Entity getEntity
    ) implements Cancellable, BlockEvent, RecordEvent {
        public static final CancellableEventBus<FarmlandTrampleEvent> BUS = CancellableEventBus.create(FarmlandTrampleEvent.class);
    }
    record PortalSpawnEvent(LevelAccessor getLevel, BlockPos getPos, BlockState getState, PortalShape getPortalSize)
            implements Cancellable, BlockEvent, RecordEvent {
        public static final CancellableEventBus<PortalSpawnEvent> BUS = CancellableEventBus.create(PortalSpawnEvent.class);
    }
    final class BlockToolModificationEvent extends MutableEvent implements Cancellable, BlockEvent {
        public static final CancellableEventBus<BlockToolModificationEvent> BUS = CancellableEventBus.create(BlockToolModificationEvent.class);

        private final LevelAccessor level;
        private final BlockPos pos;
        private final BlockState originalState;

        private final UseOnContext context;
        private final ToolAction toolAction;
        private final boolean simulate;
        private BlockState state;

        public BlockToolModificationEvent(BlockState originalState, UseOnContext context, ToolAction toolAction, boolean simulate) {
            this.level = context.getLevel();
            this.pos = context.getClickedPos();
            this.originalState = originalState;

            this.context = context;
            this.state = originalState;
            this.toolAction = toolAction;
            this.simulate = simulate;
        }

        @Override
        public LevelAccessor getLevel() {
            return level;
        }

        @Override
        public BlockPos getPos() {
            return pos;
        }

        @Override
        public BlockState getState() {
            return originalState;
        }

        /**
         * @return the player using the tool.
         * May be null based on what was provided by {@link #getContext() the use on context}.
         */
        
        public Player getPlayer() {
            return this.context.getPlayer();
        }

        /**
         * @return the tool being used
         */
        public ItemStack getHeldItemStack() {
            return this.context.getItemInHand();
        }

        /**
         * @return the action being performed
         */
        public ToolAction getToolAction() {
            return this.toolAction;
        }

        /**
         * Returns {@code true} if this event should not perform any actions that modify the level.
         * If {@code false}, then level-modifying actions can be performed.
         *
         * @return {@code true} if this event should not perform any actions that modify the level.
         * If {@code false}, then level-modifying actions can be performed.
         */
        public boolean isSimulated() {
            return this.simulate;
        }

        /**
         * Returns the nonnull use on context that this event was performed in.
         *
         * @return the nonnull use on context that this event was performed in
         */
        
        public UseOnContext getContext() {
            return context;
        }

        /**
         * Sets the state to transform the block into after tool use.
         *
         * @param finalState the state to transform the block into after tool use
         * @see #getFinalState()
         */
        public void setFinalState(BlockState finalState) {
            this.state = finalState;
        }

        /**
         * Returns the state to transform the block into after tool use.
         * If {@link #setFinalState(BlockState)} is not called, this will return the original state.
         * If {@link #isCanceled()} is {@code true}, this value will be ignored and the tool action will be canceled.
         *
         * @return the state to transform the block into after tool use
         */
        public BlockState getFinalState() {
            return state;
        }
    }
    LevelAccessor getLevel();
    BlockPos getPos();
    BlockState getState();
    final class BreakEvent extends MutableEvent implements BlockEvent, Cancellable, HasResult {
        public static final CancellableEventBus<BreakEvent> BUS = new CancelBus<>(BreakEvent.class);
        private final Level level;
        private final BlockPos pos;
        private final BlockState state;
        private final Player player;
        private Result result;
        private Integer experience;
        private boolean experienceSet;
        public BreakEvent(Level level, BlockPos pos, BlockState state, Player player, Result result) {
            this.level = level;
            this.pos = pos;
            this.state = state;
            this.player = player;
            this.result = result;
        }
        public LevelAccessor getLevel() {
            return level;
        }
        public BlockPos getPos() {
            return pos;
        }
        public BlockState getState() {
            return state;
        }
        public Player getPlayer() {
            return player;
        }
        public int getExpToDrop() {
            if (result.isDenied())
                return 0;
            if (experience == null)
                experience = net.minecraft.world.level.block.UnityBlockExperience.sample(player, level, pos, state);
            return experience;
        }
        public void setExpToDrop(int amount) {
            experienceSet = true;
            experience = Math.max(0, amount);
        }
        public Integer experienceOverride() {
            return experienceSet || state!=null && net.minecraft.world.level.block.UnityBlockExperience.managed(state) ? experience : null;
        }
        public Result getResult() {
            return result;
        }
        public void setResult(Result value) {
            result = Objects.requireNonNull(value);
        }
    }
    class EntityPlaceEvent extends MutableEvent implements BlockEvent, Cancellable {
        public static final CancellableEventBus<EntityPlaceEvent> BUS = new CancelBus<>(EntityPlaceEvent.class);
        private final BlockSnapshot block;
        private final BlockState placed, against;
        private final Entity entity;
        public EntityPlaceEvent(BlockSnapshot block, BlockState against, Entity entity) {
            this.block = block;
            this.against = against;
            this.entity = entity;
            placed = entity instanceof Player ? block.getCurrentBlock() : block.getReplacedBlock();
        }
        public LevelAccessor getLevel() {
            return block.getLevel();
        }
        public BlockPos getPos() {
            return block.getPos();
        }
        public BlockState getState() {
            return placed;
        }
        public BlockState getPlacedBlock() {
            return placed;
        }
        public BlockState getPlacedAgainst() {
            return against;
        }
        public BlockSnapshot getBlockSnapshot() {
            return block;
        }
        public Entity getEntity() {
            return entity;
        }
    }
    final class EntityMultiPlaceEvent extends EntityPlaceEvent {
        public static final CancellableEventBus<EntityMultiPlaceEvent> BUS =
            new CancelBus<>(EntityMultiPlaceEvent.class);
        private final List<BlockSnapshot> changes;
        public EntityMultiPlaceEvent(List<BlockSnapshot> changes, BlockState against, Entity entity) {
            super(changes.getFirst(), against, entity);
            this.changes = List.copyOf(changes);
        }
        public List<BlockSnapshot> getReplacedBlockSnapshots() {
            return changes;
        }
    }
record NeighborNotifyEvent(
            LevelAccessor getLevel,
            BlockPos getPos,
            BlockState getState,
            EnumSet<Direction> getNotifiedSides,
            boolean getForceRedstoneUpdate
    ) implements Cancellable, BlockEvent, RecordEvent {
        public static final CancellableEventBus<NeighborNotifyEvent> BUS = CancellableEventBus.create(NeighborNotifyEvent.class);
    }
}
