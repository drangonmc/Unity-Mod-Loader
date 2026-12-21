package net.minecraftforge.network;

import java.util.*;
import java.util.function.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import mc.unity.core.PlayNetwork;
import net.minecraft.network.*;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraftforge.event.network.CustomPayloadEvent.Context;

/** Play messages use a Forge discriminator inside one custom payload per channel. */
public final class SimpleChannel extends Channel<Object> {
    private record Message(int id,Class<?> klass,PacketFlow flow,BiConsumer<Object,FriendlyByteBuf> encode,
                           Function<FriendlyByteBuf,Object> decode,BiConsumer<Object,Context> handle,boolean main){}
    private record Envelope(CustomPacketPayload.Type<Envelope> type,Message entry,Object value)
        implements CustomPacketPayload, PlayNetwork.ThreadPolicy {
        public boolean onMain(){return entry.main;}
    }
    @Override public boolean isRemotePresent(Connection peer){return PlayNetwork.hasChannel(peer,payload);}
    private final Identifier name;
    private final int version;
    private final VersionTest accepted;
    private final CustomPacketPayload.Type<Envelope> payload;
    private final Map<Integer,Message> byId=new TreeMap<>();
    private final Map<Class<?>,Message> byClass=new HashMap<>();
    private int next;private boolean built;
    SimpleChannel(Identifier name,int version,VersionTest accepted){this.accepted=accepted;this.name=name;this.version=version;payload=new CustomPacketPayload.Type<>(name);PlayNetwork.beforeFreeze(this::publish);}
    public <M> MessageBuilder<M,FriendlyByteBuf> messageBuilder(Class<M> klass){return messageBuilder(klass,next);}
    public <M> MessageBuilder<M,FriendlyByteBuf> messageBuilder(Class<M> klass,int id){return new MessageBuilder<>(this,klass,id);}
    public <M> MessageBuilder<M,FriendlyByteBuf> messageBuilder(Class<M> klass,int id,NetworkDirection<?> direction){return messageBuilder(klass,id).direction(direction.direction());}
    public synchronized SimpleChannel build(){built=true;return this;}
    public net.minecraftforge.network.simple.SimpleProtocol<RegistryFriendlyByteBuf,Object> play(){
        return new PlayFlow(null);
    }
    private final class PlayFlow implements net.minecraftforge.network.simple.SimpleFlow<RegistryFriendlyByteBuf,Object>{
        private final PacketFlow direction;
        PlayFlow(PacketFlow direction){this.direction=direction;}
        public PlayFlow flow(PacketFlow flow){return new PlayFlow(flow);}
        public <M> PlayFlow add(Class<M> type,StreamCodec<RegistryFriendlyByteBuf,M> codec,BiConsumer<M,Context> handler){
            return register(type,codec,handler,false);
        }
        public <M> PlayFlow addMain(Class<M> type,StreamCodec<RegistryFriendlyByteBuf,M> codec,BiConsumer<M,Context> handler){
            return register(type,codec,handler,true);
        }
        private <M> PlayFlow register(Class<M> type,StreamCodec<RegistryFriendlyByteBuf,M> codec,BiConsumer<M,Context> handler,boolean main){
            Objects.requireNonNull(codec);Objects.requireNonNull(handler);Objects.requireNonNull(type);
            synchronized(SimpleChannel.this){
                SimpleChannel.this.add(new Message(next,type,direction,(message,buf)->codec.encode((RegistryFriendlyByteBuf)buf,type.cast(message)),
                    buf->codec.decode((RegistryFriendlyByteBuf)buf),(message,ctx)->handler.accept(type.cast(message),ctx),main));
            }
            return this;
        }
        public SimpleChannel build(){return SimpleChannel.this.build();}
    }
    private synchronized void add(Message entry){
        if(built || entry.id<0 || byId.containsKey(entry.id) || byClass.containsKey(entry.klass))throw new IllegalArgumentException("Invalid or duplicate message in "+name+": "+entry.id);
        byId.put(entry.id,entry);byClass.put(entry.klass,entry);while(byId.containsKey(next))next++;
    }
    private synchronized void publish(){
        built=true;
        var schema=new StringBuilder();
        for(var entry:byId.values())schema.append(entry.id).append(' ').append(entry.klass.getName()).append(' ').append(entry.flow).append('\n');
        String hash;
        try{hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(schema.toString().getBytes(StandardCharsets.UTF_8)));}
        catch(java.security.NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
        if(!accepted.accepts(VersionTest.Status.PRESENT,version))throw new IllegalArgumentException("Local channel version rejected by "+name);
        boolean optional=accepted.accepts(VersionTest.Status.MISSING,0) && accepted.accepts(VersionTest.Status.VANILLA,0);
        for(var flow:PacketFlow.values()){
            if(byId.values().stream().noneMatch(m->m.flow==null || m.flow==flow))continue;
            StreamCodec<RegistryFriendlyByteBuf,Envelope> codec=new StreamCodec<>(){
                public void encode(RegistryFriendlyByteBuf buf,Envelope msg){checkFlow(msg.entry,flow);buf.writeVarInt(msg.entry.id);msg.entry.encode.accept(msg.value,buf);}
                public Envelope decode(RegistryFriendlyByteBuf buf){
                    var entry=byId.get(buf.readVarInt());checkFlow(entry,flow);
                    var value=entry.klass.cast(Objects.requireNonNull(entry.decode.apply(buf)));
                    return new Envelope(payload,entry,value);
                }
            };
            PlayNetwork.register(name,version+"-"+hash,flow,payload,codec,(msg,ctx)->{
                var context=new Context(ctx);msg.entry.handle.accept(msg.value,context);
                if(msg.entry.main)context.setPacketHandled(true);
            },false,optional);
        }
    }
    private void checkFlow(Message entry,PacketFlow flow){
        if(entry==null || entry.flow!=null && entry.flow!=flow)throw new IllegalArgumentException("Unregistered "+flow+" message on "+name);
    }
    protected CustomPacketPayload checked(Object message,PacketFlow flow){
        var spec=byClass.get(message.getClass());checkFlow(spec,flow);return new Envelope(payload,spec,message);
    }

