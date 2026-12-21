package mc.unity.core;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.*;
import net.minecraft.network.*;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.thread.BlockableEventLoop;

/** Gameplay-only codecs. Configuration, vanilla channels, and unknown IDs keep their native codecs. */
public final class PlayNetwork {
    public record Context(Connection connection, Supplier<ServerPlayer> currentPlayer, BlockableEventLoop<?> executor) {
        public Context(Connection connection, ServerPlayer sender, BlockableEventLoop<?> executor) {
            this(connection, () -> sender, executor);
        }
        public ServerPlayer sender() { return currentPlayer.get(); }
        public CompletableFuture<Void> enqueue(Runnable r) {
            if (executor.isSameThread()) {
                r.run();
                return CompletableFuture.completedFuture(null);
            }
            return executor.submit(r);
        }
    }
    private record Key(Identifier id, PacketFlow flow) {}
    /** A codec may be present on both sides while only one side installs a receiver. */
    public static final class Endpoint<T extends CustomPacketPayload> implements BiConsumer<T, Context> {
        private record Receiver<T>(Object identity, BiConsumer<T, Context> callback) {}
        private volatile Receiver<T> receiver;
        private final Map<Connection,Receiver<T>> overrides = new WeakHashMap<>();
        private final Key key;
        private Endpoint(Key key) {this.key=key;}

        public boolean bind(Object identity, BiConsumer<T, Context> handler) {
            synchronized (this) {
                if (receiver != null) return false;
                receiver = new Receiver<>(Objects.requireNonNull(identity),Objects.requireNonNull(handler));
            }
            announceGlobal();
            return true;
        }
        public Object unbind() {
            Receiver<T> old;
            synchronized (this) {
                old=receiver;
                if (old==null) return null;
                receiver=null;
            }
            announceGlobal();
            return old.identity();
        }
        public boolean bind(Connection connection,Object identity,BiConsumer<T,Context> handler) {
            Objects.requireNonNull(connection);
            synchronized (this) {
                if (active(connection)!=null) return false;
                overrides.put(connection,new Receiver<>(Objects.requireNonNull(identity),Objects.requireNonNull(handler)));
            }
            announce(connection);
            return true;
        }
        public Object unbind(Connection connection) {
            Objects.requireNonNull(connection);
            Receiver<T> old;
            synchronized (this) {
                old=active(connection);
                if(old==null)return null;
                // Removing an inherited global receiver only masks it on this connection.
                overrides.put(connection,null);
            }
            announce(connection);
            return old.identity();
        }
        private void announceGlobal() {
            List<Connection> clients;
            synchronized(agreed){clients=new ArrayList<>(agreed.keySet());}
            for(var connection:clients)if(connection!=null && connection.getReceiving()==key.flow)announce(connection);
        }
        private void announce(Connection connection) {
            var listener=connection.getPacketListener();
            if(listener==null || listener.protocol()!=ConnectionProtocol.PLAY || !connection.isConnected())return;
            var delta=new ChannelUpdate(key.id,active(connection)!=null);
            if(update(connection,key,delta.enabled()) && !connection.isMemoryConnection()){
                if(connection.getSending()==PacketFlow.SERVERBOUND)connection.send(new ServerboundCustomPayloadPacket(delta));
                else connection.send(new ClientboundCustomPayloadPacket(delta));
            }
        }
        private synchronized Receiver<T> active(Connection c){return overrides.getOrDefault(c,receiver);}
        private synchronized void forget(Connection c){overrides.remove(c);}
        public void accept(T value, Context context) {
            var registered=active(context.connection());
            if(registered!=null)registered.callback().accept(value,context);
        }
    }
    private record ChannelUpdate(Identifier id,boolean enabled) implements CustomPacketPayload {
        private static final Type<ChannelUpdate> TYPE = new Type<>(Identifier.parse("unity:play_receivers"));
        private static final Key KEY = new Key(TYPE.id(),null);
        public Type<ChannelUpdate> type(){return TYPE;}
    }
    private static boolean update(Connection connection,Key channel,boolean enabled){
        var binding=entries.get(channel);
        if(binding==null || !(binding.handler instanceof Endpoint<?>))return false;
        synchronized (agreed) {
            var peer=agreed.get(connection);
            if(peer==null || !peer.contains(ChannelUpdate.KEY))return false;
            var next=new HashSet<>(peer);
            if(enabled)next.add(channel);else next.remove(channel);
            agreed.put(connection,Set.copyOf(next));
            return true;
        }
    }
    public static void forget(Connection connection) {
        if(connection==null)return;
        agreed.remove(connection);
        for(var binding:entries.values())if(binding.handler instanceof Endpoint<?> ep)ep.forget(connection);
    }
    private record Binding<T extends CustomPacketPayload>(Identifier channel, String version, PacketFlow flow,
                                                          CustomPacketPayload.Type<T> type,
                                                          StreamCodec<RegistryFriendlyByteBuf, T> codec,
                                                          BiConsumer<T, Context> handler, boolean main,
                                                          boolean optional) {}
    private static final Map<Key, Binding<?>> registrations = new LinkedHashMap<>();
    private static final Set<Key> optionalServices=new HashSet<>();
    private static volatile Map<Key, Binding<?>> entries = Map.of();
    private static boolean frozen, negotiationStarted;
    private static Thread initializingClient;

