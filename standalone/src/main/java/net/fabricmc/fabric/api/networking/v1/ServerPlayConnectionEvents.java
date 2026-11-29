package net.fabricmc.fabric.api.networking.v1;
import mc.unity.adapter.fabric.SessionEvent;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
public final class ServerPlayConnectionEvents {
    public interface Join {void onPlayReady(ServerGamePacketListenerImpl h,PacketSender sender,MinecraftServer server);}
    public static final Event<Join> JOIN=new SessionEvent<>(Join.class,list->(h,sender,server)->{for(var listener:list)listener.onPlayReady(h,sender,server);});
    public interface Init {void onPlayInit(ServerGamePacketListenerImpl h,MinecraftServer server);}
    public static final Event<Init> INIT=new SessionEvent<>(Init.class,list->(h,server)->{for(var listener:list)listener.onPlayInit(h,server);});
    public interface Disconnect {void onPlayDisconnect(ServerGamePacketListenerImpl h,MinecraftServer server);}
    public static final Event<Disconnect> DISCONNECT=new SessionEvent<>(Disconnect.class,list->(h,server)->{for(var listener:list)listener.onPlayDisconnect(h,server);});
}
