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
        System.out.println("NETWORK_CHECKS "+checks);
    }
}
