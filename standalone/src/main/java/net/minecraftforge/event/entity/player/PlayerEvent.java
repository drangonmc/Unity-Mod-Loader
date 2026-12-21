/* Copyright (c) Forge Development LLC and contributors. SPDX-License-Identifier: LGPL-2.1-only */
package net.minecraftforge.event.entity.player;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraftforge.eventbus.api.event.RecordEvent;
import net.minecraft.world.level.block.state.BlockState;
import java.util.Optional;
import net.minecraftforge.eventbus.api.bus.CancellableEventBus;
import net.minecraftforge.eventbus.api.event.characteristic.Cancellable;
import net.minecraftforge.eventbus.api.event.MutableEvent;
import mc.unity.adapter.forge.CommandBus;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.eventbus.api.bus.EventBus;
public interface PlayerEvent extends net.minecraftforge.event.entity.living.LivingEvent {
    Player getEntity();
    record PlayerLoggedInEvent(Player getEntity)
        implements PlayerEvent, net.minecraftforge.eventbus.api.event.RecordEvent {
        public static final EventBus<PlayerLoggedInEvent> BUS = new CommandBus<>();
    }
    record PlayerLoggedOutEvent(Player getEntity)
        implements PlayerEvent, net.minecraftforge.eventbus.api.event.RecordEvent {
        public static final EventBus<PlayerLoggedOutEvent> BUS = new CommandBus<>();
    }
    record Clone(Player getEntity,Player getOriginal,boolean isWasDeath) implements PlayerEvent,net.minecraftforge.eventbus.api.event.RecordEvent {
        public static final EventBus<Clone> BUS=new CommandBus<>();
    }
    record StartTracking(Player getEntity,net.minecraft.world.entity.Entity getTarget)
        implements PlayerEvent,net.minecraftforge.eventbus.api.event.RecordEvent {
        public static final EventBus<StartTracking> BUS=new CommandBus<>();
    }
    record StopTracking(Player getEntity,net.minecraft.world.entity.Entity getTarget)
        implements PlayerEvent,net.minecraftforge.eventbus.api.event.RecordEvent {
        public static final EventBus<StopTracking> BUS=new CommandBus<>();
    }
    final class HarvestCheck extends MutableEvent implements PlayerEvent {
        public static final EventBus<HarvestCheck> BUS = new CommandBus<>();

        private final Player player;
        private final BlockState state;
        private boolean success;

        public HarvestCheck(Player player, BlockState state, boolean success) {
            this.player = player;
            this.state = state;
            this.success = success;
        }

        @Override
        public Player getEntity() {
            return this.player;
        }

        public BlockState getTargetBlock() { return this.state; }
        public boolean canHarvest() { return this.success; }
        public void setCanHarvest(boolean success) { this.success = success; }
    }
    final class BreakSpeed extends MutableEvent implements Cancellable, PlayerEvent {
        public static final CancellableEventBus<BreakSpeed> BUS = CancellableEventBus.create(BreakSpeed.class);

        private final Player player;
        private final BlockState state;
        private final float originalSpeed;
        private float newSpeed = 0.0f;
        private final Optional<BlockPos> pos; // Y position of -1 notes unknown location

        public BreakSpeed(Player player, BlockState state, float original,  BlockPos pos) {
            this.player = player;
            this.state = state;
            this.originalSpeed = original;
            this.setNewSpeed(original);
            this.pos = Optional.ofNullable(pos);
        }

        
        public Player getEntity() {
            return this.player;
        }

        public BlockState getState() { return state; }
        public float getOriginalSpeed() { return originalSpeed; }
        public float getNewSpeed() { return newSpeed; }
        public void setNewSpeed(float newSpeed) { this.newSpeed = newSpeed; }
        public Optional<BlockPos> getPosition() { return this.pos; }
    }
    record ItemCraftedEvent(Player getEntity, ItemStack getCrafting, Container getContainer)
            implements RecordEvent, PlayerEvent {
        public static final EventBus<ItemCraftedEvent> BUS = EventBus.create(ItemCraftedEvent.class);
    }
    record ItemSmeltedEvent(Player getEntity, ItemStack getSmelting) implements RecordEvent, PlayerEvent {
        public static final EventBus<ItemSmeltedEvent> BUS = EventBus.create(ItemSmeltedEvent.class);
    }
    record PlayerRespawnEvent(Player getEntity, boolean isEndConquered) implements RecordEvent, PlayerEvent {
        public static final EventBus<PlayerRespawnEvent> BUS = EventBus.create(PlayerRespawnEvent.class);

        /**
         * Did this respawn event come from the player conquering the end?
         * @return if this respawn was because the player conquered the end
         */
        public boolean isEndConquered() {
            return isEndConquered;
        }
    }
    record PlayerChangedDimensionEvent(Player getEntity, ResourceKey<Level> getFrom, ResourceKey<Level> getTo)
            implements RecordEvent, PlayerEvent {
        public static final EventBus<PlayerChangedDimensionEvent> BUS = EventBus.create(PlayerChangedDimensionEvent.class);
    }
}
