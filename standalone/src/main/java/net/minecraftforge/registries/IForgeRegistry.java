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
    T getValue(Identifier id);
    Identifier getKey(T value);
}