    public static final class MessageBuilder<M,B extends FriendlyByteBuf>{
        private final SimpleChannel channel;private final Class<M> type;private final int id;
        private BiConsumer<M,B> encoder;private Function<B,M> decoder;private PacketFlow flow;private BiConsumer<M,Context> receiver;private boolean main;
        private MessageBuilder(SimpleChannel channel,Class<M> type,int id){this.channel=channel;this.type=Objects.requireNonNull(type);this.id=id;}
        public MessageBuilder<M,B> direction(PacketFlow value){flow=Objects.requireNonNull(value);return this;}
        public MessageBuilder<M,B> encoder(BiConsumer<M,B> value){encoder=Objects.requireNonNull(value);return this;}
        public MessageBuilder<M,B> decoder(Function<B,M> value){decoder=Objects.requireNonNull(value);return this;}
        public MessageBuilder<M,B> codec(StreamCodec<B,M> codec){encoder=(msg,b)->codec.encode(b,msg);decoder=codec::decode;return this;}
        public MessageBuilder<M,B> consumerNetworkThread(BiConsumer<M,Context> value){main=false;receiver=Objects.requireNonNull(value);return this;}
        public MessageBuilder<M,B> consumerMainThread(BiConsumer<M,Context> value){main=true;receiver=Objects.requireNonNull(value);return this;}
        @SuppressWarnings("unchecked") public SimpleChannel add(){
            var enc=Objects.requireNonNull(encoder,"encoder");var dec=Objects.requireNonNull(decoder,"decoder");var handler=Objects.requireNonNull(receiver,"handler");
            channel.add(new Message(id,type,flow,(m,b)->enc.accept(type.cast(m),(B)b),b->dec.apply((B)b),(m,c)->handler.accept(type.cast(m),c),main));return channel;
        }
    }
}
