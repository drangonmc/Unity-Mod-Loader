package net.fabricmc.fabric.api.client.networking.v1;
import mc.unity.adapter.fabric.SessionEvent;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
public final class ClientPlayConnectionEvents {
    public interface Init {void onPlayInit(ClientPacketListener handler,Minecraft client);}
    public interface Join {void onPlayReady(ClientPacketListener handler,PacketSender sender,Minecraft client);}
    public interface Disconnect {void onPlayDisconnect(ClientPacketListener handler,Minecraft client);}
    public static final Event<Init> INIT=new SessionEvent<>(Init.class,ls->(h,c)->{for(var f:ls)f.onPlayInit(h,c);});
    public static final Event<Join> JOIN=new SessionEvent<>(Join.class,ls->(h,s,c)->{for(var f:ls)f.onPlayReady(h,s,c);});
    public static final Event<Disconnect> DISCONNECT=new SessionEvent<>(Disconnect.class,ls->(h,c)->{for(var f:ls)f.onPlayDisconnect(h,c);});
}
