package mc.unity.runtime;

import java.nio.file.Path;
import java.util.*;
import mc.unity.api.TickingMod;
import mc.unity.loader.NativeLoader;
import net.minecraft.commands.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

public final class ServerHooks {
    private static NativeLoader nativeMods;
    private static Platforms forge;
    private static volatile PluginSession plugins;
    private static List<TickingMod> ticking = List.of();
    private static volatile MinecraftServer running, preparing;
    public static MinecraftServer currentServer(){return running!=null?running:preparing;}
    public static void about(MinecraftServer server) {preparing=server;mc.unity.core.Events.about(server); }
    private static boolean stopping;
    private static final boolean PROFILE_EXIT=Boolean.getBoolean("mc.unity.shutdownDiagnostics");
    private static long stoppingSince;
    public static long saveStart(){return PROFILE_EXIT && stopping?System.nanoTime():0L;}
    public static long savePhase(long previous,net.minecraft.server.level.ServerLevel level,String name){
        if(previous==0)return 0;
        long now=System.nanoTime();
        System.out.println("[Unity timings] phase "+level.dimension().identifier()+" "+name+" "+((now-previous)/1_000_000)+" ms");
        return now;
    }
    public static void saveEnd(long start,net.minecraft.server.level.ServerLevel level){
        if(start!=0L)System.out.println("[Unity timings] save "+level.dimension().identifier()+" "+((System.nanoTime()-start)/1_000_000)+" ms");
    }
    private static boolean sharedClientSession;
    static void attachClient(NativeLoader mods, Platforms platforms) {
        if (nativeMods != null) throw new IllegalStateException("Mod session already attached");
        nativeMods=mods; forge=platforms; sharedClientSession=true;
        ticking=mods.serverCallbacks().stream().map(NativeLoader.Loaded::mod)
            .filter(TickingMod.class::isInstance).map(TickingMod.class::cast).toList();
    }
    static void detachClient() {
        if (!sharedClientSession) return;
        sharedClientSession=false; nativeMods=null; forge=null; ticking=List.of(); running=null; preparing=null; stopping=false;
    }

