package mc.unity.adapter.fabric;
import com.google.gson.*;
import java.lang.classfile.*;
import java.lang.classfile.constantpool.ClassEntry;
import java.util.*;
/** Only suppress gameplay preflight for the exclusive dependency tree of an inactive entrypoint. */
public final class FabricEntrypoints {
    public static Set<String> inactive(JsonObject metadata, boolean client, List<ClassModel> classes) {
        if (metadata == null)
            return Set.of();
        var active = new HashSet<String>();
        var inactive = new HashSet<String>();
        Set<String> declared=new HashSet<>();var ordered=new ArrayList<>(classes);
        ordered.sort(Comparator.comparingInt(c->c.thisClass().asInternalName().length()));
        for(var cls:ordered){
            String name=cls.thisClass().asInternalName();
            var annotations=new ArrayList<Annotation>();
            cls.findAttribute(Attributes.runtimeInvisibleAnnotations()).ifPresent(a->annotations.addAll(a.annotations()));
            cls.findAttribute(Attributes.runtimeVisibleAnnotations()).ifPresent(a->annotations.addAll(a.annotations()));
            for(var a:annotations)if(a.className().equalsString("Lnet/fabricmc/api/Environment;"))
                for(var e:a.elements())if(e.name().equalsString("value") && e.value() instanceof AnnotationValue.OfEnum side && !side.constantName().equalsString(client?"CLIENT":"SERVER"))declared.add(name);
            if(!client && name.contains("/client/")){
                var exposed=cls.methods().stream().filter(m->!m.methodName().stringValue().startsWith("<") && (m.flags().flagsMask()&5)!=0).toList();
                boolean dependsOnClient=!exposed.isEmpty() && exposed.stream().allMatch(m->m.methodType().stringValue().contains("Lnet/minecraft/client/") ||
                    m.methodType().stringValue().contains("Lcom/mojang/blaze3d/") || m.methodType().stringValue().contains("/client/"));
                if(dependsOnClient && cls.methods().stream().noneMatch(m->m.methodName().equalsString("<clinit>")))declared.add(name);
            }
            int parent=name.lastIndexOf('$');if(parent>0 && declared.contains(name.substring(0,parent)))declared.add(name);
        }
        if(!client){
            // A concrete class whose superinterface is client-only cannot be linked in a dedicated VM.
            // Include indirect mod interfaces, including a nested record implementing SpriteSet.
            var parents=new HashMap<String,Set<String>>();
            for(var cls:classes){
                var direct=new HashSet<String>();cls.interfaces().forEach(i->direct.add(i.asInternalName()));
                cls.superclass().ifPresent(i->direct.add(i.asInternalName()));
                parents.put(cls.thisClass().asInternalName(),direct);
            }
            boolean changed;
            do{
                changed=false;
                for(var e:parents.entrySet())if(!declared.contains(e.getKey()) && e.getValue().stream().anyMatch(n->
                    declared.contains(n)||n.startsWith("net/minecraft/client/")||n.startsWith("com/mojang/blaze3d/")))changed|=declared.add(e.getKey());
            }while(changed);
        }
        if(!metadata.has("entrypoints"))return declared;
        for (var row : metadata.getAsJsonObject("entrypoints").entrySet()) {
            var key = row.getKey();
            var roots = key.equals("preLaunch") || key.equals("main") || key.equals(client ? "client" : "server") ? active : inactive;
            for (var entry : row.getValue().getAsJsonArray()) {
                String value = entry.isJsonPrimitive() ? entry.getAsString()
                                                       : entry.getAsJsonObject().get("value").getAsString();
                roots.add(value.split("::", 2)[0].replace('.', '/'));
            }
        }
        if (inactive.isEmpty())return declared;
        var local = new HashMap<String, ClassModel>();
        for (var cls : classes)
            local.put(cls.thisClass().asInternalName(), cls);
        var sideOnly = new HashSet<>(inactive);
        sideOnly.removeAll(active);sideOnly.addAll(declared);
        expand(active, local, sideOnly);
        expand(inactive, local, Set.of());
        inactive.removeAll(active);inactive.addAll(declared);
        return inactive;
    }
    private static void expand(Set<String> found, Map<String, ClassModel> local, Set<String> excluded) {
        var queue = new ArrayDeque<>(found);
        while (!queue.isEmpty()) {
            var type = local.get(queue.remove());
            if (type == null)
                continue;
            for (var constant : type.constantPool())
                if (constant instanceof ClassEntry c && local.containsKey(c.asInternalName()) &&
                    !excluded.contains(c.asInternalName()) && found.add(c.asInternalName()))
                    queue.add(c.asInternalName());
        }
    }
}
