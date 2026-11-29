package net.neoforged.neoforge.registries;
import com.mojang.serialization.Lifecycle;
import java.util.Objects;
import net.minecraft.core.*;
import net.minecraft.resources.*;
public class RegistryBuilder<T>{
    private final ResourceKey<? extends Registry<T>> registryKey;
    private Identifier fallback;
    private boolean intrusive,sync;
    public RegistryBuilder<T> sync(boolean sync){this.sync=sync;return this;}
    public RegistryBuilder(ResourceKey<? extends Registry<T>> registryKey){this.registryKey=Objects.requireNonNull(registryKey);}
    public RegistryBuilder<T> defaultKey(Identifier id){fallback=Objects.requireNonNull(id);return this;}
    public RegistryBuilder<T> defaultKey(ResourceKey<T> key){return defaultKey(key.identifier());}
    public RegistryBuilder<T> withIntrusiveHolders(){intrusive=true;return this;}
    public Registry<T> create(){Registry<T> registry=fallback==null?new MappedRegistry<>(registryKey,Lifecycle.stable(),intrusive):
        new DefaultedMappedRegistry<>(fallback.toString(),registryKey,Lifecycle.stable(),intrusive);
        if(sync)mc.unity.core.ExtraRegistries.synchronize(registry);return registry;}
}
