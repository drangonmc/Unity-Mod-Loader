package mc.unity.core;
import java.util.*;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.login.*;
import net.minecraft.network.protocol.login.custom.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
public final class LoginSync {
    public static final int TX = 0x554e4954;
    public static final int TX_DIFF = TX + 1;
    private static final long DIAGNOSTIC_TIMEOUT = java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
    public static boolean ownsTransaction(int id) {
        return id == TX || id == TX_DIFF;
    }
    private static final Map<Connection, Pending> waiting = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Set<Connection> matched = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static final Set<Connection> verified = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    // Client diagnostics are single-use and must follow a rejected registry query on the same connection.
    private static final Map<Connection,Long> clientDiagnostics=Collections.synchronizedMap(new WeakHashMap<>());
    private static final class Pending {
        final Runnable resume;
        boolean consumed;
        volatile boolean diagnosing;
        volatile long diagnosticDeadline;
        Offer offer;
        Pending(Runnable resume) {
            this.resume = resume;
        }
        Pending(Connection connection,Resume listener,net.minecraft.server.MinecraftServer server){
            resume=()->server.execute(()->{
                synchronized(connection){
                    if(!waiting.remove(connection,this) || !connection.isConnected())return;
                    verified.add(connection);
                }
                if(Boolean.getBoolean("mc.unity.registryQA"))System.out.println("[Unity] Login resume on server thread");
                listener.unity$resume();
            });
        }
        synchronized boolean consume() {
            if (consumed)
                return false;
            consumed = true;
            return true;
        }
    }
    public interface Resume {
        void unity$resume();
    }
    public static void clear() {
        waiting.clear();
        verified.clear();
        matched.clear();
        clientDiagnostics.clear();
    }
    public static void forget(Connection c) {
        waiting.remove(c);
        PlayNetwork.forget(c);
        matched.remove(c);
        clientDiagnostics.remove(c);
        verified.remove(c);
    }
    private static final int MAX_PLAY = 256;
    private static final String LEGACY_CONFIGURATION = "0bda8cf7e29e4514b67cf34451c991bf";
    private static final java.util.regex.Pattern TOKEN = java.util.regex.Pattern.compile("[0-9a-f]{32}");
    record Offer(Set<String> play, boolean configuration) {
        Offer {
            play = Set.copyOf(play);
            if (play.size() > MAX_PLAY)
                throw new IllegalArgumentException("Too many Play channels");
        }
        static Offer local(net.minecraft.network.protocol.PacketFlow incoming) {
            return new Offer(PlayNetwork.offers(incoming), ConfigurationNetwork.enabled());
        }
        boolean extended() {
            return configuration && play.size() == MAX_PLAY || play.contains(LEGACY_CONFIGURATION);
        }
        String query(String digest) {
            var tokens = new TreeSet<>(play);
            if (extended())
                return "registry/" + digest + "/" + String.join(".", tokens) + "/cfg" +
                    (configuration ? "1" : "0");
            if (configuration)
                tokens.add(LEGACY_CONFIGURATION);
            return "registry/" + digest + (tokens.isEmpty() ? "" : "/" + String.join(".", tokens));
        }
    }
    public record Reply(String registry, Set<String> optional, boolean configuration, boolean extended)
        implements CustomQueryAnswerPayload {
        public Reply {
            optional = Set.copyOf(optional);
        }
        public Reply(String registry, Set<String> legacy) {
            this(registry, withoutMarker(legacy), legacy.contains(LEGACY_CONFIGURATION), false);
        }
        public void write(FriendlyByteBuf buf) {
            buf.writeUtf(registry, 64);
            var fields = new TreeSet<>(optional);
            if (configuration && !extended)
                fields.add(LEGACY_CONFIGURATION);
            if (fields.size() > MAX_PLAY)
                throw new IllegalArgumentException("Too many login channels");
            if (extended || !fields.isEmpty()) {
                buf.writeVarInt(fields.size());
                for (String token : fields)
                    buf.writeUtf(token, 32);
                if (extended)
                    buf.writeByte(configuration ? 1 : 0);
            }
        }
    }
    private static Set<String> withoutMarker(Set<String> legacy) {
        var values = new HashSet<>(legacy);
        values.remove(LEGACY_CONFIGURATION);
        return values;
    }
    private record DiagnosticBytes(byte[] bytes) implements CustomQueryAnswerPayload {
        public void write(FriendlyByteBuf buf){buf.writeUtf(LoginInventory.MAGIC,64);buf.writeBytes(bytes);}
        LoginInventory decode(){
            var input=new FriendlyByteBuf(io.netty.buffer.Unpooled.wrappedBuffer(bytes));
            try{return LoginInventory.read(input);}finally{input.release();}
        }
    }
    public static CustomQueryAnswerPayload readReply(FriendlyByteBuf buf) {
        return readReply(TX, buf);
    }
    public static CustomQueryAnswerPayload readReply(int transaction, FriendlyByteBuf buf) {
        if (!ownsTransaction(transaction))throw new IllegalArgumentException("Unknown Unity transaction");
        if (!buf.readBoolean()) {
            if (buf.isReadable())
                throw new IllegalArgumentException("Unexpected registry reply data");
            return null;
        }
        String registry = buf.readUtf(64);
        if (transaction == TX_DIFF) {
            if (!registry.equals(LoginInventory.MAGIC))
                throw new IllegalArgumentException("Invalid diagnostic reply");
            if(buf.readableBytes()>262144)throw new IllegalArgumentException("Oversized login diagnostic");
            // The decoder has no Connection yet. Defer map parsing to a claimed diagnostic request.
            byte[] bytes=new byte[buf.readableBytes()];
            buf.readBytes(bytes);
            return new DiagnosticBytes(bytes);
        }
        if (!registry.matches("[0-9a-f]{64}"))
            throw new IllegalArgumentException("Invalid registry reply");
        int n = buf.isReadable() ? buf.readVarInt() : 0;
        if (n < 0 || n > MAX_PLAY)
            throw new IllegalArgumentException("Invalid optional channel count");
        var fields = new HashSet<String>();
        for (int i = 0; i < n; i++) {
            String token = buf.readUtf(32);
            if (!TOKEN.matcher(token).matches() || !fields.add(token))
                throw new IllegalArgumentException("Invalid optional channel");
        }
        if (!buf.isReadable())
            return new Reply(registry, fields);
        if (buf.readableBytes() != 1)
            throw new IllegalArgumentException("Trailing login data");
        int flags = buf.readUnsignedByte();
        if (flags > 1)
            throw new IllegalArgumentException("Unknown login capability flag");
        return new Reply(registry, fields, flags == 1, true);
    }
    static Reply negotiate(String path, String digest, Offer local) {
        String[] parts = path.split("/", -1);
        boolean extended = parts.length == 4;
        if (parts.length < 2 || parts.length > 4 || !parts[0].equals("registry") || !parts[1].equals(digest))
            return null;
        if (extended && !parts[3].equals("cfg0") && !parts[3].equals("cfg1"))
            return null;
        var fields = new HashSet<String>();
        if (parts.length > 2 && !parts[2].isEmpty()) {
            String[] list = parts[2].split("\\.", -1);
            if (list.length > MAX_PLAY)
                return null;
            for (String t : list)
                if (!TOKEN.matcher(t).matches() || !fields.add(t))
                    return null;
        }
        boolean config = extended ? parts[3].equals("cfg1") : fields.remove(LEGACY_CONFIGURATION);
        if(!PlayNetwork.requiredPresent(fields,true))return null;
        fields.retainAll(local.play);
        return new Reply(digest, fields, config && local.configuration, extended);
    }
    public static boolean ready(Connection connection, Resume listener,
                                             net.minecraft.server.MinecraftServer server) {
        if (connection.isMemoryConnection() || verified.contains(connection))
            return true;
        if (waiting.containsKey(connection))
            return false;
        String digest = Content.digest();
        var offer = Offer.local(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        if (digest.isEmpty() && offer.play.isEmpty() && !offer.configuration && acceptsAbsent())
            return true;
        var entry = new Pending(connection,listener,server);
        entry.offer = offer;
        synchronized(connection) {
            if(verified.contains(connection))return true;
            if(waiting.putIfAbsent(connection,entry)!=null)return false;
        }
        try {
            connection.send(new ClientboundCustomQueryPacket(TX,
                new DiscardedQueryPayload(Identifier.fromNamespaceAndPath("unity", offer.query(wireDigest())))));
        } catch(RuntimeException | Error failure) {
            waiting.remove(connection,entry);
            throw failure;
        }
        return false;
    }
    public static boolean answer(ServerLoginPacketListenerImpl listener, Connection connection,
                                              ServerboundCustomQueryAnswerPacket packet) {
        int transaction = packet.transactionId();
        if (!ownsTransaction(transaction))
            return false;
        var entry = waiting.get(connection);
        if(entry==null)return rejectUnexpected(listener,connection);
        if(transaction==TX_DIFF){
            if(!entry.diagnosing || !waiting.remove(connection,entry))return rejectUnexpected(listener,connection);
            String message="Unity: content registry mismatch";
            try{
                var inventory=packet.payload() instanceof DiagnosticBytes data ? data.decode() :
                    packet.payload() instanceof LoginInventory decoded ? decoded : null;
                if(inventory!=null)message=Content.inventory.difference(inventory);
            }catch(RuntimeException malformed){
                message="Unity: invalid registry diagnostic";
            }finally{forget(connection);}
            listener.disconnect(Component.literal(message));
            return true;
        }
        if(!entry.consume())return rejectUnexpected(listener,connection);
        if(packet.payload()==null && acceptsAbsent()){
            entry.resume.run();
            return true;
        }
        var reply = packet.payload() instanceof Reply decoded ? decoded : null;
        if (reply == null || !wireDigest().equals(reply.registry()) ||
            (reply.extended() != entry.offer.extended() ||
             reply.configuration() && !entry.offer.configuration ||
             !reply.configuration() && ConfigurationNetwork.required() ||
             !PlayNetwork.requiredPresent(reply.optional(),false) || !entry.offer.play.containsAll(reply.optional()))) {
            System.out.println("[Unity] Registry handshake rejected: payload=" +
                               (packet.payload() == null ? "absent" : packet.payload().getClass().getName()) +
                               " decoded=" + (reply != null) +
                               " digestMatch=" + (reply != null && wireDigest().equals(reply.registry())) +
                               " config=" + (reply != null && reply.configuration()) +
                               " required=" + ConfigurationNetwork.required());
            entry.diagnosticDeadline = System.nanoTime() + DIAGNOSTIC_TIMEOUT;
            entry.diagnosing = true;
            try {
                connection.send(new ClientboundCustomQueryPacket(
                    TX_DIFF, new DiscardedQueryPayload(Identifier.parse("unity:registry_diff/v1"))));
            } catch (RuntimeException failure) {
                forget(connection);
                listener.disconnect(Component.literal("Unity: content registry mismatch — 诊断查询发送失败"));
            }
            return true;
        }
        PlayNetwork.agree(connection, reply.optional());
        ConfigurationNetwork.agree(connection, reply.configuration());
        if (Boolean.getBoolean("mc.unity.contentQA"))
            System.out.println("[Unity] Login capabilities play=" + reply.optional().size() +
                               " configuration=" + reply.configuration() + " extended=" + reply.extended());
        entry.resume.run();
        System.out.println("[Unity] Verified client content registry " + Content.digest());
        return true;
    }
    static boolean acceptsAbsent(){
        return Content.digest().isEmpty() && !ConfigurationNetwork.required() &&
            PlayNetwork.requiredPresent(Set.of(),false);
    }
    private static boolean rejectUnexpected(ServerLoginPacketListenerImpl listener,Connection connection){
        forget(connection);
        listener.disconnect(Component.literal("Unity: unexpected login response"));
        return true;
    }
    public static boolean diagnosticTimeout(ServerLoginPacketListenerImpl listener, Connection connection) {
        var entry=waiting.get(connection);
        if(entry==null || !entry.diagnosing || System.nanoTime()-entry.diagnosticDeadline<0 ||
            !waiting.remove(connection,entry))return false;
        forget(connection);
        listener.disconnect(
            Component.literal("Unity: content registry mismatch — 未收到客户端诊断清单（超时）"));
        return true;
    }
    public static boolean rejectMissing(Connection connection,
                                                     ClientboundLoginFinishedPacket packet) {
        clientDiagnostics.remove(connection);
        if (connection.isMemoryConnection() || matched.remove(connection) || (Content.digest().isEmpty() && !ConfigurationNetwork.required() && PlayNetwork.requiredPresent(Set.of(),true)))
            return false;
        connection.disconnect(Component.literal("Unity: server did not negotiate Unity content"));
        return true;
    }
    private static String wireDigest() {
        return Content.digest().isEmpty() ? "0".repeat(64) : Content.digest();
    }
    public static boolean query(Connection connection, ClientboundCustomQueryPacket packet) {
        var id = packet.payload().id();
        if (packet.transactionId() == TX_DIFF && id.toString().equals("unity:registry_diff/v1")) {
            var deadline=clientDiagnostics.remove(connection);
            if(deadline==null || System.nanoTime()-deadline>=0)return false;
            connection.send(new ServerboundCustomQueryAnswerPacket(TX_DIFF, Content.inventory));
            return true;
        }
        if (packet.transactionId() != TX || !id.getNamespace().equals("unity") ||
            !id.getPath().startsWith("registry/"))
            return false;
        String accepted=wireDigest();
        var parts=id.getPath().split("/",3);
        if(parts.length>=2 && parts[0].equals("registry") && Content.matchesServer(parts[1]))accepted=parts[1];
        var reply = negotiate(id.getPath(), accepted,
                              Offer.local(net.minecraft.network.protocol.PacketFlow.CLIENTBOUND));
        if (reply != null) {
            clientDiagnostics.remove(connection);
            PlayNetwork.agree(connection, reply.optional());
            ConfigurationNetwork.agree(connection, reply.configuration());
            matched.add(connection);
        } else if(parts.length>=2 && parts[1].matches("[0-9a-f]{64}") && !matched.contains(connection)){
            clientDiagnostics.put(connection,System.nanoTime()+DIAGNOSTIC_TIMEOUT);
        }
        try {connection.send(new ServerboundCustomQueryAnswerPacket(TX,reply));}
        catch(RuntimeException | Error failure){forget(connection);throw failure;}
        System.out.println("[Unity] Server registry match=" + (reply != null) + " local=" + Content.digest());
        return true;
    }
}
