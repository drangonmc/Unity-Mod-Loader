package mc.unity.adapter.fabric;

import io.netty.buffer.Unpooled;
import java.util.*;
import mc.unity.core.PlayNetwork;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.item.crafting.*;

/** Negotiate each declared serializer independently and publish each reload as a single client snapshot. */
public final class LightRecipes {
    private static final int BATCH_BYTES=900_000;
    public static final int LIMIT=Math.clamp(Integer.getInteger("mc.unity.lightRecipeLimit",65_536),1,1_048_576);
    private static final Set<RecipeSerializer<?>> requested=Collections.newSetFromMap(new IdentityHashMap<>());
    private record Group(RecipeSerializer<?> serializer,CustomPacketPayload.Type<Batch> channel){}
    private record Batch(CustomPacketPayload.Type<Batch> type,boolean first,boolean last,byte[] wire,List<RecipeHolder<?>> decoded) implements CustomPacketPayload {}
    private static volatile List<Group> groups=List.of();
    private static boolean frozen;

    public static synchronized void register(RecipeSerializer<?> serializer){
        Objects.requireNonNull(Objects.requireNonNull(serializer).streamCodec(),"Missing recipe stream codec");
        if(frozen && !requested.contains(serializer))throw new IllegalStateException("Recipe serializer registered after login negotiation");
        requested.add(serializer);
    }
    public static synchronized void freeze(){
        var next=new ArrayList<Group>();
        for(var serializer:requested){
            var key=Objects.requireNonNull(BuiltInRegistries.RECIPE_SERIALIZER.getKey(serializer),"Unregistered recipe serializer");
            var id=Identifier.fromNamespaceAndPath("unity","fabric_recipes/"+key.getNamespace()+"/"+key.getPath());
            var channel=new CustomPacketPayload.Type<Batch>(id);
            var codec=new StreamCodec<RegistryFriendlyByteBuf,Batch>(){
                public void encode(RegistryFriendlyByteBuf buf,Batch value){buf.writeBoolean(value.first);buf.writeBoolean(value.last);buf.writeBytes(value.wire);}
                public Batch decode(RegistryFriendlyByteBuf buf){
                    boolean first=buf.readBoolean(),last=buf.readBoolean();var values=new ArrayList<RecipeHolder<?>>();
                    while(buf.isReadable()){
                        if(values.size()==LIMIT)throw new IllegalArgumentException("Too many recipes");
                        var record=RecipeHolder.STREAM_CODEC.decode(buf);
                        if(record.value().getSerializer()!=serializer)throw new IllegalArgumentException("Wrong serializer on "+id);
                        values.add(record);
                    }
                    return new Batch(channel,first,last,null,List.copyOf(values));
                }
            };
            PlayNetwork.registerOptionalService(id,"1",PacketFlow.CLIENTBOUND,channel,codec,(b,ctx)->mc.unity.client.LightRecipeClient.accept(ctx.connection(),b.first,b.last,b.decoded),true);
            next.add(new Group(serializer,channel));
        }
        next.sort(Comparator.comparing(g->g.channel.id()));groups=List.copyOf(next);frozen=true;
    }
    private static List<byte[]> encode(List<RecipeHolder<?>> records,RegistryAccess access){
        var batches=new ArrayList<byte[]>();var batch=new java.io.ByteArrayOutputStream();
        var raw=Unpooled.buffer(256,1048500);
        try{
            var buf=new RegistryFriendlyByteBuf(raw,access);
            for(var recipe:records){
                buf.clear();RecipeHolder.STREAM_CODEC.encode(buf,recipe);int n=buf.readableBytes();
                if(batch.size()>0 && batch.size()+n>BATCH_BYTES){batches.add(batch.toByteArray());batch.reset();}
                byte[] item=new byte[n];buf.readBytes(item);batch.writeBytes(item);
            }
            batches.add(batch.toByteArray());return batches;
        }finally{raw.release();}
    }
    public static void send(PlayerList list,ServerPlayer target){
        var available=groups;if(available.isEmpty())return;
        var prepared=new IdentityHashMap<Group,List<byte[]>>();
        Map<RecipeSerializer<?>,List<RecipeHolder<?>>> recipes=null;
        for(var player:target==null?list.getPlayers():List.of(target)){
            var peer=(PlayNetwork.Peer)player.connection;
            var shared=available.stream().filter(g->peer.hasChannel(g.channel)).toList();
            if(shared.isEmpty())continue;
            if(recipes==null){
                recipes=new IdentityHashMap<>();
                for(var group:available)recipes.put(group.serializer,new ArrayList<>());
                for(var holder:list.getServer().getRecipeManager().getRecipes()){
                    var matching=recipes.get(holder.value().getSerializer());
                    if(matching!=null)matching.add(holder);
                }
            }
            long count=0;for(var group:shared)count+=recipes.get(group.serializer).size();
            if(count>LIMIT){
                com.mojang.logging.LogUtils.getLogger().warn("Light Fabric recipe snapshot for {} has {} entries (limit {}); clearing synchronized recipes", player.getPlainTextName(),count,LIMIT);
                player.connection.send(new ClientboundCustomPayloadPacket(new Batch(shared.getFirst().channel,true,true,new byte[0],null)));
                continue;
            }
            for(int i=0;i<shared.size();i++){
                var group=shared.get(i);
                var records=recipes.get(group.serializer);
                var chunks=prepared.computeIfAbsent(group,g->encode(records,list.getServer().registryAccess()));
                for(int j=0;j<chunks.size();j++)player.connection.send(new ClientboundCustomPayloadPacket(
                    new Batch(group.channel,i==0 && j==0,i+1==shared.size() && j+1==chunks.size(),chunks.get(j),null)));
            }
        }
    }
    public static synchronized void clear(){requested.clear();groups=List.of();frozen=false;}
}
