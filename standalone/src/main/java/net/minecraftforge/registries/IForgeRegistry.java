package net.minecraftforge.registries;

import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

public interface IForgeRegistry<T> extends Iterable<T> {
    ResourceKey<? extends Registry<T>> getRegistryKey();
    void register(Identifier key,T value);
    void register(String key,T value);
    java.util.Optional<net.minecraft.core.Holder<T>> getHolder(T value);
    java.util.Optional<net.minecraft.core.Holder<T>> getHolder(ResourceKey<T> key);
    java.util.Optional<net.minecraft.core.Holder<T>> getHolder(Identifier id);
    java.util.Set<Identifier> getKeys();
    java.util.Set<java.util.Map.Entry<ResourceKey<T>,T>> getEntries();
    Identifier getRegistryName();
    boolean containsKey(Identifier key);
    boolean containsValue(T value);
    boolean isEmpty();
    java.util.Collection<T> getValues();
    Identifier getDefaultKey();
    java.util.Optional<ResourceKey<T>> getResourceKey(T value);
    com.mojang.serialization.Codec<T> getCodec();
    net.minecraftforge.registries.tags.ITagManager<T> tags();
    java.util.Optional<net.minecraft.core.Holder.Reference<T>> getDelegate(Identifier key);
    java.util.Optional<net.minecraft.core.Holder.Reference<T>> getDelegate(ResourceKey<T> key);
    java.util.Optional<net.minecraft.core.Holder.Reference<T>> getDelegate(T value);
    default net.minecraft.core.Holder.Reference<T> getDelegateOrThrow(Identifier key){return getDelegate(key).orElseThrow();}
    default net.minecraft.core.Holder.Reference<T> getDelegateOrThrow(ResourceKey<T> key){return getDelegate(key).orElseThrow();}
    default net.minecraft.core.Holder.Reference<T> getDelegateOrThrow(T value){return getDelegate(value).orElseThrow();}
    T getValue(Identifier id);
    Identifier getKey(T value);
}
