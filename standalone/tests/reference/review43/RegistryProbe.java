package qa.unity43.registry;
import net.minecraft.core.Registry;
import net.minecraft.resources.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.*;
@Mod("unity43registry")
public class RegistryProbe {
    public RegistryProbe(IEventBus bus){
        bus.addListener(NewRegistryEvent.class,e->{
            ResourceKey<Registry<String>> key=ResourceKey.createRegistryKey(Identifier.parse("unity43registry:input_modes"));
            var registry=e.create(new RegistryBuilder<>(key).sync(true));
            Registry.register(registry,Identifier.parse("unity43registry:plain"),"plain");
            Registry.register(registry,Identifier.parse("unity43registry:chord"),"chord");
            if(registry.getId("plain")!=0 || registry.getId("chord")!=1)throw new AssertionError("Unexpected custom IDs");
            System.out.println("U43 REGISTRY input_modes plain=0 chord=1");
        });
    }
}