    static void discover(Path instance) throws Exception {
        nativeMods = NativeLoader.open(instance,"server",new NativeLoader.Loaded("world-marker",new WorldMarker()));
        try {
            forge = Platforms.open(instance, names());
            plugins = PluginSession.open(instance);
        } catch (Exception | Error failure) {
            try{closeDedicated();}catch(Exception | Error cleanup){failure.addSuppressed(cleanup);}
            throw failure;
        }
        ticking = nativeMods.mods()
                      .stream()
                      .map(NativeLoader.Loaded::mod)
                      .filter(TickingMod.class ::isInstance)
                      .map(TickingMod.class ::cast)
                      .toList();
        System.out.println("[Unity] Discovered native mods " + names() + "; platform mods " + forge.ids());
    }
    public static Component playerMessage(Component text, net.minecraft.server.level.ServerPlayer player,
                                          boolean join) {
        if (join)pendingLogins.values().remove(player);
        return plugins == null ? text : plugins.host().playerMessage(text, player, join);
    }
    public static boolean changeSlot(net.minecraft.server.level.ServerPlayer player, int slot) {
        return plugins == null || player.getInventory().getSelectedSlot() == slot ||
            plugins.host().changeSlot(player, slot);
    }
    public static boolean allowMode(net.minecraft.server.level.ServerPlayer player,
                                    net.minecraft.world.level.GameType type) {
        return plugins == null || player.gameMode.getGameModeForPlayer() == type ||
            plugins.host().allowMode(player, type);
    }
    public static boolean allowFlight(boolean flying, net.minecraft.server.level.ServerPlayer player) {
        return plugins == null || player.getAbilities().flying == flying ||
            plugins.host().allowFlight(player, flying);
    }
    public static boolean containerInput(net.minecraft.server.level.ServerPlayer player,
                                         net.minecraft.network.protocol.game.ServerboundContainerClickPacket packet) {
        if (plugins == null || !plugins.host().containerInput(player, packet))
            return false;
        player.containerMenu.sendAllDataToRemote();
        return true;
    }
    public static mc.unity.api.PluginHost pluginHost() { return plugins==null ? null : plugins.host(); }
    public static boolean deferJoin() { return plugins!=null; }
    private record PearlHit(net.minecraft.server.level.ServerPlayer player,net.minecraft.world.damagesource.DamageSource source,
                           net.minecraft.world.entity.projectile.Projectile pearl) {}
    private static final ThreadLocal<PearlHit> pearlHit=new ThreadLocal<>();
    public static boolean pearlDamage(net.minecraft.server.level.ServerPlayer player,net.minecraft.server.level.ServerLevel level,
            net.minecraft.world.damagesource.DamageSource source,float amount,net.minecraft.world.entity.projectile.Projectile pearl) {
        if(plugins==null)return player.hurtServer(level,source,amount);
        var previous=pearlHit.get();
        pearlHit.set(new PearlHit(player,source,pearl));
        try { return player.hurtServer(level,source,amount); }
        finally { if(previous==null)pearlHit.remove();else pearlHit.set(previous); }
    }
    public static net.minecraft.world.entity.projectile.Projectile pearlDamager(net.minecraft.world.entity.LivingEntity player,
            net.minecraft.world.damagesource.DamageSource source) {
        var ctx=pearlHit.get();
        return ctx!=null && ctx.player==player && ctx.source==source ? ctx.pearl : null;
    }
    public static float acceptedDamage(net.minecraft.world.entity.LivingEntity target, net.minecraft.world.damagesource.DamageSource source, float amount, float previous) {
        var host=pluginHost();
        return host==null ? amount : host.acceptedDamage(target,source,amount,previous);
    }
    public static void levelTick(net.minecraft.server.level.ServerPlayer player) {
        if (plugins != null)
            plugins.host().levelTick(player);
    }
    public static void chunkLoad(net.minecraft.world.level.chunk.LevelChunk chunk, boolean fresh) {
        if(!mc.unity.core.Events.CHUNK_LOAD.empty())mc.unity.core.Events.CHUNK_LOAD.post(new mc.unity.core.Events.ChunkTransition(chunk,fresh));
        if (plugins != null && chunk.getLevel() instanceof net.minecraft.server.level.ServerLevel)
            plugins.host().chunkLoad(chunk, fresh);
    }
    public static void entityUntracked(net.minecraft.world.entity.Entity entity) {
        if (plugins!=null && entity.isRemoved() && !(entity instanceof net.minecraft.server.level.ServerPlayer))
            plugins.host().entityUntracked(entity);
    }
    private static final Map<net.minecraft.network.Connection,String> hostnames=Collections.synchronizedMap(new WeakHashMap<>());
    public static void handshakeHost(net.minecraft.network.Connection connection,
            net.minecraft.network.protocol.handshake.ClientIntentionPacket packet){
        String host=packet.hostName();
        int end=host.indexOf(0);
        if(end>=0)host=host.substring(0,end);
        hostnames.put(connection,host+":"+packet.port());
    }
    /** Server-thread state per login listener. Both vanilla polling and completion may wake it. */
    public static final class LoginGate {
        final java.util.concurrent.CompletableFuture<Component> decision;
        boolean scheduled, consumed;
        final java.util.concurrent.atomic.AtomicReference<com.mojang.authlib.GameProfile> profile;
        LoginGate(java.util.concurrent.CompletableFuture<Component> decision,
                  java.util.concurrent.atomic.AtomicReference<com.mojang.authlib.GameProfile> profile){
            this.decision=decision;this.profile=profile;
        }
        public com.mojang.authlib.GameProfile profile(){return profile.get();}
    }
    public static LoginGate beginPluginLogin(net.minecraft.network.Connection c,com.mojang.authlib.GameProfile p) {
        var session=plugins;
        var profile=new java.util.concurrent.atomic.AtomicReference<>(p);
        String host=hostnames.remove(c);
        return new LoginGate(session!=null && c.getRemoteAddress() instanceof java.net.InetSocketAddress remote
            ? session.preLogin(p,remote.getAddress(),host==null?"":host,profile::set)
            : java.util.concurrent.CompletableFuture.completedFuture(null),profile);
    }
    public static boolean allowPluginLogin(LoginGate gate,net.minecraft.network.Connection c,MinecraftServer server,
                                            mc.unity.core.LoginSync.Resume listener){
        if(gate.consumed || !c.isConnected())return false;
        var future=gate.decision;
        if(!future.isDone()){
            if(!gate.scheduled){
                gate.scheduled=true;
                // Third-party login state machines may call vanilla verification only once.
                future.whenComplete((ignored,failure)->server.execute(()->{
                    if(!gate.consumed && c.isConnected() && c.getPacketListener()==listener)
                        listener.unity$resume();
                }));
            }
            return false;
        }
        gate.consumed=true;
        if(Boolean.getBoolean("mc.unity.registryQA"))System.out.println("[Unity] Resuming verified plugin login");
        Component denial;
        try{denial=future.join();}catch(java.util.concurrent.CompletionException e){
            System.getLogger("mc.unity").log(System.Logger.Level.ERROR,"Plugin pre-login failed",e);
            denial=Component.literal("Login failed during plugin verification");
        }
        if(denial==null)return true;
        if(c.isConnected()){c.send(new net.minecraft.network.protocol.login.ClientboundLoginDisconnectPacket(denial));c.disconnect(denial);}
        return false;
    }
    private static final java.util.Map<net.minecraft.network.Connection,net.minecraft.server.level.ServerPlayer> pendingLogins=java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());
    public static void pluginDisconnected(net.minecraft.network.Connection connection){
        if(connection.isConnected())return;
        hostnames.remove(connection);
        var player=pendingLogins.remove(connection);
        var session=plugins;
        var host=session==null?null:session.host();
        if(player!=null && host!=null)player.level().getServer().execute(()->host.forgetLogin(player));
    }
    public static boolean allowPluginPlacement(net.minecraft.network.Connection c,net.minecraft.server.level.ServerPlayer p){
        var session=plugins;
        if(session==null || !(c.getRemoteAddress() instanceof java.net.InetSocketAddress remote))return true;
        var host=session.host();
        pendingLogins.put(c,p);
        boolean allowed=false;
        try {
            var denial=host.login(p,remote.getAddress());
            if(denial==null && c.isConnected() && plugins==session){
                allowed=true;
                return true;
            }
            if(denial!=null)c.disconnect(denial);
            return false;
        } finally {
            if(!allowed && pendingLogins.remove(c,p)) host.forgetLogin(p);
        }
    }
    public static void worldSave(net.minecraft.server.level.ServerLevel level) {
        if (plugins != null)
            plugins.host().worldSave(level);
    }
    public static boolean saveUnloadingChunk(net.minecraft.world.level.chunk.ChunkAccess chunk) {
        return plugins == null || !(chunk instanceof net.minecraft.world.level.chunk.LevelChunk full) ||
            plugins.host().saveUnloadingChunk(full);
    }
    private static List<String> names() {
        return nativeMods.serverCallbacks().stream().map(NativeLoader.Loaded::id).toList();
    }
    public static void commands(
        Commands commands, Commands.CommandSelection selection, CommandBuildContext context) {
        if (nativeMods == null)
            return;
        var dispatcher = commands.getDispatcher();
        dispatcher.register(Commands.literal("unity").then(Commands.literal("doctor")
            .requires(src->src.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))
            .executes(c->{
                var source=c.getSource();
                var ids=new java.util.ArrayList<>(names());ids.addAll(forge.ids());
                var mods=List.copyOf(ids);var enabled=plugins==null?List.<String>of():List.copyOf(plugins.host().names());
                Thread.ofVirtual().name("Unity diagnostics").start(()->{
                    try{
                        var path=mc.unity.bootstrap.Diagnostics.write(Path.of("."),mods,enabled);
                        source.getServer().execute(()->source.sendSuccess(()->Component.literal("Unity diagnostics: "+path.getFileName()),false));
                    }catch(java.io.IOException failure){
                        source.getServer().execute(()->source.sendFailure(Component.literal("Diagnostics failed: "+failure.getMessage())));
                    }
                });return 1;
            })).executes(c -> {
            c.getSource().sendSuccess(
                ()
                    -> Component.literal("Unity " + mc.unity.bootstrap.Main.VERSION + " standalone | MC 26.2 | native " + names() +
                                         " | platform mods " + forge.ids() + " | plugins " +
                                         (plugins == null ? List.of() : plugins.host().names())),
                false);
            return 1;
        }));
        for (var entry : nativeMods.serverCallbacks()) entry.mod().registerCommands(dispatcher);
        mc.unity.core.Events.COMMANDS.post(
            new mc.unity.core.Events.CommandsReady(dispatcher, selection, context));
    }
    public static void pluginWorldsReady(MinecraftServer server){if(plugins!=null)plugins.worldsReady(server);}
    public static void started(MinecraftServer server) {
        if (nativeMods == null)
            throw new IllegalStateException("Unity mod discovery did not run");
        stopping = false;
        running = server;
        mc.unity.core.Events.started(server);
        for (var entry : nativeMods.serverCallbacks()) entry.mod().serverStarted(server);
        System.out.println("[Unity] " + (sharedClientSession ? "Integrated" : "Standalone") + " ready; native " + names());
    }
    public static void tick(MinecraftServer server) {
        if (server != running || stopping)
            return;
        for (int i = 0; i < ticking.size(); i++) ticking.get(i).serverTick(server);
    }
    public static void stopping(MinecraftServer server) {
        if (server != running || stopping)
            return;
        stopping = true;
        if(PROFILE_EXIT)stoppingSince=System.nanoTime();
        mc.unity.core.Events.stopping(server);
        for (var entry : nativeMods.serverCallbacks().reversed()) {
            try {
                entry.mod().serverStopping(server);
            } catch (Throwable e) {
                mc.unity.core.Events.shutdownFailure(entry.id(), e);
            }
        }
    }
    public static void stopped(MinecraftServer server) {
        for(var level:server.getAllLevels())net.neoforged.neoforge.common.util.FakePlayerFactory.unloadLevel(level);
        hostnames.clear();pendingLogins.clear();
        if (nativeMods == null || (sharedClientSession && server!=running && server!=preparing) || (running != null && server != running))
            return;
        running = null; preparing=null;
        stopping = false;
        if (sharedClientSession) {
            mc.unity.core.Events.stopped(server);
            System.out.println("[Unity] Integrated stopped");
            return;
        }
        try {
            mc.unity.core.Events.stopped(server);
        } finally {
            try {closeDedicated();}
            catch(java.io.IOException e){System.getLogger("mc.unity").log(System.Logger.Level.ERROR,"Closing mod jars",e);}
        }
        if(Boolean.getBoolean("mc.unity.shutdownDiagnostics")){
            Thread.getAllStackTraces().keySet().stream().filter(t->t.isAlive() && !t.isDaemon())
                .map(Thread::getName).sorted().forEach(n->System.out.println("[Unity] shutdown thread "+n));
        }
        if(PROFILE_EXIT && stoppingSince!=0L)System.out.println("[Unity timings] shutdown callbacks and vanilla save "+((System.nanoTime()-stoppingSince)/1_000_000)+" ms");
        System.out.println("[Unity] Standalone stopped");
    }
    static void discardPlugins(PluginSession session) {
        if(plugins==session)plugins=null;
    }
    static void closeDedicated() throws java.io.IOException {
        if(sharedClientSession)return;
        var mods=nativeMods;var platforms=forge;var session=plugins;
        nativeMods=null;forge=null;plugins=null;
        hostnames.clear();pendingLogins.clear();ticking=List.of();running=null;preparing=null;stopping=false;
        try(platforms;session;mods) {
            // Close in reverse dependency order. Preserve every suppressed shutdown error.
        }
    }
}
