package net.neoforged.neoforge.client.event;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.Connection;
public abstract class ClientPlayerNetworkEvent extends net.neoforged.bus.api.Event{
    private final MultiPlayerGameMode mode; private final LocalPlayer player; private final Connection connection;
    protected ClientPlayerNetworkEvent(MultiPlayerGameMode mode,LocalPlayer player,Connection connection){this.mode=mode;this.player=player;this.connection=connection;}
    public MultiPlayerGameMode getMultiPlayerGameMode(){return mode;}public LocalPlayer getPlayer(){return player;}public Connection getConnection(){return connection;}
    public static class LoggingIn extends ClientPlayerNetworkEvent {public LoggingIn(MultiPlayerGameMode mode,LocalPlayer p,Connection c){super(mode,p,c);}}
    public static class LoggingOut extends ClientPlayerNetworkEvent {public LoggingOut(MultiPlayerGameMode mode,LocalPlayer p,Connection c){super(mode,p,c);}}
}
