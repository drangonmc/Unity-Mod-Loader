package mc.unity.core;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;

public final class ResourceCallbacks {
    // Names from Fabric resource-loader-v1 for Minecraft 26.2. Dedicated servers never resolve client types.
    private static final Map<String,String> VANILLA_KEYS=Map.ofEntries(
        Map.entry("net.minecraft.client.resources.model.sprite.AtlasManager","atlas"),
        Map.entry("net.minecraft.client.resources.model.ModelManager","models"),
        Map.entry("net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher","block_entity_render_dispatcher"),
        Map.entry("net.minecraft.client.renderer.CloudRenderer","cloud_renderer"),
        Map.entry("net.minecraft.client.resources.DryFoliageColorReloadListener","dry_foliage_color"),
        Map.entry("net.minecraft.client.resources.model.EquipmentAssetManager","equipment_assets"),
        Map.entry("net.minecraft.client.renderer.entity.EntityRenderDispatcher","entity_render_dispatcher"),
        Map.entry("net.minecraft.client.gui.font.FontManager","fonts"),
        Map.entry("net.minecraft.client.resources.FoliageColorReloadListener","foliage_color"),
        Map.entry("net.minecraft.client.resources.GrassColorReloadListener","grass_color"),
        Map.entry("net.minecraft.client.resources.language.LanguageManager","languages"),
        Map.entry("net.minecraft.client.particle.ParticleResources","particles"),
        Map.entry("net.minecraft.client.renderer.ShaderManager","shaders"),
        Map.entry("net.minecraft.client.resources.SplashManager","splash_texts"),
        Map.entry("net.minecraft.client.sounds.SoundManager","sounds"),
        Map.entry("net.minecraft.client.renderer.texture.TextureManager","textures"),
        Map.entry("net.minecraft.client.resources.WaypointStyleManager","waypoint_style"),
        Map.entry("net.minecraft.world.item.crafting.RecipeManager","recipes"),
        Map.entry("net.minecraft.server.ServerAdvancementManager","advancements"),
        Map.entry("net.minecraft.server.ServerFunctionLibrary","functions")
    );
    private record Edge(Identifier before,Identifier after){}
    private static final class Batch {
        final Map<Identifier,PreparableReloadListener> entries=new LinkedHashMap<>();
        final Set<Edge> edges=new LinkedHashSet<>();
    }
    private static final Map<PackType,Batch> types=new EnumMap<>(PackType.class);
    public static synchronized void register(PackType type,Identifier id,PreparableReloadListener listener){
        var batch=types.computeIfAbsent(type,k->new Batch());var old=batch.entries.putIfAbsent(Objects.requireNonNull(id),Objects.requireNonNull(listener));
        if(old!=null && old!=listener)throw new IllegalArgumentException("Duplicate reload listener "+id);
    }
    public static synchronized void order(PackType type,Identifier before,Identifier after){
        types.computeIfAbsent(type,k->new Batch()).edges.add(new Edge(before,after));
    }
    public static List<PreparableReloadListener> client(List<PreparableReloadListener> listeners,PackType type){
        return type==PackType.CLIENT_RESOURCES?append(listeners,type):listeners;
    }
    public static synchronized List<PreparableReloadListener> append(List<PreparableReloadListener> vanilla,PackType type){
        var batch=types.get(type);if(batch==null || batch.entries.isEmpty())return vanilla;
        var listeners=new LinkedHashMap<Identifier,PreparableReloadListener>();
        var edges=new LinkedHashSet<>(batch.edges);
        var before=Identifier.parse("fabric:before_vanilla");var after=Identifier.parse("fabric:after_vanilla");
        var order=new LinkedHashSet<Identifier>();order.add(before);var last=before;int index=0;
        for(var listener:vanilla){
            String key=null;
            for(Class<?> c=listener.getClass();c!=null && key==null;c=c.getSuperclass())key=VANILLA_KEYS.get(c.getName());
            Identifier id=key==null?Identifier.fromNamespaceAndPath("unity","reload/"+index):Identifier.withDefaultNamespace(key);index++;
            if(listeners.putIfAbsent(id,listener)!=null)throw new IllegalArgumentException("Duplicate vanilla reload listener "+id);
            order.add(id);edges.add(new Edge(last,id));last=id;
        }
        order.add(after);edges.add(new Edge(last,after));
        for(var entry:batch.entries.entrySet()){
            if(!order.add(entry.getKey()))throw new IllegalArgumentException("Duplicate resource reload key "+entry.getKey());
            listeners.put(entry.getKey(),entry.getValue());
        }
        // Fabric permits ordering constraints on phases without a registered callback.
        for(var edge:edges){order.add(edge.before);order.add(edge.after);}
        var list=new ArrayList<PreparableReloadListener>();
        while(!order.isEmpty()){
            var next=order.stream().filter(id->edges.stream().noneMatch(e->e.after.equals(id)&&order.contains(e.before)))
                .findFirst().orElseThrow(()->new IllegalArgumentException("Resource reload listener cycle: "+order));
            var listener=listeners.get(next);if(listener!=null)list.add(listener);order.remove(next);
        }
        return List.copyOf(list);
    }
    public static synchronized void clear(){types.clear();}
}
