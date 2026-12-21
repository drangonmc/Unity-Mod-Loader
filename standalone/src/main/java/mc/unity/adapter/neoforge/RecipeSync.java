package mc.unity.adapter.neoforge;
import java.util.*;
import mc.unity.core.PlayNetwork;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.players.PlayerList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.payload.RecipeContentPayload;
public final class RecipeSync {
    private static boolean registered;
    public static void install() {
        if(registered)return;
        var type=RecipeContentPayload.TYPE;
        PlayNetwork.registerOptionalService(type.id(),"1",PacketFlow.CLIENTBOUND,type,RecipeContentPayload.STREAM_CODEC,(data,ctx)->{
            var recipes=RecipeMap.create(data.recipes());
            NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.RecipesReceivedEvent(data.recipeTypes(),recipes));
        },true);
        registered=true;
    }
    public static OnDatapackSyncEvent event(PlayerList list,ServerPlayer player) {
        var forge=net.minecraftforge.event.OnDatapackSyncEvent.BUS;
        if(forge.hasListeners())forge.post(new net.minecraftforge.event.OnDatapackSyncEvent(list,player));
        mc.unity.adapter.fabric.LightRecipes.send(list,player);
        if(!NeoBus.clientEvent(OnDatapackSyncEvent.class))return null;
        return NeoForge.EVENT_BUS.post(new OnDatapackSyncEvent(list,player));
    }
    public static void send(OnDatapackSyncEvent event){
        if(event==null)return;
        var types=event.getRecipeTypesToSend();
        if(types.isEmpty())return;
        var peers=event.getRelevantPlayers()
            .filter(player->((PlayNetwork.Peer)player.connection).hasChannel(RecipeContentPayload.TYPE)).toList();
        if(peers.isEmpty())return;
        var manager=event.getPlayerList().getServer().getRecipeManager();
        var recipes=manager.getRecipes().stream().filter(r->types.contains(r.value().getType())).toList();
        var packet=new ClientboundCustomPayloadPacket(new RecipeContentPayload(Set.copyOf(types),recipes));
        peers.forEach(player->player.connection.send(packet));
    }
    public static void clear(){registered=false;((mc.unity.adapter.forge.CommandBus<?>)net.minecraftforge.event.OnDatapackSyncEvent.BUS).clear();}
}
