package mc.unity.adapter.neoforge;

import com.google.gson.*;
import com.mojang.serialization.*;
import java.io.*;
import java.util.*;
import mc.unity.core.*;
import net.minecraft.core.*;
import mc.unity.adapter.neoforge.DataMapWire.Frame;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import net.neoforged.neoforge.registries.datamaps.*;
import net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps;

public final class DataMaps {
    private record Id(Identifier registry, Identifier map) {}
    private static final Map<Id, DataMapType<?, ?>> types = new LinkedHashMap<>();
    private static volatile Map<DataMapType<?, ?>, Map<ResourceKey<?>, Object>> serverValues = Map.of(), clientValues = Map.of();
    private static volatile MinecraftServer currentServer;
    private static ResourceManager resources;
    private static volatile List<Frame> snapshot = List.of();
    private static final DataMapWire.Receiver receiver = new DataMapWire.Receiver();
    private record Staged(Map<DataMapType<?,?>,Map<ResourceKey<?>,Object>> values,List<Frame> packets){}
    private static final Map<ResourceManager,Staged> pending=Collections.synchronizedMap(new WeakHashMap<>());

    public static void register(DataMapType<?, ?> type) {
        Id id = new Id(type.registryKey().identifier(), type.id());
        if (types.putIfAbsent(id, type) != null)
            throw new IllegalArgumentException("Duplicate data map " + id);
    }
    public static void start() {
        for(var field:net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps.class.getFields()){
            if(!java.lang.reflect.Modifier.isStatic(field.getModifiers()) || !DataMapType.class.isAssignableFrom(field.getType()))continue;
            try {
                var type=(DataMapType<?,?>)field.get(null);
                var previous=types.putIfAbsent(new Id(type.registryKey().identifier(),type.id()),type);
                if(previous!=null && previous!=type)throw new IllegalArgumentException("Duplicate data map "+type.id());
            }catch(IllegalAccessException invalid){throw new IllegalStateException(invalid);}
        }
        boolean optional=types.values().stream().noneMatch(DataMapType::mandatorySync);
        Reloads.COLLECT.listen(reload -> reload.listeners().add((net.minecraft.server.packs.resources.ResourceManagerReloadListener)manager -> {
            try {pending.put(manager,readMaps(manager,reload.registries()));}
            catch(RuntimeException invalid){
                pending.remove(manager);
                System.getLogger("mc.unity").log(System.Logger.Level.WARNING,"Retaining active data maps after rejected resource pack",invalid);
            }
        }));
        Events.SERVER_STARTED.listen(server -> {currentServer=server; publish(server);});
        Events.SERVER_STOPPED.listen(server -> {if (currentServer==server) clearWorld();});
        Events.SERVER_TICK_PRE.listen((server, timer) -> {
            if (resources != server.getResourceManager())
                publish(server);
        });
        if (types.values().stream().noneMatch(t -> t.networkCodec() != null))
            return;
        String version = types.values()
                             .stream()
                             .filter(DataMapType::mandatorySync)
                             .map(t -> t.registryKey().identifier() + "/" + t.id())
                             .sorted()
                             .toList()
                             .toString();
        if(optional)PlayNetwork.registerOptionalService(Frame.ID.id(),version,PacketFlow.CLIENTBOUND,Frame.ID,DataMapWire.CODEC,DataMaps::receive,true);
        else PlayNetwork.register(Frame.ID.id(),version,PacketFlow.CLIENTBOUND,Frame.ID,DataMapWire.CODEC,DataMaps::receive,true);
        Events.PLAYER_LOGIN.listen(player -> send(player,!optional));
    }
    private static void send(net.minecraft.server.level.ServerPlayer player, boolean mandatory) {
        if(mandatory || ((PlayNetwork.Peer)player.connection).hasChannel(Frame.ID))
            for(var frame:snapshot)player.connection.send(new ClientboundCustomPayloadPacket(frame));
    }
    private static Staged readMaps(ResourceManager manager,RegistryAccess access){
        Map<DataMapType<?,?>, Map<ResourceKey<?>,Object>> result=new HashMap<>();
        JsonArray wire=new JsonArray();
        var tags=ConditionalData.tags(manager,access);
        for(var type:types.values())load(type,access,manager,tags,result,wire);
        return new Staged(Map.copyOf(result),DataMapWire.encode(wire));
    }
    private static void publish(MinecraftServer server){
        var manager=server.getResourceManager();
        var staged=pending.remove(manager);
        resources=manager;
        if(staged==null)return;
        serverValues=staged.values;
        snapshot=staged.packets;
        updated(server.registryAccess(),staged.values.keySet(),DataMapsUpdatedEvent.UpdateCause.SERVER_RELOAD);
        boolean mandatory=types.values().stream().anyMatch(DataMapType::mandatorySync);
        for(var player:server.getPlayerList().getPlayers())send(player,mandatory);
    }
    private static <R, T> void load(DataMapType<R, T> type, RegistryAccess access, ResourceManager manager, ConditionalData.Tags tags,
                                    Map<DataMapType<?, ?>, Map<ResourceKey<?>, Object>> result,
                                    JsonArray wire) {
        var registry = access.lookupOrThrow(type.registryKey());
        var data = new LinkedHashMap<ResourceKey<?>, Object>();
        var provenance=new HashMap<ResourceKey<R>,com.mojang.datafixers.util.Either<TagKey<R>,ResourceKey<R>>>();
        @SuppressWarnings("unchecked") var advanced=type instanceof AdvancedDataMapType<?,?,?>
            ? (AdvancedDataMapType<R,T,?>)type : null;
        var registryId = type.registryKey().identifier();
        String sub = registryId.getNamespace().equals("minecraft")
                         ? registryId.getPath()
                         : registryId.getNamespace() + "/" + registryId.getPath();
        var file = type.id().withPath("data_maps/" + sub + "/" + type.id().getPath() + ".json");
        var ops = access.createSerializationContext(JsonOps.INSTANCE);
        for (var resource : manager.getResourceStack(file))
            try (var reader = resource.openAsReader()) {
                var doc = JsonParser.parseReader(reader).getAsJsonObject();
                if (!ConditionalData.allows(doc,manager,"neoforge:conditions","forge:conditions","conditions"))continue;
                if (doc.has("replace") && !(doc.get("replace").isJsonPrimitive() && doc.getAsJsonPrimitive("replace").isBoolean()))
                    throw new JsonParseException("Expected boolean data map replace");
                if (doc.has("replace") && doc.get("replace").getAsBoolean())
                    {data.clear();provenance.clear();}
                for (var e : (doc.has("values") ? doc.getAsJsonObject("values") : new com.google.gson.JsonObject()).entrySet()) {
                    var v = e.getValue();
                    if (v.isJsonObject() && !ConditionalData.allows(v.getAsJsonObject(), manager,
                            "neoforge:conditions", "forge:conditions")) continue;
                    var decoded = v.isJsonObject() && v.getAsJsonObject().has("value")
                        ? type.codec().parse(ops,v.getAsJsonObject().get("value")) : type.codec().parse(ops,v);
                    if(decoded.error().isPresent() && v.isJsonObject() && v.getAsJsonObject().has("value"))
                        decoded=type.codec().parse(ops,v);
                    T parsed=decoded.getOrThrow();
                    boolean replace=v.isJsonObject() && v.getAsJsonObject().has("replace") && v.getAsJsonObject().get("replace").getAsBoolean();
                    for (var key : keys(registry, tags, e.getKey())){
                        if(advanced==null){data.put(key,parsed);continue;}
                        com.mojang.datafixers.util.Either<TagKey<R>,ResourceKey<R>> source=e.getKey().startsWith("#")
                            ? com.mojang.datafixers.util.Either.left(TagKey.create(registry.key(),Identifier.parse(e.getKey().substring(1))))
                            : com.mojang.datafixers.util.Either.right(key);
                        @SuppressWarnings("unchecked") T old=(T)data.get(key);
                        data.put(key,old==null || replace?parsed:advanced.merger().merge(registry,provenance.get(key),old,source,parsed));
                        provenance.put(key,source);
                    }
                }
                if (doc.has("remove")) {
                    for (var entry : doc.getAsJsonArray("remove")) {
                        JsonElement key = entry;
                        DataMapValueRemover<R,T> remover=null;
                        if (entry.isJsonObject()) {
                            var removal = entry.getAsJsonObject();
                            if (!ConditionalData.allows(removal, manager,"neoforge:conditions","forge:conditions","conditions")) continue;
                            if(removal.has("remover")){
                                if(advanced==null)throw new JsonParseException("A remover requires an advanced data map");
                                remover=advanced.remover().parse(ops,removal.get("remover")).getOrThrow();
                            }
                            key = removal.has("key") ? removal.get("key") : removal.get("value");
                        }
                        for (var member : keys(registry, tags, ConditionalData.string(key,"remove key"))){
                            @SuppressWarnings("unchecked") T old=(T)data.get(member);
                            if(old==null)continue;
                            var changed=remover==null?Optional.<T>empty():remover.remove(old,registry,provenance.get(member),registry.getValue(member));
                            if(changed.isPresent())data.put(member,changed.get());
                            else {data.remove(member);provenance.remove(member);}
                        }
                    }
                }
            } catch (IOException | RuntimeException e) {
                throw new IllegalArgumentException("Data map " + file+" in "+resource.sourcePackId(), e);
            }
        result.put(type, Map.copyOf(data));
        if (type.networkCodec() != null) {
            var row = new JsonObject();
            row.addProperty("registry", registryId.toString());
            row.addProperty("id", type.id().toString());
            var members = new JsonObject();
            for (var e : data.entrySet()) {
                @SuppressWarnings("unchecked") T value = (T)e.getValue();
                members.add(e.getKey().identifier().toString(),
                            type.networkCodec().encodeStart(ops, value).getOrThrow());
            }
            row.add("values", members);
            wire.add(row);
        }
    }
    private static <R> List<ResourceKey<R>> keys(Registry<R> registry, ConditionalData.Tags tags, String name) {
        if (name.startsWith("#"))
            return tags.getTag(TagKey.create(registry.key(), Identifier.parse(name.substring(1)))).stream()
                .flatMap(h -> h.unwrapKey().stream())
                .toList();
        var key = ResourceKey.create(registry.key(), Identifier.parse(name));
        return registry.get(key).isPresent() ? List.of(key) : List.of();
    }
    private static synchronized void receive(Frame frame, PlayNetwork.Context context) {
        var rows=receiver.accept(frame);
        if(rows==null)return;
        var access=PlayNetwork.localPlayer().registryAccess();
        Map<DataMapType<?, ?>, Map<ResourceKey<?>, Object>> result = new HashMap<>();
        var ops = access.createSerializationContext(JsonOps.INSTANCE);
        for (var el : rows) {
            var row = el.getAsJsonObject();
            var id = new Id(Identifier.parse(row.get("registry").getAsString()),
                            Identifier.parse(row.get("id").getAsString()));
            var type = types.get(id);
            if (type == null)
                continue;
            if (type.networkCodec() == null || result.containsKey(type))
                throw new IllegalArgumentException("Invalid synced data map " + id);
            Map<ResourceKey<?>, Object> entries = new HashMap<>();
            for (var e : row.getAsJsonObject("values").entrySet())
                entries.put(ResourceKey.create(type.registryKey(), Identifier.parse(e.getKey())),
                            type.networkCodec().parse(ops, e.getValue()).getOrThrow());
            result.put(type, Map.copyOf(entries));
        }
        if (types.values().stream().anyMatch(t -> t.mandatorySync() && !result.containsKey(t)))
            throw new IllegalArgumentException("Missing mandatory registry data map");
        clientValues = Map.copyOf(result);
        updated(access,result.keySet(),DataMapsUpdatedEvent.UpdateCause.CLIENT_SYNC);
    }
    private static void updated(RegistryAccess access,Collection<DataMapType<?,?>> published,DataMapsUpdatedEvent.UpdateCause cause){
        if(!NeoBus.clientEvent(DataMapsUpdatedEvent.class))return;
        var seen=new HashSet<ResourceKey<?>>();
        for(var type:published)if(seen.add(type.registryKey()))access.lookup(type.registryKey()).ifPresent(registry->
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new DataMapsUpdatedEvent(access,registry,cause)));
    }
    private record Reverse(Map<?,?> source,Map<net.minecraft.world.level.block.Block,net.minecraft.world.level.block.Block> blocks){}
    private static final Map<DataMapType<?,?>,Reverse> reverse=new IdentityHashMap<>();
    public static net.minecraft.world.level.block.Block wax(net.minecraft.world.level.block.Block block){
        var entry=(net.neoforged.neoforge.registries.datamaps.builtin.Waxable)holder(block.builtInRegistryHolder(),NeoForgeDataMaps.WAXABLES);
        return entry==null?null:entry.waxed();
    }
    public static net.minecraft.world.level.block.Block oxide(net.minecraft.world.level.block.Block block){
        var entry=(net.neoforged.neoforge.registries.datamaps.builtin.Oxidizable)holder(block.builtInRegistryHolder(),NeoForgeDataMaps.OXIDIZABLES);
        return entry==null?null:entry.nextOxidationStage();
    }
    public static net.minecraft.world.level.block.Block previous(net.minecraft.world.level.block.Block block,boolean wax){
        return inverse(wax).get(block);
    }
    public static synchronized Map<net.minecraft.world.level.block.Block,net.minecraft.world.level.block.Block> inverse(boolean wax){
        var type=wax?NeoForgeDataMaps.WAXABLES:NeoForgeDataMaps.OXIDIZABLES;
        var entries=all(type);
        var cached=reverse.get(type);
        if(cached==null || cached.source!=entries){
            var inverse=new IdentityHashMap<net.minecraft.world.level.block.Block,net.minecraft.world.level.block.Block>();
            for(var row:entries.entrySet().stream().sorted(java.util.Comparator.comparing(e->e.getKey().identifier())).toList()){
                var to=row.getValue() instanceof net.neoforged.neoforge.registries.datamaps.builtin.Waxable w?w.waxed():
                    ((net.neoforged.neoforge.registries.datamaps.builtin.Oxidizable)row.getValue()).nextOxidationStage();
                net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(row.getKey().identifier()).ifPresent(from->inverse.putIfAbsent(to,from));
            }
            cached=new Reverse(entries,inverse);reverse.put(type,cached);
        }
        return Collections.unmodifiableMap(cached.blocks);
    }
    public static java.util.Optional<net.minecraft.world.level.block.state.BlockState> unwax(net.minecraft.world.level.block.state.BlockState state){
        var block=previous(state.getBlock(),true);
        if(block==null)block=net.minecraft.world.item.HoneycombItem.WAX_OFF_BY_BLOCK.get().get(state.getBlock());
        return Optional.ofNullable(block).map(b->b.withPropertiesOf(state));
    }
    public static net.minecraft.world.level.block.Block firstOxide(net.minecraft.world.level.block.Block block){
        var seen=Collections.newSetFromMap(new IdentityHashMap<net.minecraft.world.level.block.Block,Boolean>());
        for(var current=block;seen.add(current);){
            var previous=net.minecraft.world.level.block.WeatheringCopper.getPrevious(current);
            if(previous.isEmpty())return current;
            current=previous.get();
        }
        throw new IllegalArgumentException("Cyclic oxidation data map for "+block);
    }
    public static net.minecraft.world.level.block.Block materialTransition(
            Map<net.minecraft.world.level.block.Block,net.minecraft.world.level.block.Block> vanilla,
            net.minecraft.world.level.block.Block block,int operation){
        var value=switch(operation){case 0->wax(block);case 1->oxide(block);case 2->previous(block,false);
            default->throw new IllegalArgumentException("Unknown transition "+operation);};
        return value!=null?value:vanilla.get(block);
    }
    public static boolean compostable(net.minecraft.world.item.ItemStack stack) { return compost(stack)>=0; }
    public static float compost(net.minecraft.world.item.ItemStack item){
        var value=(net.neoforged.neoforge.registries.datamaps.builtin.Compostable)holder(item.typeHolder(),NeoForgeDataMaps.COMPOSTABLES);
        return value==null?net.minecraft.world.level.block.ComposterBlock.COMPOSTABLES.getOrDefault(item.getItem(),-1f):value.chance();
    }
    public static Object holder(Holder<?> holder, DataMapType<?, ?> type) {
        return holder.unwrapKey().map(k -> lookup(type, k)).orElse(null);
    }
    public static Object lookup(DataMapType<?, ?> type, ResourceKey<?> key) { return all(type).get(key); }
    public static Map<ResourceKey<?>, Object> all(DataMapType<?, ?> type) {
        var server=currentServer;
        var values=server!=null ? serverValues : clientValues;
        return values.getOrDefault(type, Map.of());
    }
    public static void close() {
        net.neoforged.neoforge.common.DataMapHooks.didHaveToFallbackToVanillaMaps=false;
        types.clear();
        synchronized(DataMaps.class){reverse.clear();}
        clearWorld();clearClient();
    }
    public static synchronized void clearClient(){receiver.reset();clientValues=Map.of();}
    private static void clearWorld() {
        currentServer=null;
        serverValues = Map.of();
        pending.clear();
        resources = null;
        snapshot = List.of();
    }
}
