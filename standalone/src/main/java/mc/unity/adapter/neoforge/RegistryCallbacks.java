package mc.unity.adapter.neoforge;

import java.util.*;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.callback.*;

public final class RegistryCallbacks {
    private static volatile Map<Registry<?>,List<RegistryCallback<?>>> entries=Map.of();
    public static synchronized <T> void add(Registry<T> registry,RegistryCallback<T> callback){
        Objects.requireNonNull(callback);
        var all=new IdentityHashMap<>(entries);
        var listeners=new ArrayList<>(all.getOrDefault(registry,List.of()));
        listeners.add(callback);all.put(registry,List.copyOf(listeners));entries=Collections.unmodifiableMap(all);
    }
    @SuppressWarnings("unchecked")
    public static <T> void added(Registry<T> registry,ResourceKey<T> key,T value){
        var callbacks=entries.get(registry);if(callbacks==null)return;
        for(var entry:callbacks)if(entry instanceof AddCallback<?> add)
            ((AddCallback<T>)add).onAdd(registry,registry.getId(value),key,value);
    }
    @SuppressWarnings("unchecked")
    public static <T> void bake(Registry<T> registry){
        var callbacks=entries.get(registry);if(callbacks==null)return;
        for(var entry:callbacks)if(entry instanceof BakeCallback<?> bake)((BakeCallback<T>)bake).onBake(registry);
    }
    public static synchronized void clear(){entries=Map.of();}
}
