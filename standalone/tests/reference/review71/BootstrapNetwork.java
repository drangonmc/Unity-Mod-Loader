package mc.unity.core;

import io.netty.buffer.Unpooled;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.network.*;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.*;
import net.minecraft.network.protocol.common.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.login.*;
import net.minecraft.network.protocol.login.custom.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;

/** In-process codec and state probes. All packet send methods are intercepted by the recording connection. */
public final class BootstrapNetwork {
    private record Marker(CustomPacketPayload.Type<Marker> type) implements CustomPacketPayload {}
    private static final class Local extends Connection {
        final List<Packet<?>> sent=new CopyOnWriteArrayList<>();
        Local(){super(PacketFlow.CLIENTBOUND);}
        @Override public void send(Packet<?> packet){sent.add(packet);}
        @Override public boolean isMemoryConnection(){return false;}
    }
    private static void require(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private static Method method(String name,Class<?>... signature)throws Exception{
        var method=ConfigurationNetwork.class.getDeclaredMethod(name,signature);
        method.setAccessible(true);return method;
    }
    private static ConfigurationNetwork.State state(String stage)throws Exception{
        var state=new ConfigurationNetwork.State();
        Field f=ConfigurationNetwork.State.class.getDeclaredField("stage");
        f.setAccessible(true);
        for(Object value:f.getType().getEnumConstants())if(value.toString().equals(stage))f.set(state,value);
        require(f.get(state).toString().equals(stage),"unknown stage");
        return state;
    }
    private interface Checked {void run()throws Exception;}
    private static void rejects(Checked test)throws Exception{
        try{test.run();throw new AssertionError("Expected invalid input rejection");}
        catch(IllegalArgumentException | IllegalStateException expected){}
        catch(InvocationTargetException failure){
            if(!(failure.getCause() instanceof IllegalArgumentException || failure.getCause() instanceof IllegalStateException))throw failure;
        }
    }
    @SuppressWarnings({"rawtypes","unchecked"})
    private static void channels()throws Exception{
        var id=new CustomPacketPayload.Type<Marker>(Identifier.parse("probe:configuration"));
        ConfigurationNetwork.type(PacketFlow.SERVERBOUND,id,StreamCodec.unit(new Marker(id)),"1",true);
        var notice=Class.forName("mc.unity.core.ConfigurationNetwork$Channels");
        var fragment=Class.forName("mc.unity.core.ConfigurationNetwork$Fragment");
        var constructor=notice.getDeclaredConstructor(int.class,Map.class,Map.class);
        constructor.setAccessible(true);
        var parts=method("parts",PacketFlow.class,notice);
        var assemble=method("assemble",ConfigurationNetwork.State.class,fragment);
        StreamCodec codec=ConfigurationNetwork.serverbound(ServerboundCustomPayloadPacket.STREAM_CODEC);
        var large=new TreeMap<Identifier,String>();
        for(int i=0;i<256;i++)large.put(Identifier.parse("probe:channel_"+i),"a".repeat(122)+i);
        var sample=constructor.newInstance(2,large,large);
        List<?> wire=(List<?>)parts.invoke(null,PacketFlow.SERVERBOUND,sample);
        require(wire.size()>1,"oversize advertisement did not split");
        var state=state("READY");
        int largest=0;
        Object result=null;
        var decoded=new ArrayList<Object>();
        for(var raw:wire){
            var buffer=new FriendlyByteBuf(Unpooled.buffer());
            try {
                codec.encode(buffer,new ServerboundCustomPayloadPacket((CustomPacketPayload)raw));
                int size=buffer.readableBytes();largest=Math.max(largest,size);
                require(size<=32767,"oversize individual packet");
                var payload=((ServerboundCustomPayloadPacket)codec.decode(buffer)).payload();
                require(!buffer.isReadable() && result==null,"premature dispatch or trailing payload");
                decoded.add(payload);
                result=assemble.invoke(null,state,payload);
            } finally {buffer.release();}
        }
        require(sample.equals(result),"reassembled maps/versions differ");
        rejects(()->assemble.invoke(null,state("READY"),decoded.getLast()));
        rejects(()->assemble.invoke(null,state("CONFIRMING"),decoded.getFirst()));
        var repeated=state("READY");
        assemble.invoke(null,repeated,decoded.getFirst());
        rejects(()->assemble.invoke(null,repeated,decoded.getFirst()));
        var pending=state("READY");assemble.invoke(null,pending,decoded.getFirst());
        method("reset",ConfigurationNetwork.State.class).invoke(null,pending);
        var field=ConfigurationNetwork.State.class.getDeclaredField("assembly");field.setAccessible(true);
        require(field.get(pending)==null,"close retained unfinished fragments");
        var bounds=method("checkFragment",int.class,int.class,int.class);
        rejects(()->bounds.invoke(null,1048577,0,32700));
        rejects(()->bounds.invoke(null,65000,-1,4));
        rejects(()->bounds.invoke(null,65000,0,10));
        var small=(CustomPacketPayload)constructor.newInstance(1,Map.of(id.id(),"1"),Map.of());
        var original=(List<?>)parts.invoke(null,PacketFlow.SERVERBOUND,small);
        require(original.size()==1 && original.getFirst()==small,"small control advertisement changed");
        var actual=new FriendlyByteBuf(Unpooled.buffer());var prior=new FriendlyByteBuf(Unpooled.buffer());
        try{
            codec.encode(actual,new ServerboundCustomPayloadPacket(small));
            prior.writeIdentifier(Identifier.parse("unity:configuration_channels"));
            prior.writeByte(1);prior.writeVarInt(1);prior.writeIdentifier(id.id());prior.writeUtf("1",128);prior.writeVarInt(0);
            require(prior.equals(actual),"legacy wire mismatch");
            require(((ServerboundCustomPayloadPacket)codec.decode(prior)).payload().equals(small),"legacy decoder mismatch");
        }finally{actual.release();prior.release();ConfigurationNetwork.clear();}
        System.out.println("PASS config mappings=512 frames="+wire.size()+" maxPacket="+largest+" legacyBytesIdentical=true");
    }
    private static ClientboundCustomQueryPacket query(int id,String path){
        return new ClientboundCustomQueryPacket(id,new DiscardedQueryPayload(Identifier.parse("unity:"+path)));
    }
    private static void login()throws Exception{
        var valid=query(LoginSync.TX,"registry/"+"0".repeat(64));
        var mismatch=query(LoginSync.TX,"registry/"+"e".repeat(64));
        var diagnostic=query(LoginSync.TX_DIFF,"registry_diff/v1");
        var a=new Local();var b=new Local();
        require(!LoginSync.query(a,diagnostic) && a.sent.isEmpty(),"unsolicited diagnostic");
        require(LoginSync.query(a,valid) && !LoginSync.query(a,diagnostic) && a.sent.size()==1,"accepted login disclosure");
        LoginSync.forget(a);
        require(LoginSync.query(a,mismatch) && !LoginSync.query(b,diagnostic),"wrong diagnostic peer");
        var claimed=new AtomicInteger();
        try(var pool=Executors.newFixedThreadPool(8)){
            var jobs=new ArrayList<Future<?>>();
            for(int i=0;i<64;i++)jobs.add(pool.submit(()->{if(LoginSync.query(a,diagnostic))claimed.incrementAndGet();}));
            for(var job:jobs)job.get();
        }
        require(claimed.get()==1 && a.sent.size()==3 && b.sent.isEmpty(),"replayed diagnostic");
        require(((ServerboundCustomQueryAnswerPacket)a.sent.getLast()).transactionId()==LoginSync.TX_DIFF,"reused transaction ID");
        LoginSync.forget(a);
        require(LoginSync.query(a,mismatch),"no diagnostic opportunity");
        LoginSync.forget(a);
        require(!LoginSync.query(a,diagnostic),"disclosed after disconnect");
        require(LoginSync.query(a,mismatch),"no expiry probe");
        var expiry=LoginSync.class.getDeclaredField("clientDiagnostics");expiry.setAccessible(true);
        @SuppressWarnings("unchecked") var deadlines=(Map<Connection,Long>)expiry.get(null);
        deadlines.put(a,System.nanoTime()-1);
        require(!LoginSync.query(a,diagnostic),"disclosed after deadline");
        var pending=Class.forName("mc.unity.core.LoginSync$Pending");
        var constructor=pending.getDeclaredConstructor(Runnable.class);constructor.setAccessible(true);
        var decision=constructor.newInstance((Runnable)()->{});
        var consume=pending.getDeclaredMethod("consume");consume.setAccessible(true);
        var counter=new AtomicInteger();
        try(var pool=Executors.newFixedThreadPool(8)){
            var jobs=new ArrayList<Future<?>>();
            for(int i=0;i<64;i++)jobs.add(pool.submit(()->{if((boolean)consume.invoke(decision))counter.incrementAndGet();return null;}));
            for(var job:jobs)job.get();
        }
        require(counter.get()==1,"duplicate primary response ownership");
        var buf=new FriendlyByteBuf(Unpooled.buffer());
        try {
            buf.writeBoolean(true);buf.writeUtf(LoginInventory.MAGIC,64);
            rejects(()->LoginSync.readReply(LoginSync.TX+2,buf));
            require(buf.readerIndex()==0,"unknown transaction consumed bytes");
            rejects(()->LoginSync.readReply(LoginSync.TX,buf));
            buf.clear();buf.writeBoolean(true);buf.writeUtf("0".repeat(64),64);
            rejects(()->LoginSync.readReply(LoginSync.TX_DIFF,buf));
            buf.clear();buf.writeBoolean(true);buf.writeUtf(LoginInventory.MAGIC,64);buf.writeZero(262145);
            rejects(()->LoginSync.readReply(LoginSync.TX_DIFF,buf));
        }finally{buf.release();LoginSync.clear();}
        System.out.println("PASS login primary=1/64 diagnostic=1/64 unsolicited=0 expired=0 foreign=0");
    }
    public static void main(String[] args)throws Exception{
        net.minecraft.SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        channels();login();
    }
}
