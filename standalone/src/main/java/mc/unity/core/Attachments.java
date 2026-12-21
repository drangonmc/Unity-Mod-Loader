package mc.unity.core;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.*;
import java.util.*;
import mc.unity.adapter.forge.AttachedCapabilities;
import net.minecraft.nbt.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.*;

/** Keys live in the mod session. Values live in the holder and travel with its vanilla save record. */
public final class Attachments {
    public interface Owner {
        Attachments unity$attachments(boolean create);
    }
    public interface Key<T> {
        Identifier id();
        Codec<T> codec();
        default Codec<T> codec(Owner owner) {return codec();}
        default <O> Optional<O> encoded(Owner owner,DynamicOps<O> ops,T value) {
            var codec=owner==null?codec():codec(owner);
            return codec==null?Optional.empty():Optional.of(codec.encodeStart(ops,value).getOrThrow());
        }
        default boolean copyOnDeath() { return false; }
        default T copy(T value, Owner target, net.minecraft.core.HolderLookup.Provider lookup) {
            var codec = codec(target);
            if (codec == null)
                return value;
            var ops = lookup.createSerializationContext(NbtOps.INSTANCE);
            return codec.parse(ops, codec.encodeStart(ops, value).getOrThrow()).getOrThrow();
        }
    }
    @SuppressWarnings("unchecked")
    private static <T> void copyKey(Key<T> key, Object value, Owner target, net.minecraft.core.HolderLookup.Provider lookup) {
        T copy = key.copy((T)value, target, lookup);
        if (copy != null)
            set(target, key, copy);
    }
    public static void respawn(net.minecraft.server.level.ServerPlayer next,
                               net.minecraft.server.level.ServerPlayer old, boolean alive) {
        var data = ((Owner)old).unity$attachments(false);
        if (data == null)
            return;
        var target = (Owner)next;
        var copy=data.snapshot();
        copy.values.forEach((key,value)->{
            if(alive || key.copyOnDeath())copyKey(key,value,target,next.registryAccess());
        });
        if(alive && !copy.unknown.isEmpty()){
            var to=target.unity$attachments(true);
            synchronized(to){to.unknown=copy.unknown;to.owner=target;}
        }
    }
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private static final String FIELD = "neoforge:attachments";
    private static final String LEGACY_FIELD = "unity:attachments";
    private volatile net.minecraft.core.HolderLookup.Provider savedLookup;
    private volatile CompoundTag pendingForge;
    private static final Map<Identifier, Key<?>> keys = new LinkedHashMap<>();
    private final Map<Key<?>, Object> values = new IdentityHashMap<>();
    private volatile Owner owner;
    private CompoundTag lastGood = new CompoundTag();
    private CompoundTag unknown = new CompoundTag();
    public static synchronized void register(Key<?> key) {
        if (keys.putIfAbsent(key.id(), key) != null)
            throw new IllegalArgumentException("Duplicate attachment " + key.id());
    }
    public static synchronized Key<?> lookup(Identifier id){return keys.get(id);}
    public static List<Key<?>> presentKeys(Owner owner){
        var state=owner.unity$attachments(false);
        if(state==null)return List.of();
        synchronized(state){return List.copyOf(state.values.keySet());}
    }
    static synchronized void clear() { keys.clear(); }
    public synchronized boolean any() { return !values.isEmpty() || !unknown.isEmpty(); }
    @SuppressWarnings("unchecked")
    public static <T> T find(Owner owner, Key<T> key) {
        var data = owner.unity$attachments(false);
        if (data == null) return null;
        if(data.owner!=owner)data.owner=owner;
        String name;
        Tag raw;
        synchronized(data){
            var existing=data.values.get(key);
            if(existing!=null)return (T)existing;
            if(data.unknown.isEmpty())return null;
            name=key.id().toString();
            raw=data.unknown.get(name);
        }
        if(raw==null || key.codec()!=null)return null;
        try {
            var bound=key.codec(owner);
            if(bound!=null){
                var lookup=data.savedLookup;
                if(owner instanceof net.minecraft.world.entity.Entity e)lookup=e.registryAccess();
                else if(owner instanceof BlockEntity tile && tile.getLevel()!=null)lookup=tile.getLevel().registryAccess();
                else if(owner instanceof net.minecraft.world.level.Level level)lookup=level.registryAccess();
                var ops=lookup==null?NbtOps.INSTANCE:lookup.createSerializationContext(NbtOps.INSTANCE);
                var decoded=bound.parse(ops,raw.copy()).getOrThrow();
                synchronized(data){
                    if(data.unknown.get(name)==raw && !data.values.containsKey(key)){
                        data.lastGood.put(name,raw.copy());
                        data.values.put(key,decoded);
                        data.unknown.remove(name);
                    }
                }
            }
        } catch(RuntimeException failure){LOGGER.warn("Preserving unreadable bound attachment {}",name,failure);}
        synchronized(data){return (T)data.values.get(key);}
    }
    @SuppressWarnings("unchecked")
    public static <T> T set(Owner owner, Key<T> key, T value) {
        var data = owner.unity$attachments(value != null);
        if (data == null) return null;
        String name = key.id().toString();
        T old;
        synchronized(data){
            data.owner=owner;
            if(value==null)data.lastGood.remove(name);
            else if(data.unknown.contains(name))data.lastGood.put(name,data.unknown.get(name).copy());
            data.unknown.remove(name);
            old=(T)(value==null ? data.values.remove(key) : data.values.put(key,value));
        }
        markChanged(owner);
        return old;
    }
    private static void markChanged(Owner owner){
        if(owner instanceof net.minecraft.server.level.ServerLevel l){
            var storage=l.getDataStorage();
            synchronized(storage){storage.computeIfAbsent(DimensionState.TYPE).setDirty();}
        }
        if(owner instanceof BlockEntity tile)tile.setChanged();
        if(owner instanceof net.minecraft.world.level.chunk.ChunkAccess chunk)chunk.markUnsaved();
    }
    /** A default created by a read must not overwrite a quarantined value on the next save. */
    public static <T> void initialize(Owner owner, Key<T> key, T value) {
        initializeOrGet(owner,key,value);
    }
    @SuppressWarnings("unchecked")
    public static <T> T initializeOrGet(Owner owner, Key<T> key, T value) {
        var state=owner.unity$attachments(true);
        var name=key.id().toString();
        synchronized(state){
            state.owner=owner;
            var existing=state.values.putIfAbsent(key,value);
            if(existing!=null)return (T)existing;
            if(state.unknown.contains(name))return value;
        }
        markChanged(owner);
        return value;
    }
    private synchronized Attachments snapshot() {
        var copy=new Attachments();
        copy.values.putAll(values);
        copy.owner=owner;
        copy.savedLookup=savedLookup;
        copy.unknown=unknown.copy();
        copy.lastGood=lastGood.copy();
        copy.pendingForge=pendingForge==null?null:pendingForge.copy();
        return copy;
    }
    private <O, T> void encodeEntry(RecordBuilder<O> result, DynamicOps<O> ops, Key<T> key) {
        String name = key.id().toString();
        if (unknown.contains(name)) return;
        try {
            @SuppressWarnings("unchecked") T value = (T)values.get(key);
            var saved=key.encoded(owner,ops,value);
            if(saved.isEmpty()){
                lastGood.remove(name);
                return;
            }
            O encoded=saved.get();
            var raw = ops.convertTo(NbtOps.INSTANCE, encoded);
            lastGood.put(name, raw.copy());
            result.add(name, encoded);
            return;
        } catch (RuntimeException failure) {
            LOGGER.warn("Could not encode attachment {}; previous serialized value available: {}",
                        name, lastGood.contains(name), failure);
        }
        var saved = lastGood.get(name);
        if (saved != null) result.add(name, NbtOps.INSTANCE.convertTo(ops, saved));
    }
    private static final class DimensionState extends net.minecraft.world.level.saveddata.SavedData {
        final Attachments values;
        DimensionState(Attachments data){values=data;}
        static final net.minecraft.world.level.saveddata.SavedDataType<DimensionState> TYPE=new net.minecraft.world.level.saveddata.SavedDataType<>(
            Identifier.parse("unity:attachments"),()->new DimensionState(new Attachments()),CODEC.xmap(DimensionState::new,s->s.values),null);
    }
    public static Attachments ofLevel(net.minecraft.server.level.ServerLevel level,boolean create){
        var storage=level.getDataStorage();
        synchronized(storage){
            var state=create?storage.computeIfAbsent(DimensionState.TYPE):storage.get(DimensionState.TYPE);
            if(state==null)return null;
            state.values.owner=(Owner)level;
            state.values.savedLookup=level.registryAccess();
            return state.values;
        }
    }
    private static final Codec<Attachments> CODEC = new Codec<>() {
        public <O> DataResult<O> encode(Attachments data, DynamicOps<O> ops, O prefix) {
            var live=data;
            data=live.snapshot();
            var result = ops.mapBuilder();
            for (var e : data.unknown.entrySet())
                result.add(e.getKey(), NbtOps.INSTANCE.convertTo(ops, e.getValue()));
            for (var key : data.values.keySet())
                if (!(key==PluginData.KEY && data.owner instanceof net.minecraft.world.entity.Entity))
                    data.encodeEntry(result, ops, key);
            synchronized(live){
                for(var entry:data.values.entrySet()){
                    var key=entry.getKey();
                    var name=key.id().toString();
                    if(live.values.get(key)==entry.getValue()){
                        if(data.lastGood.contains(name))live.lastGood.put(name,data.lastGood.get(name).copy());
                        else live.lastGood.remove(name);
                    }
                }
            }
            return result.build(prefix);
        }
        public <O> DataResult<Pair<Attachments, O>> decode(DynamicOps<O> ops, O input) {
            return ops.getMap(input).flatMap(map -> {
                var data = new Attachments();
                for (var entry : map.entries().toList()) {
                    var nameResult = ops.getStringValue(entry.getFirst());
                    if (nameResult.result().isEmpty()) {
                        LOGGER.warn("Ignoring attachment with a non-string key");
                        continue;
                    }
                    String name = nameResult.result().orElseThrow();
                    var id = Identifier.tryParse(name);
                    var key = id == null ? null : lookup(id);
                    if (key != null && key.codec() != null) {
                        try {
                            var decoded = key.codec().parse(ops, entry.getSecond());
                            if (decoded.result().isPresent()) {
                                data.lastGood.put(name, ops.convertTo(NbtOps.INSTANCE, entry.getSecond()).copy());
                                data.values.put(key, decoded.result().orElseThrow());
                                continue;
                            }
                            LOGGER.warn("Preserving unreadable attachment {}: {}", name,
                                        decoded.error().orElseThrow().message());
                        } catch (RuntimeException invalid) {
                            LOGGER.warn("Preserving unreadable attachment {}: {}", name, invalid.toString());
                        }
                    }
                    try {
                        data.unknown.put(name, ops.convertTo(NbtOps.INSTANCE, entry.getSecond()).copy());
                    } catch (RuntimeException invalid) {
                        LOGGER.warn("Cannot represent attachment {} as NBT: {}", name, invalid.toString());
                    }
                }
                return DataResult.success(Pair.of(data, ops.empty()));
            });
        }
    };
    public interface Serialized {
        CompoundTag unity$raw();
        void unity$raw(CompoundTag value);
        CompoundTag unity$rawCaps();
        void unity$rawCaps(CompoundTag value);
    }
    public static void parsed(Serialized record, CompoundTag source) {
        if(record==null)return;
        source.getCompound("ForgeCaps").ifPresent(tag->record.unity$rawCaps(tag.copy()));
        source.getCompound(FIELD).or(()->source.getCompound(LEGACY_FIELD)).ifPresent(tag -> record.unity$raw(tag.copy()));
    }
    public static void written(CompoundTag output, Serialized record) {
        var raw = record.unity$raw();
        if(raw!=null)output.put(FIELD,raw.copy());
        var caps=record.unity$rawCaps();
        if(caps!=null)output.put("ForgeCaps",caps.copy());
    }
    private static Owner realChunk(net.minecraft.world.level.chunk.ChunkAccess chunk) {
        if (chunk instanceof net.minecraft.world.level.chunk.ImposterProtoChunk wrapper)
            chunk = wrapper.getWrapped();
        return (Owner)chunk;
    }
    public static void pack(Serialized record, net.minecraft.server.level.ServerLevel level,
                            net.minecraft.world.level.chunk.ChunkAccess chunk) {
        var owner=realChunk(chunk);
        var data=owner.unity$attachments(false);
        if(owner instanceof AttachedCapabilities.Owner caps)
            record.unity$rawCaps(AttachedCapabilities.write(caps,level.registryAccess()));
        else if(data!=null && data.pendingForge!=null)record.unity$rawCaps(data.pendingForge.copy());
        if(data!=null)data.owner=owner;
        if (data != null && data.any())
            record.unity$raw(
                (CompoundTag)CODEC
                    .encodeStart(level.registryAccess().createSerializationContext(NbtOps.INSTANCE), data)
                    .getOrThrow())
        ;
    }
    public static void unpack(net.minecraft.world.level.chunk.ProtoChunk proto, Serialized record,
                              net.minecraft.server.level.ServerLevel level) {
        var raw = record.unity$raw();
        var owner=realChunk(proto);
        if (raw != null) {
            var decoded =
                CODEC.parse(level.registryAccess().createSerializationContext(NbtOps.INSTANCE), raw);
            decoded.resultOrPartial(reason -> LOGGER.warn("Cannot load chunk attachments: {}", reason))
                .ifPresent(value -> {value.savedLookup=level.registryAccess();copy(value,owner);});
        }
        var forge=record.unity$rawCaps();
        if(forge!=null){
            if(owner instanceof AttachedCapabilities.Owner caps)AttachedCapabilities.read(caps,level.registryAccess(),forge);
            else{
                var data=owner.unity$attachments(true);
                data.savedLookup=level.registryAccess();
                data.pendingForge=forge.copy();
                data.owner=owner;
            }
        }
    }
    public static void promote(Owner target, net.minecraft.world.level.chunk.ProtoChunk proto) {
        var data = realChunk(proto).unity$attachments(false);
        if(data==null)return;
        copy(data,target);
        if(data.pendingForge!=null && target instanceof AttachedCapabilities.Owner caps)
            AttachedCapabilities.read(caps,data.savedLookup,data.pendingForge);
    }
    private static void copy(Attachments source, Owner owner) {
        var from=source.snapshot();
        var to=owner.unity$attachments(true);
        synchronized(to){
            to.owner=owner;
            to.savedLookup=from.savedLookup;
            to.values.putAll(from.values);
            to.unknown=from.unknown;
            to.lastGood=from.lastGood;
        }
    }
    public static void save(Owner owner, ValueOutput output) {
        if(owner instanceof mc.unity.adapter.forge.AttachedCapabilities.Owner caps) {
            if(owner instanceof net.minecraft.world.entity.Entity entity)
                mc.unity.adapter.forge.AttachedCapabilities.save(caps,output,entity.registryAccess());
            else if(owner instanceof BlockEntity be && be.getLevel()!=null)
                mc.unity.adapter.forge.AttachedCapabilities.save(caps,output,be.getLevel().registryAccess());
        }
        var data = owner.unity$attachments(false);
        if (data != null && data.any()) {
            data.owner=owner;
            output.store(FIELD, CODEC, data);
            if (owner instanceof net.minecraft.world.entity.Entity) {
                var plugin=Attachments.find(owner,PluginData.KEY);
                if(plugin!=null && !plugin.isEmpty())output.store("BukkitValues",CompoundTag.CODEC,plugin);
            }
        }
    }
    public static void load(Owner owner, ValueInput input) {
        if(owner instanceof mc.unity.adapter.forge.AttachedCapabilities.Owner caps)
            mc.unity.adapter.forge.AttachedCapabilities.load(caps,input);
        var modern=input.read(FIELD,CODEC);
        var saved = modern.or(()->input.read(LEGACY_FIELD,CODEC));
        var plugin=owner instanceof net.minecraft.world.entity.Entity?input.read("BukkitValues",CompoundTag.CODEC):Optional.<CompoundTag>empty();
        var data = owner.unity$attachments(saved.isPresent() || plugin.isPresent());
        if (data == null)
            return;
        synchronized(data){
            data.owner=owner;
            data.values.clear();
            data.unknown=new CompoundTag();
            data.lastGood=new CompoundTag();
            if(saved.isPresent()){
                var decoded=saved.get();
                data.values.putAll(decoded.values);
                data.unknown=decoded.unknown;
                data.lastGood=decoded.lastGood;
            }
            data.savedLookup=input.lookup();
            if(owner instanceof net.minecraft.world.entity.Entity && modern.isPresent()){
                data.values.remove(PluginData.KEY);
                data.unknown.remove(PluginData.KEY.id().toString());
                data.lastGood.remove(PluginData.KEY.id().toString());
            }
            plugin.ifPresent(tag->data.values.put(PluginData.KEY,tag.copy()));
        }
    }
}
