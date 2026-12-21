package mc.unity.adapter.fabric;
import com.google.gson.*;
import java.io.*;
import java.lang.classfile.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import mc.unity.adapter.Entry;
import mc.unity.adapter.common.FmlDescriptor;
public final class FabricAdapter {
    static boolean clientModule(String id) {
        return switch (id) {
            case "fabric-screen-api-v1", "fabric-rendering-v1", "fabric-model-loading-api-v1" -> true;
            default -> false;
        };
    }
    public static String fixed(String key) {
        return switch (key) {
            case "minecraft" -> "26.2";
            case "java" -> Integer.toString(Runtime.version().feature());
            case "fabricloader" -> "0.19.5";
            case "fabric", "fabric-api" -> "0.161.0+26.2";
            case "fabric-lifecycle-events-v1" -> "4.1.4+29b6eb019e";
            case "fabric-entity-events-v1" -> "5.0.5+06488ac19e";
            case "fabric-data-attachment-api-v1" -> "2.2.19+515ac5339e";
            case "fabric-resource-loader-v1" -> "2.0.13+9edec1269e";
            case "fabric-object-builder-api-v1" -> "24.1.1+6fcd5f039e";
            case "fabric-recipe-api-v1" -> "9.0.22+11e1c9a39e";
            case "fabric-api-lookup-api-v1" -> "2.0.18+11e1c9a39e";
            case "fabric-message-api-v1" -> "7.0.8+bb2ed3f79e";
            case "fabric-convention-tags-v2" -> "4.7.1+1f023a9e9e";
            case "fabric-serialization-api-v1" -> "2.0.4+11a26f319e";
            case "fabric-transfer-api-v1" -> "8.0.13+11dbb7d79e";
            case "fabric-api-base" -> "2.0.4+ece063239e";
            case "fabric-creative-tab-api-v1" -> "5.0.15+6468574f9e";
            case "fabric-registry-sync-v0" -> "7.1.1+c7bd5b8e9e";
            case "fabric-resource-conditions-api-v1" -> "6.1.0+10e9a28b9e";
            case "fabric-screen-api-v1" -> "5.2.1+5087f8249e";
            case "fabric-rendering-v1" -> "25.3.3+515ac5339e";
            case "fabric-model-loading-api-v1" -> "8.0.17+c80601bb9e";
            case "fabric-events-interaction-v0" -> "5.2.8+515ac5339e";
            case "fabric-networking-api-v1" -> "6.3.4+2989c6a09e";
            case "fabric-command-api-v2" -> "3.1.0+00cb03469e";
            default -> null;
        };
    }
    public static Entry read(JarFile jar, Path file, String side) throws Exception {
        return read(jar, file, side, false);
    }
    public static Entry read(JarFile jar, Path file, String side, boolean dataPack) throws Exception {
        var fab = jar.getJarEntry("fabric.mod.json");
        JsonObject json;
        try (var in = jar.getInputStream(fab)) {
            json = JsonParser.parseReader(new InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8))
                       .getAsJsonObject();
        }
        String env = json.has("environment") ? json.get("environment").getAsString() : "*";
        if (!env.isEmpty() && !env.equals("*") && !env.equals(side.toLowerCase(Locale.ROOT)))
            return null;
        String id = json.get("id").getAsString();
        var names = new ArrayList<String>();
        var sided = new ArrayList<String>();
        var points = json.getAsJsonObject("entrypoints");
        if (points != null) {
            for (String key : points.keySet()) {
                boolean allowed = key.equals("main") || key.equals("client") || key.equals("server");
                if (!allowed)
                    continue; // Custom entrypoint keys are invoked only by their owning integrations.
                if (!key.equals("main") && !key.equals(side.toLowerCase(Locale.ROOT)))
                    continue;
                var entries = key.equals("main") ? names : sided;
                for (var n : points.getAsJsonArray(key)) {
                    if (n.isJsonPrimitive())
                        entries.add(n.getAsString());
                    else {
                        var obj = n.getAsJsonObject();
                        if (!obj.has("value"))
                            throw new IOException("Unsupported Fabric entrypoint adapter");
                        entries.add(obj.get("value").getAsString());
                    }
                }
            }
        }
        var deps = new ArrayList<FmlDescriptor.Dependency>();
        if (json.has("depends"))
            for (var kv : json.getAsJsonObject("depends").entrySet()) {
                String key = kv.getKey();
                var alternatives = new ArrayList<String>();
                if (kv.getValue().isJsonArray())
                    for (var predicate : kv.getValue().getAsJsonArray())
                        alternatives.add(predicate.getAsString());
                else
                    alternatives.add(kv.getValue().getAsString());
                String range = String.join(" || ", alternatives);
                if (LoaderView.upstream() && !key.equals("minecraft") && !key.equals("java") &&
                    !key.equals("fabricloader")) {
                    deps.add(new FmlDescriptor.Dependency(key, range, true, "AFTER"));
                    continue;
                }
                String fixed =
                    dataPack && key.equals("fabric-resource-loader-v0") ? "3.3.20+4fc5413f9e" : fixed(key);
                if (fixed != null)
                    FabricVersions.check(fixed, range);
                else
                    deps.add(new FmlDescriptor.Dependency(key, range, true, "AFTER"));
            }
        for (String relation : List.of("breaks","conflicts")) {
            if (!json.has(relation)) continue;
            for (var kv : json.getAsJsonObject(relation).entrySet()) {
                var val=kv.getValue();
                String range=val.isJsonArray()?String.join(" || ",val.getAsJsonArray().asList().stream().map(JsonElement::getAsString).toList()):val.getAsString();
                if(val.isJsonArray() && val.getAsJsonArray().isEmpty()) continue;
                var dep=new FmlDescriptor.Dependency(kv.getKey(),range,relation.equals("breaks")?"incompatible":"discouraged","NONE");
                if (side.equals("SERVER") && clientModule(kv.getKey())) continue;
                String fixed=fixed(kv.getKey());
                if(fixed!=null && (!LoaderView.upstream() || Set.of("minecraft","java","fabricloader").contains(kv.getKey())))validate(id,dep,fixed);
                else deps.add(dep);
            }
        }
        return new Entry(id, json.get("version").getAsString(), names, Entry.Kind.FABRIC, file, deps, sided, aliases(json));
    }
    public static List<String> aliases(JsonObject metadata) {
        var ids=new LinkedHashSet<String>();
        if(metadata.has("provides"))
            for(var elem:metadata.getAsJsonArray("provides"))ids.add(elem.getAsString());
        if("fabric-api".equals(metadata.get("id").getAsString()))ids.add("fabric");
        return List.copyOf(ids);
    }
    public static void validate(String owner,FmlDescriptor.Dependency dep,String version) throws IOException {
        if(!dep.negative()){FabricVersions.check(version,dep.range());return;}
        if(!FabricVersions.matches(version,dep.range()))return;
        String message=owner+" declares "+dep.kind()+" dependency "+dep.id()+" "+dep.range()+"; installed "+version;
        if(dep.kind().equals("incompatible"))throw new IOException(message);
        System.getLogger("mc.unity").log(System.Logger.Level.WARNING,message);
    }
}
