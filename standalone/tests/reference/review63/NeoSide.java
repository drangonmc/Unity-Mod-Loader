package qa.review63;
import com.mojang.serialization.Codec;
import net.minecraft.core.Registry;
import net.minecraft.resources.*;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.fml.common.Mod;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.*;
import net.neoforged.neoforge.registries.datamaps.*;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
@Mod("neoregprobe")
public final class NeoSide {
    static final ResourceKey<Registry<String>> custom=ResourceKey.createRegistryKey(Identifier.parse("review63:custom"));
    private boolean created;
    public NeoSide(IEventBus bus){
        bus.addListener(NewRegistryEvent.class,e->{e.create(new RegistryBuilder<>(custom));created=true;});
        bus.addListener(DataPackRegistryEvent.NewRegistry.class,e->{
            if(!created)throw new AssertionError("NewRegistry must precede data pack registration");
            e.dataPackRegistry(ResourceKey.createRegistryKey(Identifier.parse("review63:neo")),Codec.STRING,Codec.STRING);
        });
        bus.addListener(RegisterDataMapTypesEvent.class,e->{
            if(!created)throw new AssertionError("Data map type before registry");
            e.register(DataMapType.builder(Identifier.parse("review63:marker"),custom,Codec.STRING).build());
        });
        NeoForge.EVENT_BUS.addListener(AddServerReloadListenersEvent.class,e->
            e.addListener(Identifier.parse("review63:neo_reload"),(ResourceManagerReloadListener)manager->System.out.println("U63_NEO_RELOAD")));
    }
}
