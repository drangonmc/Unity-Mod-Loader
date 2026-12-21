package mc.unity.client;
import mc.unity.adapter.fabric.LoaderView;
import mc.unity.adapter.forge.CommandBus;
import mc.unity.adapter.neoforge.NeoBus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class ConnectionEvents {
    public static void started(Minecraft game){
        if(NeoBus.clientEvent(net.neoforged.neoforge.client.event.lifecycle.ClientStartedEvent.class))
            NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.lifecycle.ClientStartedEvent(game));
    }
    public static void input(net.minecraft.client.player.LocalPlayer player){
        if(NeoBus.clientEvent(net.neoforged.neoforge.client.event.MovementInputUpdateEvent.class))
            NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.MovementInputUpdateEvent(player,player.input));
    }
    public static void cloned(net.minecraft.world.entity.Entity entity,net.minecraft.client.player.LocalPlayer old){
        if(entity instanceof net.minecraft.client.player.LocalPlayer player && NeoBus.clientEvent(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.Clone.class))
            NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.Clone(Minecraft.getInstance().gameMode,old,player,player.connection.getConnection()));
    }
    public static void init(ClientPacketListener handler){
        if(!LoaderView.upstream())ClientPlayConnectionEvents.INIT.invoker().onPlayInit(handler,Minecraft.getInstance());
    }
    public static void login(){
        var mc=Minecraft.getInstance();var p=mc.player;var c=p.connection.getConnection();
        var event=new ClientPlayerNetworkEvent.LoggingIn(mc.gameMode,p,c);
        ((CommandBus<ClientPlayerNetworkEvent>)ClientPlayerNetworkEvent.BUS).dispatch(event);
        ((CommandBus<ClientPlayerNetworkEvent.LoggingIn>)ClientPlayerNetworkEvent.LoggingIn.BUS).dispatch(event);
        if(NeoBus.clientEvent(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.class) || NeoBus.clientEvent(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingIn.class))
            NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingIn(mc.gameMode,p,c));
    }
    public static void ready(ClientPacketListener handler){
        if(!LoaderView.upstream())ClientPlayConnectionEvents.JOIN.invoker().onPlayReady(handler,net.fabricmc.fabric.api.networking.v1.PacketSender.play(handler.getConnection()),Minecraft.getInstance());
    }
    public static void logout(){
        var mc=Minecraft.getInstance();var p=mc.player;
        if(p==null || mc.gameMode==null)return;
        var c=p.connection.getConnection();var event=new ClientPlayerNetworkEvent.LoggingOut(mc.gameMode,p,c);
        ((CommandBus<ClientPlayerNetworkEvent>)ClientPlayerNetworkEvent.BUS).dispatch(event);
        ((CommandBus<ClientPlayerNetworkEvent.LoggingOut>)ClientPlayerNetworkEvent.LoggingOut.BUS).dispatch(event);
        if(NeoBus.clientEvent(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.class) || NeoBus.clientEvent(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut.class))
            NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut(mc.gameMode,p,c));
        if(!LoaderView.upstream())ClientPlayConnectionEvents.DISCONNECT.invoker().onPlayDisconnect(p.connection,mc);
    }
    public static void clear(){
        if(!LoaderView.upstream())mc.unity.client.Keys.clear();
        ((CommandBus<?>)ClientPlayerNetworkEvent.BUS).clear();((CommandBus<?>)ClientPlayerNetworkEvent.LoggingIn.BUS).clear();((CommandBus<?>)ClientPlayerNetworkEvent.LoggingOut.BUS).clear();
    }
}