    /** Client entry points run after registry and required-channel hashing. They may declare
     * optional Fabric endpoints only until the first connection snapshots the offers. */
    static void duringClientInitialization(Runnable action) {
        final Set<Key> original;
        synchronized (PlayNetwork.class) {
            if (initializingClient!=null || negotiationStarted)
                throw new IllegalStateException("Client initialization outside registration phase");
            original=Set.copyOf(registrations.keySet());
            initializingClient=Thread.currentThread();
        }
        boolean complete=false;
        try {
            action.run();
            synchronized (PlayNetwork.class) {
                if (frozen && registrations.size()!=original.size())publishBindings();
                complete=true;
            }
        } finally {
            synchronized (PlayNetwork.class) {
                if (!complete) {
                    registrations.keySet().retainAll(original);
                    optionalServices.retainAll(original);
                }
                initializingClient=null;
            }
        }
    }
    private static volatile Supplier<Connection> client;
    private static volatile Supplier<net.minecraft.world.entity.player.Player> localPlayer;
    public static void bindPlayer(Supplier<net.minecraft.world.entity.player.Player> supplier) {
        localPlayer = supplier;
    }
    public static net.minecraft.world.entity.player.Player localPlayer() {
        return Objects.requireNonNull(localPlayer.get(), "No active player");
    }
    public static void bindClient(Supplier<Connection> connection) {
        client = connection;
    }
    public interface ThreadPolicy {boolean onMain();}
    private static final List<Runnable> finalizers=new ArrayList<>();
    public static synchronized void beforeFreeze(Runnable finalize){
        if(frozen)throw new IllegalStateException("Play registry is frozen");
        finalizers.add(finalize);
    }
    public interface Peer {
        boolean hasChannel(CustomPacketPayload.Type<?> type);
    }
    public static boolean optionalClientbound(CustomPacketPayload payload) {
        var binding=lookup(payload.type().id(), PacketFlow.CLIENTBOUND);
        return binding != null && binding.optional;
    }
    public static void checkPeer(Object listener, CustomPacketPayload payload) {
        var binding = lookup(payload.type().id(),
                             ((net.minecraft.network.PacketListener)listener).flow().getOpposite());
        if (binding != null && binding.optional && !((Peer)listener).hasChannel(payload.type()))
            throw new IllegalStateException("Peer did not advertise optional payload " + payload.type().id());
    }
    public static void sendToServer(CustomPacketPayload payload) {
        var transport = client;
        if (transport == null)
            throw new IllegalStateException("No client transport");
        var connection = Objects.requireNonNull(transport.get(), "No active Play connection");
        var binding = lookup(payload.type().id(), PacketFlow.SERVERBOUND);
        if (binding != null && binding.optional && !allowed(connection, binding))
            throw new IllegalStateException("Server did not advertise optional payload " +
                                            payload.type().id());
        connection.send(new ServerboundCustomPayloadPacket(payload));
    }
    public static synchronized<T extends CustomPacketPayload> void
    add(Identifier channel, int version, PacketFlow flow, CustomPacketPayload.Type<T> type,
        StreamCodec<RegistryFriendlyByteBuf, T> codec, BiConsumer<T, Context> handler, boolean main) {
        register(channel, Integer.toString(version), flow, type, codec, handler, main);
    }
    public static synchronized<T extends CustomPacketPayload> void register(
        Identifier channel, String version, PacketFlow flow, CustomPacketPayload.Type<T> type,
        StreamCodec<RegistryFriendlyByteBuf, T> codec, BiConsumer<T, Context> handler, boolean main) {
        register(channel, version, flow, type, codec, handler, main, false);
    }
    public static synchronized<T extends CustomPacketPayload> void register(
        Identifier channel, String version, PacketFlow flow, CustomPacketPayload.Type<T> type,
        StreamCodec<RegistryFriendlyByteBuf, T> codec, BiConsumer<T, Context> handler, boolean main,
        boolean optional) {
        put(new Binding<>(channel, version, flow, type, codec, handler, main, optional));
    }
    /** Prefer mod offers when a legacy login has already filled all 256 optional slots. */
    public static synchronized<T extends CustomPacketPayload> void registerOptionalService(Identifier channel,String version,PacketFlow flow,
            CustomPacketPayload.Type<T> type,StreamCodec<RegistryFriendlyByteBuf,T> codec,BiConsumer<T,Context> handler,boolean main) {
        register(channel,version,flow,type,codec,handler,main,true);
        optionalServices.add(new Key(type.id(),flow));
    }
    private static synchronized void put(Binding<?> binding) {
        var id = binding.type.id();
        var flow = binding.flow;
        boolean endpoint=initializingClient==Thread.currentThread() && !negotiationStarted && binding.optional &&
            (binding.handler instanceof Endpoint<?> || binding.type==ChannelUpdate.TYPE);
        if ((frozen && !endpoint) || id.getNamespace().equals("minecraft") || registrations.containsKey(new Key(id, null)) ||
            flow == null && (registrations.containsKey(new Key(id, PacketFlow.SERVERBOUND)) ||
                             registrations.containsKey(new Key(id, PacketFlow.CLIENTBOUND))) ||
            registrations.putIfAbsent(new Key(id, flow), binding) != null)
            throw new IllegalStateException("Closed or conflicting play registration " + id);
    }
    private static Binding<?> lookup(Identifier id, PacketFlow flow) {
        var view = entries;
        var match = view.get(new Key(id, flow));
        return match == null ? view.get(new Key(id, null)) : match;
    }
    public static synchronized <T extends CustomPacketPayload> void
    endpoint(PacketFlow flow, CustomPacketPayload.Type<T> type,
             StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
        Objects.requireNonNull(type);Objects.requireNonNull(codec);
        var existing=registrations.get(new Key(type.id(),flow));
        if(existing!=null && existing.handler instanceof Endpoint<?>)
            throw new IllegalArgumentException("Duplicate Fabric play payload " + flow + " " + type.id());
        if (!registrations.containsKey(ChannelUpdate.KEY)) {
            StreamCodec<RegistryFriendlyByteBuf,ChannelUpdate> updates=StreamCodec.of(
                (buf,d)->{buf.writeIdentifier(d.id());buf.writeBoolean(d.enabled());},
                buf->new ChannelUpdate(buf.readIdentifier(),buf.readBoolean()));
            registerOptionalService(ChannelUpdate.TYPE.id(),"1",null,ChannelUpdate.TYPE,updates,
                (d,ctx)->update(ctx.connection(),new Key(d.id(),ctx.connection().getSending()),d.enabled()),true);
        }
        put(new Binding<>(type.id(), "fabric/1", flow, type, codec.cast(), new Endpoint<T>(new Key(type.id(),flow)), true, true));
    }
    @SuppressWarnings("unchecked")
    public static synchronized<T extends CustomPacketPayload> Endpoint<T>
    receiver(PacketFlow flow, CustomPacketPayload.Type<T> type) {
        var b = registrations.get(new Key(type.id(), flow));
        if (b == null || !(b.handler instanceof Endpoint<?> receiver))
            throw new IllegalArgumentException("Undeclared Play codec " + flow + " " + type.id());
        return (Endpoint<T>)receiver;
    }
    public static synchronized Set<Identifier> receivers(PacketFlow flow) {
        var ids = new HashSet<Identifier>();
        registrations.forEach((k, b) -> {
            if (k.flow == flow && b.handler instanceof Endpoint<?> endpoint && endpoint.receiver != null)
                ids.add(k.id);
        });
        return Set.copyOf(ids);
    }
    public static Set<Identifier> received(Connection connection,PacketFlow flow) {
        Objects.requireNonNull(connection);
        var ids=new HashSet<Identifier>();
        entries.forEach((key,binding)->{
            if (key.flow==flow && binding.handler instanceof Endpoint<?> ep && ep.active(connection)!=null)ids.add(key.id);
        });
        return Set.copyOf(ids);
    }
    private static final Map<Identifier,Boolean> needServer=new HashMap<>(),needClient=new HashMap<>();
    public static synchronized void requirePeer(Identifier channel,boolean server,boolean client){
        if(frozen)throw new IllegalStateException("Channel policy registered after freeze");
        if(server)needServer.put(channel,true);if(client)needClient.put(channel,true);
    }
    static synchronized boolean requiredPresent(Collection<String> offered,boolean checkingServer){
        var required=checkingServer?needServer:needClient;
        if(required.isEmpty())return true;
        for(var row:optionalTokens.entrySet()){
            var binding=entries.get(row.getValue());
            if(required.containsKey(binding.channel) && !offered.contains(row.getKey()))return false;
        }
        return true;
    }
    private static void publishBindings(){
        var next = Map.copyOf(registrations);
        var tokens = new TreeMap<String, Key>();
        for (var b : next.values())
            if (b.optional)
                tokens.put(token(b), new Key(b.type.id(), b.flow));
        if(tokens.size()>256){
            var it=tokens.entrySet().iterator();
            while(tokens.size()>256 && it.hasNext()){
                var offer=it.next();
                if(optionalServices.contains(offer.getValue()))it.remove();
            }
        }
        if (tokens.size() > 256)
            throw new IllegalStateException("Optional channel limit exceeded");
        entries = next;
        optionalTokens = Map.copyOf(tokens);
    }
    public static synchronized List<String> manifest() {
        if (!frozen) {
            var tasks=List.copyOf(finalizers);finalizers.clear();tasks.forEach(Runnable::run);
            publishBindings();
        }
        frozen = true;
        return entries.values()
            .stream()
            .filter(b -> !b.optional)
            .map(b -> b.channel + " " + b.version + " " + b.flow + " " + b.type.id())
            .sorted()
            .toList();
    }
    private static final Map<Connection, Set<Key>> agreed = Collections.synchronizedMap(new WeakHashMap<>());
    private static volatile Map<String, Key> optionalTokens = Map.of();
    private static String token(Binding<?> b) {
        try {
            String description = b.type.id() + " " + b.channel + " " + b.version + " " + b.flow;
            byte[] hash = java.security.MessageDigest.getInstance("SHA-256").digest(
                description.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 16);
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }
    private static void beginNegotiation(){
        if(initializingClient!=null)throw new IllegalStateException("Play channel registration not complete");
        negotiationStarted=true;
    }
    static synchronized Set<String> offers(PacketFlow incoming) {
        beginNegotiation();
        var tokens = new HashSet<String>();
        optionalTokens.forEach((token, key) -> {
            if (key.flow != incoming || !(entries.get(key).handler instanceof Endpoint<?> e) || e.receiver!=null)
                tokens.add(token);
        });
        return Set.copyOf(tokens);
    }
    static synchronized void agree(Connection c, Collection<String> tokens) {
        beginNegotiation();
        var ids = new HashSet<Key>();
        for (var token : tokens) {
            var id = optionalTokens.get(token);
            if (id != null)
                ids.add(id);
        }
        agreed.put(c, Set.copyOf(ids));
    }
    public static boolean hasChannelGroup(Connection connection, Identifier channel) {
        return entries.values().stream().anyMatch(binding->binding.channel.equals(channel) && allowed(connection,binding));
    }
    public static boolean hasChannel(Connection c, CustomPacketPayload.Type<?> type) {
        var binding = lookup(type.id(), c.getSending());
        if (binding == null)
            binding = lookup(type.id(), c.getReceiving());
        return binding != null && allowed(c, binding);
    }
    private static boolean allowed(Connection c, Binding<?> b) {
        if (c==null) return false;
        if (!b.optional)
            return true;
        if (c.isMemoryConnection())
            return !(b.handler instanceof Endpoint<?> e) || e.active(c) != null;
        return agreed.getOrDefault(c, Set.of()).contains(new Key(b.type.id(), b.flow));
    }
    public static boolean canSend(Connection connection, PacketFlow direction, Identifier id) {
        var b = lookup(id, direction);
        return b != null && b.handler instanceof Endpoint<?> && allowed(connection, b);
    }
    public static Set<Identifier> sendable(Connection connection, PacketFlow direction) {
        var ids = new HashSet<Identifier>();
        entries.forEach((k, b) -> {
            if (k.flow == direction && b.handler instanceof Endpoint<?> && allowed(connection, b))
                ids.add(k.id);
        });
        return Set.copyOf(ids);
    }
    public static void check(Identifier channel, CustomPacketPayload payload, PacketFlow direction) {
        var b = lookup(payload.type().id(), direction);
        if (b == null || !b.channel.equals(channel) || b.flow != null && b.flow != direction)
            throw new IllegalArgumentException("Unregistered message " + payload.type().id());
    }
    public static synchronized void clear() {
        needServer.clear();needClient.clear();
        entries = Map.of();
        registrations.clear();finalizers.clear();optionalServices.clear();
        agreed.clear();
        optionalTokens = Map.of();
        frozen = false;negotiationStarted=false;initializingClient=null;
        client = null;
        localPlayer = null;
    }
    public static StreamCodec serverbound(StreamCodec vanilla) {
        return wrap(vanilla, PacketFlow.SERVERBOUND);
    }
    public static StreamCodec clientbound(StreamCodec vanilla) {
        return wrap(vanilla, PacketFlow.CLIENTBOUND);
    }
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static StreamCodec<FriendlyByteBuf, Object> wrap(StreamCodec fallback, PacketFlow flow) {
        int limit = flow == PacketFlow.SERVERBOUND ? 32767 : 1048576;
        return new StreamCodec<>() {
            public Object decode(FriendlyByteBuf buf) {
                if (!(buf instanceof RegistryFriendlyByteBuf game) || entries.isEmpty())
                    return fallback.decode(buf);
                int mark = buf.readerIndex();
                Identifier id = buf.readIdentifier();
                Binding b = lookup(id, flow);
                if (b == null) {
                    if (lookup(id, flow.getOpposite()) != null)
                        throw new IllegalArgumentException("Wrong Play payload direction " + id);
                    buf.readerIndex(mark);
                    return fallback.decode(buf);
                }
                if (b.flow != null && b.flow != flow || buf.readableBytes() > limit)
                    throw new IllegalArgumentException("Invalid play payload " + id);
                var payload = (CustomPacketPayload)b.codec.decode(game);
                if (!payload.type().id().equals(id) || buf.isReadable())
                    throw new IllegalArgumentException("Invalid play codec " + id);
                return flow == PacketFlow.SERVERBOUND ? new ServerboundCustomPayloadPacket(payload)
                                                      : new ClientboundCustomPayloadPacket(payload);
            }
            public void encode(FriendlyByteBuf buf, Object packet) {
                CustomPacketPayload payload = packet instanceof ServerboundCustomPayloadPacket s
                                                  ? s.payload()
                                                  : ((ClientboundCustomPayloadPacket)packet).payload();
                Binding b = lookup(payload.type().id(), flow);
                if (b == null && lookup(payload.type().id(), flow.getOpposite()) != null &&
                    buf instanceof RegistryFriendlyByteBuf)
                    throw new IllegalArgumentException("Wrong Play payload direction " + payload.type().id());
                if (b == null || !(buf instanceof RegistryFriendlyByteBuf game)) {
                    fallback.encode(buf, packet);
                    return;
                }
                check(b.channel, payload, flow);
                PayloadBuffers.write(buf, payload.type().id(), limit,
                                     body -> b.codec.encode((RegistryFriendlyByteBuf)body, payload));
            }
        };
    }
    public static boolean dispatchServer(ServerboundCustomPayloadPacket packet,
                                         net.minecraft.server.network.ServerGamePacketListenerImpl listener,
                                         Connection connection, net.minecraft.server.MinecraftServer server) {
        var payload = packet.payload();
        var binding = lookup(payload.type().id(), PacketFlow.SERVERBOUND);
        if (binding == null) return false;
        if (binding.main || payload instanceof ThreadPolicy p && p.onMain())
            net.minecraft.network.protocol.PacketUtils.ensureRunningOnSameThread(packet,listener,server.packetProcessor());
        return deliver(payload, new Context(connection, listener::getPlayer, server), PacketFlow.SERVERBOUND, binding);
    }
    public static boolean dispatch(CustomPacketPayload payload, Connection connection, ServerPlayer sender,
                                   BlockableEventLoop<?> executor) {
        var flow = sender == null ? PacketFlow.CLIENTBOUND : PacketFlow.SERVERBOUND;
        var b = lookup(payload.type().id(), flow);
        return b != null && deliver(payload, new Context(connection,sender,executor), flow, b);
    }
    @SuppressWarnings({"rawtypes","unchecked"})
    private static boolean deliver(CustomPacketPayload payload, Context ctx, PacketFlow flow, Binding b) {
        var connection = ctx.connection();
        var executor = ctx.executor();
        check(b.channel, payload, flow);
        if (!allowed(connection, b))
            throw new IllegalArgumentException("Unnegotiated channel " + payload.type().id());
        Runnable run = () -> {
            if (!connection.isConnected())
                return;
            b.handler.accept(payload, ctx);
            if (Boolean.getBoolean("mc.unity.contentQA") || Boolean.getBoolean("mc.unity.standaloneQA"))
                System.out.println("[Unity] play " + flow + " " + b.type.id() + " " +
                                   Thread.currentThread().getName());
        };
        if ((b.main || payload instanceof ThreadPolicy p && p.onMain()) && !executor.isSameThread())
            executor.execute(run);
        else
            run.run();
        return true;
    }
}
