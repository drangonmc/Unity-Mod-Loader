package qa.review63;
import com.mojang.serialization.Codec;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.*;
import net.fabricmc.fabric.api.event.registry.DynamicRegistries;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.core.Registry;
import net.minecraft.resources.*;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

public final class FabricSide implements ModInitializer {
    public static ResourceKey<Registry<String>> key(String path){return ResourceKey.createRegistryKey(Identifier.parse("review63:"+path));}
    public void onInitialize(){
        var loader=FabricLoader.getInstance();
        var provider=loader.getModContainer("reviewalias").orElseThrow();
        if(!provider.getMetadata().getId().equals("aliasprovider") || !(provider.getMetadata().getVersion() instanceof SemanticVersion))
            throw new AssertionError("Fabric alias or SemanticVersion");
        DynamicRegistries.registerSynced(key("fabric"),Codec.STRING);
        ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(Identifier.parse("review63:fabric_reload"),
            (ResourceManagerReloadListener)manager->System.out.println("U63_FABRIC_RELOAD"));
        ServerLifecycleEvents.SERVER_STARTED.register(server->{
            for(String name:new String[]{"fabric","neo","forge"}){
                var key=key(name);
                var registry=server.registryAccess().lookupOrThrow(key);
                if(!"marker".equals(registry.getValue(Identifier.parse("world:sample"))) ||
                    RegistryDataLoader.SYNCHRONIZED_REGISTRIES.stream().filter(row->row.key().equals(key)).count()!=1)
                    throw new AssertionError("Missing registry or value "+key);
            }
            var pack=server.getResourceManager().getResourceStack(Identifier.parse("review63:proof.txt"));
            if(pack.size()!=1 || pack.getFirst().sourcePackId().startsWith("unity/"))
                throw new AssertionError("Duplicate or foreign Fabric pack "+pack.stream().map(r->r.sourcePackId()).toList());
            System.out.println("U63_REGISTRIES source="+pack.getFirst().sourcePackId()+" synced=3");
        });
    }
}
