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