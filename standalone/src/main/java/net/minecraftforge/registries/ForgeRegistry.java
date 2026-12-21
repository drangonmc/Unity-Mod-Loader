package net.minecraftforge.registries;
import java.util.Optional;
import net.minecraft.core.*;
import net.minecraft.resources.*;
public class ForgeRegistry<T> implements IForgeRegistry<T> {
    final Registry<T> registry;
    public java.util.Iterator<T> iterator() { return registry.iterator(); }
    ForgeRegistry(Registry<T> registry){this.registry=registry;}
    public ResourceKey<? extends Registry<T>> getRegistryKey(){return registry.key();}
    public Identifier getKey(T value){return registry.getKey(value);}
    public java.util.Set<Identifier> getKeys(){return java.util.Collections.unmodifiableSet(registry.keySet());}
    public java.util.Set<java.util.Map.Entry<ResourceKey<T>,T>> getEntries(){return registry.entrySet();}
    private final java.util.Map<net.minecraft.tags.TagKey<T>,java.util.Set<? extends java.util.function.Supplier<T>>> optional=new java.util.concurrent.ConcurrentHashMap<>();
    private final net.minecraftforge.registries.tags.ITagManager<T> tags=new LiveTags<>(this,optional);
    public net.minecraftforge.registries.tags.ITagManager<T> tags(){return tags;}
    void clearDefaults(){optional.clear();}
    public Identifier getRegistryName(){return registry.key().identifier();}
    public boolean containsKey(Identifier id){return registry.containsKey(id);}
    public boolean containsValue(T value){return getResourceKey(value).isPresent();}
    public boolean isEmpty(){return registry.size()==0;}
    public java.util.Collection<T> getValues(){return registry.stream().toList();}
    public Identifier getDefaultKey(){return registry instanceof DefaultedRegistry<?> d?d.getDefaultKey():null;}
    public Optional<ResourceKey<T>> getResourceKey(T value){return registry.getResourceKey(value);}
    public com.mojang.serialization.Codec<T> getCodec(){return registry.byNameCodec();}
    public Optional<Holder.Reference<T>> getDelegate(Identifier id){return registry.get(id);}
    public Optional<Holder.Reference<T>> getDelegate(ResourceKey<T> key){return registry.get(key);}
    public Optional<Holder.Reference<T>> getDelegate(T value){return getResourceKey(value).flatMap(this::getDelegate);}
    public T getValue(Identifier id){return registry.getValue(id);}
    public void register(Identifier key,T value){
        Registry.register(registry,key,value);
        mc.unity.runtime.Platforms.registeredForgeBlock(registry,key);
    }
    public void register(String key,T value){register(Identifier.parse(key),value);}
    public Optional<Holder<T>> getHolder(T value){return registry.getResourceKey(value).flatMap(this::getHolder);}
    public Optional<Holder<T>> getHolder(ResourceKey<T> key){return registry.get(key).map(v->v);}
    public Optional<Holder<T>> getHolder(Identifier id){return registry.get(id).map(v->v);}
}