package net.minecraftforge.event.entity.player;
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
}
