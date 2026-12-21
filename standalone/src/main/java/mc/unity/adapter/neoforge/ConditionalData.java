package mc.unity.adapter.neoforge;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.flag.FeatureFlags;
import mc.unity.core.ReloadTags;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import mc.unity.runtime.Platforms;

/** Check mod-owned conditional data before vanilla decodes registry references. Higher-priority
 * packs remain free to replace a definition, including one carrying the same resource id. */
public final class ConditionalData {
    private static final Set<String> warned=java.util.concurrent.ConcurrentHashMap.newKeySet();
    private record Session(RegistryAccess access, ReloadTags tags, FeatureFlagSet features) {}
    private static final Map<ResourceManager,Session> contexts=Collections.synchronizedMap(new WeakHashMap<>());

    public static void bind(ResourceManager resources, LayeredRegistryAccess<?> layers,
                            List<Registry.PendingTags<?>> pending, FeatureFlagSet features) {
        contexts.put(resources,new Session(layers.compositeAccess(),new ReloadTags(pending),features));
    }

    static Tags tags(ResourceManager manager, RegistryAccess access) {
        var session=contexts.computeIfAbsent(manager,unused->new Session(
            access!=null ? access : RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY),
            new ReloadTags(List.of()),FeatureFlags.VANILLA_SET));
        return new Tags(session,manager);
    }

    record Tags(Session session, ResourceManager manager) implements ICondition.IContext {
        @Override public RegistryAccess registryAccess(){return session.access;}
        @Override public FeatureFlagSet enabledFeatures(){return session.features;}
        @Override public <T> boolean isTagLoaded(TagKey<T> key) {
            session.tags.load(key,session.access,manager);
            return session.tags.contains(key,session.access);
        }
        @Override public <T> Collection<Holder<T>> getTag(TagKey<T> key) {
            session.tags.load(key,session.access,manager);
            return session.tags.values(key,session.access);
        }
    }

    static String string(JsonElement element, String name) {
        if(element==null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString() ||
                element.getAsString().isBlank())throw new JsonParseException("Expected a non-blank string for "+name);
        return element.getAsString();
    }
    private static boolean enabled(JsonObject condition,ICondition.IContext tags) {
        String type=string(condition.get("type"),"type");
        String operation=type.startsWith("forge:") ? "neoforge:"+type.substring(6) : type;
        return switch(operation){
            case "neoforge:true", "neoforge:always" -> true;
            case "neoforge:false", "neoforge:never" -> false;
            case "neoforge:mod_loaded" -> Platforms.present(string(condition.get("modid"),"modid"));
            case "neoforge:item_exists" -> BuiltInRegistries.ITEM.containsKey(Identifier.parse(string(condition.get("item"),"item")));
            case "neoforge:not" -> !enabled(condition.getAsJsonObject("value"),tags);
            case "neoforge:and", "neoforge:or" -> {
                boolean conjunction=operation.endsWith(":and");
                boolean result=conjunction;
                for(var child:condition.getAsJsonArray("values")){
                    if(!child.isJsonObject())throw new JsonParseException("Expected an object in values");
                    boolean matches=enabled(child.getAsJsonObject(),tags);
                    result=conjunction ? result && matches : result || matches;
                }
                yield result;
            }
            case "neoforge:tag_empty" -> tags.getTag(TagKey.create(
                ResourceKey.createRegistryKey(Identifier.parse(condition.has("registry")?string(condition.get("registry"),"registry"):"minecraft:item")),
                Identifier.parse(string(condition.get("tag"),"tag")))).isEmpty();
            default -> {
                var forge=net.minecraftforge.registries.ForgeRegistries.CONDITION_SERIALIZERS;
                if(forge!=null && forge.get().containsKey(Identifier.parse(type))){
                    var context=new net.minecraftforge.common.crafting.conditions.ICondition.IContext(){
                        public <T> Collection<Holder<T>> getTag(TagKey<T> key){return tags.getTag(key);}
                    };
                    var ops=context.wrap(tags.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE));
                    yield forge.get().getValue(Identifier.parse(type)).codec().parse(ops,condition).getOrThrow().test(context,ops);
                }
                var codec=net.neoforged.neoforge.registries.NeoForgeRegistries.CONDITION_SERIALIZERS.getOptional(Identifier.parse(type))
                    .orElseThrow(()->new IllegalArgumentException("Unknown data condition "+type));
                yield codec.codec().parse(tags.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE),condition).getOrThrow().test(tags);
            }
        };
    }
    public static boolean allows(JsonObject value,ResourceManager manager,String... keys) {
        return allows(value,tags(manager,null),keys);
    }
    private static boolean allows(JsonObject value,ICondition.IContext tags,String... keys){
        if(value.has("forge:condition") && !enabled(value.getAsJsonObject("forge:condition"),tags))return false;
        for(String key:keys) if(value.has(key)){
            if(!value.get(key).isJsonArray())throw new JsonParseException("Expected an array for "+key);
            for(var condition:value.getAsJsonArray(key))
                if(!enabled(condition.getAsJsonObject(),tags))return false;
        }
        return true;
    }
    /** Registry data is decoded before the server reload listeners are constructed. */
    public static <O> boolean biomeEnabled(com.mojang.serialization.DynamicOps<O> ops,O input) {
        var optional=ops.getMap(input).result();
        if(optional.isEmpty())return true;
        var doc=new JsonObject();
        for(String key:List.of("conditions","neoforge:conditions","forge:conditions")){
            var value=optional.get().get(key);
            if(value!=null)doc.add(key,ops.convertTo(com.mojang.serialization.JsonOps.INSTANCE,value));
        }
        if(doc.isEmpty())return true;
        var vanilla=RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var context=new ICondition.IContext(){
            @Override public RegistryAccess registryAccess(){return vanilla;}
            @Override public HolderGetter.Provider registries(){
                if(!(ops instanceof net.minecraft.resources.RegistryOps<?> lookup))return vanilla;
                return new HolderGetter.Provider() {
                    public <R> Optional<? extends HolderGetter<R>> lookup(ResourceKey<? extends Registry<? extends R>> key) {
                        return lookup.getter(key);
                    }
                };
            }
            @Override public <R> boolean isTagLoaded(TagKey<R> tag){return registries().get(tag).isPresent();}
            @Override public <R> Collection<Holder<R>> getTag(TagKey<R> tag){
                return registries().get(tag).map(set->ReloadTags.stream(set).toList()).orElseGet(List::of);
            }
        };
        return allows(doc,context,"conditions","neoforge:conditions","forge:conditions");
    }

    // Generated self-drop tables can outlive optional registrations. Do not touch arbitrary
    // user packs, multiple alternatives, active blocks, or other-item drops.
    private static boolean orphanSelfDrop(Identifier file,Resource source,JsonObject root){
        String path=file.getPath();
        String prefix="loot_table/blocks/";
        if(!path.startsWith(prefix) || !path.endsWith(".json"))return false;
        String owner=source.sourcePackId();
        if(source.source() instanceof net.fabricmc.fabric.api.resource.v1.pack.ModPackResources module){
            var metadata=module.getFabricModMetadata();
            if(metadata!=null)owner=metadata.getId();
        }
        if(!owner.equals("unity/"+file.getNamespace()) && !owner.equals(file.getNamespace()))return false;
        String local=path.substring(prefix.length(),path.length()-5);
        if(local.isEmpty())return false;
        var id=Identifier.fromNamespaceAndPath(file.getNamespace(),local);
        if(BuiltInRegistries.BLOCK.containsKey(id) || BuiltInRegistries.ITEM.containsKey(id))return false;
        if(!new JsonPrimitive("minecraft:block").equals(root.get("type")) || !root.has("pools") ||
           !root.get("pools").isJsonArray() || root.getAsJsonArray("pools").size()!=1)return false;
        var pool=root.getAsJsonArray("pools").get(0);
        if(!pool.isJsonObject() || !pool.getAsJsonObject().has("entries"))return false;
        var list=pool.getAsJsonObject().get("entries");
        if(!list.isJsonArray() || list.getAsJsonArray().size()!=1 || !list.getAsJsonArray().get(0).isJsonObject())return false;
        var entry=list.getAsJsonArray().get(0).getAsJsonObject();
        return new JsonPrimitive("minecraft:item").equals(entry.get("type")) &&
               new JsonPrimitive(id.toString()).equals(entry.get("name"));
    }
    public static Map<Identifier,Resource> select(Map<Identifier,Resource> input,net.minecraft.server.packs.resources.ResourceManager resources){
        Map<Identifier,Resource> selected=null;
        var tags=tags(resources,null);
        for(var candidate:input.entrySet()){
            var id=candidate.getKey();var resource=candidate.getValue();String path=id.getPath();
            if(!(path.startsWith("recipe/")||path.startsWith("loot_table/")||path.startsWith("advancement/")||path.startsWith("data_maps/")) || !path.endsWith(".json"))continue;
            // Vanilla's own pack contains no mod conditions. A data pack can override the same ID.
            if (resource.sourcePackId().equals("vanilla")) continue;
            boolean passed=true;String reason="";
            try {
                byte[] bytes;try(var stream=resource.open()){bytes=stream.readAllBytes();}
                String json=new String(bytes,StandardCharsets.UTF_8);
                if(!path.startsWith("loot_table/blocks/") && !json.contains("\"neoforge:conditions\"") && !json.contains("\"forge:conditions\"") && !json.contains("\"forge:condition\""))continue;
                var doc=JsonParser.parseString(json).getAsJsonObject();
                passed=allows(doc,tags,"neoforge:conditions","forge:conditions");
                if(!passed)reason="conditions not satisfied";
                else if(orphanSelfDrop(id,resource,doc)){
                    passed=false;
                    reason="generated self-drop references an unregistered block and item";
                    if(warned.add("self-drop "+id))com.mojang.logging.LogUtils.getLogger().warn(
                        "Inactive generated loot table {} in {}: {}",id,resource.sourcePackId(),reason);
                }
            } catch (RuntimeException | IOException failure) {
                passed=false;reason=String.valueOf(failure.getMessage());
                String problem=id+" in "+resource.sourcePackId()+": "+reason;
                if(warned.add(problem))com.mojang.logging.LogUtils.getLogger().warn("Skipping conditional resource {}",problem);
            }
            if(!passed) {
                if(selected==null)selected=new LinkedHashMap<>(input);
                selected.remove(id);
                if(Boolean.getBoolean("mc.unity.contentQA"))System.out.println("[Unity data] Inactive "+id+" in "+resource.sourcePackId()+" due to "+reason);
            }
        }
        return selected==null?input:selected;
    }
    public static void clear(){warned.clear();contexts.clear();}
}
