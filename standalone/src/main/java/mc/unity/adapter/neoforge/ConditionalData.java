package mc.unity.adapter.neoforge;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.jar.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import mc.unity.runtime.Platforms;

/** Check mod-owned conditional data before vanilla decodes registry references. Higher-priority
 * packs remain free to replace a definition, including one carrying the same resource id. */
public final class ConditionalData {
    private record Rule(String digest,String requiredItem) {}
    private static volatile Map<Identifier,List<Rule>> rules=Map.of();
    public static void prepare(Collection<JarFile> archives)throws IOException {
        var indexed=new HashMap<Identifier,List<Rule>>();
        try(var input=ConditionalData.class.getResourceAsStream("/mc/unity/optional-data.json")){
            if(input==null)throw new IOException("Missing optional data rules");
            var rows=JsonParser.parseReader(new InputStreamReader(input,StandardCharsets.UTF_8)).getAsJsonArray();
            for(var row:rows){
                var entry=row.getAsJsonObject();var id=Identifier.parse(entry.get("resource").getAsString());
                var rule=new Rule(entry.get("sha256").getAsString(),entry.get("requiresItem").getAsString());
                String path="data/"+id.getNamespace()+"/"+id.getPath();
                for(var jar:archives){
                    if(jar.getJarEntry("META-INF/neoforge.mods.toml")==null)continue;
                    var stored=jar.getJarEntry(path);if(stored==null)continue;
                    try(var file=jar.getInputStream(stored)){
                        if(rule.digest.equals(hash(file))){indexed.computeIfAbsent(id,unused->new ArrayList<>()).add(rule);break;}
                    }
                }
            }
        }
        indexed.replaceAll((key,value)->List.copyOf(value));
        rules=Map.copyOf(indexed);
    }
    private static String hash(InputStream input)throws IOException {
        try {
            var digest=MessageDigest.getInstance("SHA-256");
            try(var reader=new java.security.DigestInputStream(input,digest)){reader.transferTo(OutputStream.nullOutputStream());}
            return HexFormat.of().formatHex(digest.digest());
        } catch(java.security.NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
    }
    private static String hash(byte[] data){
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));}
        catch(java.security.NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    private static boolean enabled(JsonObject condition,Tags tags) {
        String type=condition.get("type").getAsString();
        String operation=type.startsWith("forge:") ? "neoforge:"+type.substring(6) : type;
        return switch(operation){
            case "neoforge:true" -> true;
            case "neoforge:false" -> false;
            case "neoforge:mod_loaded" -> Platforms.present(condition.get("modid").getAsString());
            case "neoforge:item_exists" -> BuiltInRegistries.ITEM.containsKey(Identifier.parse(condition.get("item").getAsString()));
            case "neoforge:not" -> !enabled(condition.getAsJsonObject("value"),tags);
            case "neoforge:and" -> condition.getAsJsonArray("values").asList().stream().allMatch(v->enabled(v.getAsJsonObject(),tags));
            case "neoforge:or" -> condition.getAsJsonArray("values").asList().stream().anyMatch(v->enabled(v.getAsJsonObject(),tags));
            case "neoforge:tag_empty" -> tags.getTag(net.minecraft.tags.TagKey.create(
                net.minecraft.resources.ResourceKey.createRegistryKey(Identifier.parse(condition.has("registry")?condition.get("registry").getAsString():"minecraft:item")),
                Identifier.parse(condition.get("tag").getAsString()))).isEmpty();
            default -> {
                var id=Identifier.parse(type);
                var codec=net.neoforged.neoforge.registries.NeoForgeRegistries.CONDITION_SERIALIZERS.getOptional(id)
                    .orElseThrow(()->new IllegalArgumentException("Unknown data condition "+id));
                yield codec.codec().parse(tags.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE),condition).getOrThrow().test(tags);
            }
        };
    }
    private static final Set<String> warned=java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final Map<net.minecraft.server.packs.resources.ResourceManager,net.minecraft.core.RegistryAccess> contexts=
        Collections.synchronizedMap(new WeakHashMap<>());
    public static void bind(net.minecraft.server.packs.resources.ResourceManager resources,net.minecraft.core.LayeredRegistryAccess<?> layers){
        contexts.put(resources,layers.compositeAccess());
    }
    private static final class Tags implements net.neoforged.neoforge.common.conditions.ICondition.IContext {
        private final net.minecraft.server.packs.resources.ResourceManager resources;
        private final Map<net.minecraft.resources.ResourceKey<?>,Map<Identifier,?>> loaded=new HashMap<>();
        Tags(net.minecraft.server.packs.resources.ResourceManager resources) {this.resources=resources;}
        public net.minecraft.core.RegistryAccess registryAccess() {
            var current=contexts.get(resources);
            return current!=null?current:net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        }
        private <T> Map<Identifier,?> values(net.minecraft.tags.TagKey<T> key) {
            return loaded.computeIfAbsent(key.registry(),unused->{
                var registry=registryAccess().lookupOrThrow(key.registry());
                var tagLoader=new net.minecraft.tags.TagLoader<>(net.minecraft.tags.TagLoader.ElementLookup.fromFrozenRegistry(registry),
                    net.minecraft.core.registries.Registries.tagsDirPath(key.registry()));
                return tagLoader.build(tagLoader.load(resources));
            });
        }
        public <T> boolean isTagLoaded(net.minecraft.tags.TagKey<T> key){return values(key).containsKey(key.location());}
        @SuppressWarnings("unchecked")
        public <T> Collection<net.minecraft.core.Holder<T>> getTag(net.minecraft.tags.TagKey<T> key){
            var found=values(key).get(key.location());return found==null?List.of():(Collection<net.minecraft.core.Holder<T>>)found;
        }
    }
    public static Map<Identifier,Resource> select(Map<Identifier,Resource> input,net.minecraft.server.packs.resources.ResourceManager resources){
        var known=rules;
        Map<Identifier,Resource> selected=null;
        var tags=new Tags(resources);
        for(var candidate:input.entrySet()){
            var id=candidate.getKey();var resource=candidate.getValue();String path=id.getPath();
            if(!(path.startsWith("recipe/")||path.startsWith("loot_table/")||path.startsWith("advancement/")||path.startsWith("data_maps/")) || !path.endsWith(".json"))continue;
            // Vanilla's own pack contains no mod conditions. A data pack can override the same ID.
            var originals=known.getOrDefault(id,List.of());
            if(originals.isEmpty() && resource.sourcePackId().equals("vanilla"))continue;
            boolean passed=true;String reason="";
            try {
                byte[] bytes;try(var stream=resource.open()){bytes=stream.readAllBytes();}
                Rule exact=null;
                if(!originals.isEmpty()){
                    var digest=hash(bytes);for(var rule:originals)if(rule.digest.equals(digest)){exact=rule;break;}
                }
                JsonElement conditions=null;
                if(exact!=null && exact.requiredItem!=null && !BuiltInRegistries.ITEM.containsKey(Identifier.parse(exact.requiredItem))){
                    passed=false;reason="missing optional output "+exact.requiredItem;
                }
                if(passed && conditions==null){
                    String json=new String(bytes,StandardCharsets.UTF_8);
                    if(!json.contains("\"neoforge:conditions\"") && !json.contains("\"forge:conditions\""))continue;
                    var doc=JsonParser.parseString(json).getAsJsonObject();
                    conditions=doc.has("neoforge:conditions")?doc.get("neoforge:conditions"):doc.get("forge:conditions");
                }
                if(passed && conditions!=null){
                    passed=conditions.getAsJsonArray().asList().stream().allMatch(c->enabled(c.getAsJsonObject(),tags));reason=conditions.toString();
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
    public static void clear(){rules=Map.of();warned.clear();contexts.clear();}
}
