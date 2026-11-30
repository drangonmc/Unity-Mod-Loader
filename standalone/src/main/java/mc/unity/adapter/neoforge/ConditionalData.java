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
    private record Rule(String digest,JsonArray conditions,String requiredItem) {}
    private static volatile Map<Identifier,List<Rule>> rules=Map.of();
    private static final Set<String> tiny=Set.of("energy_pipe","fluid_filter_pipe","fluid_pipe","item_filter_pipe","item_pipe","redstone_pipe");
    public static void prepare(Collection<JarFile> archives)throws IOException{
        var indexed=new HashMap<Identifier,List<Rule>>();
        for(var jar:archives){
            if(jar.getEntry("META-INF/neoforge.mods.toml")==null)continue;
            for(var it=jar.entries();it.hasMoreElements();){
                var entry=it.nextElement();String[] parts=entry.getName().split("/",4);
                if(entry.isDirectory()||parts.length!=4||!parts[0].equals("data")||
                   !(parts[2].equals("recipe")||parts[2].equals("loot_table"))||!parts[3].endsWith(".json"))continue;
                byte[] bytes;try(var in=jar.getInputStream(entry)){bytes=in.readAllBytes();}
                String text=new String(bytes,StandardCharsets.UTF_8);
                boolean pipe=parts[1].equals("tinypipes") && jar.getEntry("com/dannyandson/tinypipes/setup/ModRegistration.class")!=null;
                if(!pipe && !text.contains("\"neoforge:conditions\""))continue;
                JsonObject doc;
                try{var json=JsonParser.parseString(text);if(!json.isJsonObject())continue;doc=json.getAsJsonObject();}
                catch(JsonParseException invalid){continue;} // Vanilla reports the malformed source with its pack location.
                String required=null;
                if(pipe && parts[2].equals("recipe") && parts[3].startsWith("tiny/")){
                    String key=parts[3].substring(5,parts[3].length()-5);
                    if(tiny.contains(key) && doc.has("result") && doc.get("result").isJsonObject()){
                        var id=doc.getAsJsonObject("result").get("id");
                        if(id!=null && id.isJsonPrimitive() && id.getAsString().equals("tinypipes:"+key))required=id.getAsString();
                    }
                }else if(pipe && parts[2].equals("loot_table") && parts[3].equals("blocks/debug_energy_cell.json") && text.contains("\"tinypipes:debug_energy_cell\""))
                    required="tinypipes:debug_energy_cell";
                var conditions=doc.get("neoforge:conditions");
                if(required==null && (conditions==null || !conditions.isJsonArray() || conditions.getAsJsonArray().isEmpty()))continue;
                var id=Identifier.fromNamespaceAndPath(parts[1],parts[2]+"/"+parts[3]);
                indexed.computeIfAbsent(id,k->new ArrayList<>()).add(new Rule(hash(bytes),conditions==null?null:conditions.getAsJsonArray(),required));
            }
        }
        indexed.replaceAll((key,list)->List.copyOf(list));rules=Map.copyOf(indexed);
    }
    private static String hash(byte[] data){
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));}
        catch(java.security.NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    private static boolean enabled(JsonObject condition){
        return switch(condition.get("type").getAsString()){
            case "neoforge:true" -> true;
            case "neoforge:false" -> false;
            case "neoforge:mod_loaded" -> Platforms.present(condition.get("modid").getAsString());
            case "neoforge:item_exists" -> BuiltInRegistries.ITEM.containsKey(Identifier.parse(condition.get("item").getAsString()));
            case "neoforge:not" -> !enabled(condition.getAsJsonObject("value"));
            case "neoforge:and" -> condition.getAsJsonArray("values").asList().stream().allMatch(v->enabled(v.getAsJsonObject()));
            case "neoforge:or" -> condition.getAsJsonArray("values").asList().stream().anyMatch(v->enabled(v.getAsJsonObject()));
            default -> throw new IllegalArgumentException("Unsupported NeoForge data condition "+condition);
        };
    }
    public static Map<Identifier,Resource> select(Map<Identifier,Resource> input){
        var known=rules;if(known.isEmpty())return input;
        Map<Identifier,Resource> selected=null;
        for(var candidate:known.entrySet()){
            var resource=input.get(candidate.getKey());if(resource==null)continue;
            String digest;
            try(var stream=resource.open()){digest=hash(stream.readAllBytes());}catch(IOException e){throw new UncheckedIOException(e);}
            for(var rule:candidate.getValue()){
                if(!rule.digest.equals(digest))continue;
                boolean passed=(rule.requiredItem==null || BuiltInRegistries.ITEM.containsKey(Identifier.parse(rule.requiredItem)))
                    && (rule.conditions==null || rule.conditions.asList().stream().allMatch(c->enabled(c.getAsJsonObject())));
                if(!passed){
                    if(selected==null)selected=new LinkedHashMap<>(input);
                    selected.remove(candidate.getKey());
                    if(Boolean.getBoolean("mc.unity.contentQA"))System.out.println("[Unity data] Inactive "+candidate.getKey()+" in "+resource.sourcePackId()+
                        (rule.requiredItem==null?" due to "+rule.conditions:" missing optional output "+rule.requiredItem));
                }
                break;
            }
        }
        return selected==null?input:selected;
    }
    public static void clear(){rules=Map.of();}
}
