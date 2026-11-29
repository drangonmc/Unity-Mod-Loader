package net.minecraftforge.client.event;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.Connection;
import mc.unity.adapter.forge.CommandBus;
import net.minecraftforge.eventbus.api.bus.EventBus;
public interface ClientPlayerNetworkEvent extends net.minecraftforge.eventbus.api.event.InheritableEvent {
    EventBus<ClientPlayerNetworkEvent> BUS=new CommandBus<>();
    MultiPlayerGameMode getMultiPlayerGameMode(); LocalPlayer getPlayer(); Connection getConnection();
    record LoggingIn(MultiPlayerGameMode getMultiPlayerGameMode,LocalPlayer getPlayer,Connection getConnection) implements ClientPlayerNetworkEvent {public static final EventBus<LoggingIn> BUS=new CommandBus<>();}
    record LoggingOut(MultiPlayerGameMode getMultiPlayerGameMode,LocalPlayer getPlayer,Connection getConnection) implements ClientPlayerNetworkEvent {public static final EventBus<LoggingOut> BUS=new CommandBus<>();}
}
