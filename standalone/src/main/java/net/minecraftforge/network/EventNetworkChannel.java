package net.minecraftforge.network;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import io.netty.buffer.Unpooled;
import mc.unity.core.PlayNetwork;
import net.minecraft.network.*;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraftforge.event.network.CustomPayloadEvent;

/** Raw payload channels use the same bounded play codec and peer negotiation as typed channels. */
public final class EventNetworkChannel extends Channel<FriendlyByteBuf> {
    private final CustomPacketPayload.Type<Raw> type;
    private final List<Consumer<CustomPayloadEvent>> listeners=new CopyOnWriteArrayList<>();
    private record Raw(CustomPacketPayload.Type<Raw> type,byte[] bytes) implements CustomPacketPayload {}
    EventNetworkChannel(Identifier id,int version,VersionTest accepts,boolean optional){
        type=new CustomPacketPayload.Type<>(id);
        PlayNetwork.beforeFreeze(()->{
            if(!accepts.accepts(VersionTest.Status.PRESENT,version))throw new IllegalArgumentException("Local protocol rejected by "+id);
            boolean opt=optional || (accepts.accepts(VersionTest.Status.MISSING,0)&&accepts.accepts(VersionTest.Status.VANILLA,0));
            var codec=new StreamCodec<RegistryFriendlyByteBuf,Raw>(){
                public Raw decode(RegistryFriendlyByteBuf b){byte[] data=new byte[b.readableBytes()];b.readBytes(data);return new Raw(type,data);}
                public void encode(RegistryFriendlyByteBuf b,Raw packet){b.writeBytes(packet.bytes);}
            };
            for(var flow:PacketFlow.values())PlayNetwork.register(id,Integer.toString(version),flow,type,codec,(packet,ctx)->{
                var context=new CustomPayloadEvent.Context(ctx);
                for(var listener:listeners){
                    var buffer=new FriendlyByteBuf(Unpooled.wrappedBuffer(packet.bytes));
                    try{listener.accept(new CustomPayloadEvent(id,null,buffer,context,-1));}finally{buffer.release();}
                }
            },false,opt);
        });
    }
    public boolean isRemotePresent(Connection peer){return PlayNetwork.hasChannel(peer,type);}
    public EventNetworkChannel addListener(Consumer<CustomPayloadEvent> listener){listeners.add(Objects.requireNonNull(listener));return this;}
    protected CustomPacketPayload checked(FriendlyByteBuf bytes,PacketFlow direction){
        if(bytes.readableBytes()>1048576)throw new IllegalArgumentException("Oversized play payload");
        byte[] copy=new byte[bytes.readableBytes()];bytes.getBytes(bytes.readerIndex(),copy);
        var result=new Raw(type,copy);PlayNetwork.check(type.id(),result,direction);return result;
    }
    public void encode(FriendlyByteBuf out,FriendlyByteBuf message){out.writeBytes(message.slice());}
}
