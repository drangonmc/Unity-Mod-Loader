package net.neoforged.neoforge.registries;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
public class NewRegistryEvent extends Event implements IModBusEvent {
    private final Map<net.minecraft.resources.Identifier,Registry<?>> pending=new LinkedHashMap<>();
    public <T> Registry<T> create(RegistryBuilder<T> builder){var registry=builder.create();register(registry);return registry;}
    public void register(Registry<?> registry){
        var key=registry.key().identifier();mc.unity.core.Content.checkOpen();
        if(BuiltInRegistries.REGISTRY.containsKey(key)||pending.putIfAbsent(key,registry)!=null)throw new IllegalStateException("Duplicate mod registry "+key);
    }
    @SuppressWarnings({"unchecked","rawtypes"}) public boolean unityCommit(){
        if(pending.isEmpty())return false;
        for(var registry:pending.values())((WritableRegistry)BuiltInRegistries.REGISTRY).register(registry.key(),registry,RegistrationInfo.BUILT_IN);
        pending.clear();return true;
    }
}
