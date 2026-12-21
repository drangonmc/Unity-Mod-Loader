package mc.unity.core;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public final class FabricNetworkChecks {
    record Data(int i) implements CustomPacketPayload {
        static final Type<Data> ID=new Type<>(Identifier.parse("qa:channel"));
        public Type<Data> type(){return ID;}
    }
    private static final class CustomBuffer extends RegistryFriendlyByteBuf implements PayloadBuffers.Decorated {
        final Object session;
        java.util.function.Function<io.netty.buffer.ByteBuf,RegistryFriendlyByteBuf> factory;
        CustomBuffer(io.netty.buffer.ByteBuf raw,Object session){super(raw,net.minecraft.core.RegistryAccess.EMPTY);this.session=session;}
        public java.util.function.Function<io.netty.buffer.ByteBuf,RegistryFriendlyByteBuf> unityDecorator(){return factory;}
        public void unityDecorator(java.util.function.Function<io.netty.buffer.ByteBuf,RegistryFriendlyByteBuf> value){factory=value;}
    }
    private static void decorators(){
        Object first=new Object(),second=new Object();
        for(Object session:List.of(first,second)){
            var raw=io.netty.buffer.Unpooled.buffer();
            try{
                var buffer=PayloadBuffers.remember(buf->new CustomBuffer(buf,session)).apply(raw);
                buffer.writeByte(119);
                try{PayloadBuffers.write(buffer,Data.ID.id(),8,body->body.writeZero(9));throw new AssertionError("body overflow");}
                catch(IllegalArgumentException expected){check(buffer.writerIndex()==1);}
                PayloadBuffers.write(buffer,Data.ID.id(),8,body->{
                    check(body instanceof CustomBuffer decorated && decorated.session==session && decorated!=buffer);
                    body.writeLong(121);
                });
                check(buffer.readByte()==119 && buffer.readIdentifier().equals(Data.ID.id()) && buffer.readLong()==121 && !buffer.isReadable());
            }finally{raw.release();}
        }
    }
    private static int checks;
    private static void check(boolean c){if(!c)throw new AssertionError("check "+checks);checks++;}
    public static void main(String[] args){
        var flow=PacketFlow.CLIENTBOUND;
        var one=new Connection(flow);
        var two=new Connection(flow);
        PlayNetwork.endpoint(flow,Data.ID,StreamCodec.<RegistryFriendlyByteBuf,Data>of((buf,p)->buf.writeInt(p.i()),buf->new Data(buf.readInt())));
        var target=PlayNetwork.receiver(flow,Data.ID);
        var global=new AtomicInteger();
        var local=new AtomicInteger();
        check(target.bind(global,(value,ctx)->global.addAndGet(value.i())));
        PlayNetwork.manifest();
        var offers=PlayNetwork.offers(flow);
        PlayNetwork.agree(one,offers);PlayNetwork.agree(two,offers);
        check(!target.bind(one,local,(v,c)->{}));
        check(target.unbind(one)==global);
        check(PlayNetwork.received(one,flow).isEmpty() && PlayNetwork.received(two,flow).equals(Set.of(Data.ID.id())));
        check(target.bind(one,local,(v,c)->local.addAndGet(v.i())));
        check(PlayNetwork.received(one,flow).contains(Data.ID.id()));
        target.accept(new Data(2),new PlayNetwork.Context(one,(net.minecraft.server.level.ServerPlayer)null,null));
        target.accept(new Data(3),new PlayNetwork.Context(two,(net.minecraft.server.level.ServerPlayer)null,null));
        check(local.get()==2 && global.get()==3);
        check(target.unbind()==global);
        check(!PlayNetwork.received(two,flow).contains(Data.ID.id()));
        check(target.unbind(one)==local);
        check(target.bind(one,local,(v,c)->{}));
        PlayNetwork.forget(one);
        check(!PlayNetwork.received(one,flow).contains(Data.ID.id()));
        check(target.bind(global,(v,c)->{}));
        check(PlayNetwork.offers(flow).equals(offers));
        PlayNetwork.clear();
        var codec=StreamCodec.<RegistryFriendlyByteBuf,Data>of((buf,p)->buf.writeInt(p.i()),buf->new Data(buf.readInt()));
        var before=PlayNetwork.manifest();
        try{PlayNetwork.endpoint(flow,Data.ID,codec);throw new AssertionError("unguarded registration");}
        catch(IllegalStateException expected){check(true);}
        try{
            PlayNetwork.duringClientInitialization(()->{
                PlayNetwork.endpoint(flow,Data.ID,codec);
                PlayNetwork.endpoint(flow,Data.ID,codec);
            });
            throw new AssertionError("duplicate accepted");
        }catch(IllegalArgumentException expected){check(true);}
        PlayNetwork.duringClientInitialization(()->{
            PlayNetwork.endpoint(flow,Data.ID,codec);
            PlayNetwork.receiver(flow,Data.ID).bind(global,(v,c)->{});
            try{PlayNetwork.register(Identifier.parse("qa:other"),"1",PacketFlow.SERVERBOUND,Data.ID,codec,(v,c)->{},true);throw new AssertionError();}
            catch(IllegalStateException expected){check(true);}
        });
        check(before.equals(PlayNetwork.manifest()));
        check(PlayNetwork.offers(flow).equals(offers));
        try{PlayNetwork.duringClientInitialization(()->{});throw new AssertionError("reopened after negotiation");}
        catch(IllegalStateException expected){check(true);}
        PlayNetwork.clear();
        var config=net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundConfiguration();
        var configCodec=StreamCodec.<net.minecraft.network.FriendlyByteBuf,Data>of((buf,d)->buf.writeInt(d.i()),buf->new Data(buf.readInt()));
        config.register(Data.ID,configCodec);
        try{config.register(Data.ID,configCodec);throw new AssertionError("duplicate configuration accepted");}
        catch(IllegalArgumentException expected){check(true);}
        ConfigurationNetwork.clear();
        decorators();
        System.out.println("NETWORK_CHECKS "+checks);
    }
}
