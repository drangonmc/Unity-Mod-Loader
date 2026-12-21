package mc.unity.adapter.neoforge;

import java.util.*;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.callback.*;

public final class RegistryCallbacks {
    private record Binding(Class<?> filter, RegistryCallback<?> callback) {
        boolean accepts(Class<?> family) {
            return filter==RegistryCallback.class || family.isAssignableFrom(filter);
        }
    }
    private static volatile Map<Registry<?>,List<Binding>> entries=Map.of();
    public static synchronized <T> void add(Registry<T> registry,RegistryCallback<T> callback){
        add(registry,RegistryCallback.class,callback);
    }
    public static synchronized <T> void add(Registry<T> registry,Class<?> type,RegistryCallback<T> callback){
        if(!RegistryCallback.class.isAssignableFrom(type) || !type.isInstance(Objects.requireNonNull(callback)))
            throw new IllegalArgumentException("Callback does not implement "+type.getName());
        var all=new IdentityHashMap<>(entries);
        var listeners=new ArrayList<>(all.getOrDefault(registry,List.of()));
        listeners.add(new Binding(type,callback));all.put(registry,List.copyOf(listeners));entries=Collections.unmodifiableMap(all);
    }
    @SuppressWarnings("unchecked")
    public static <T> void added(Registry<T> registry,ResourceKey<T> key,T value){
        var callbacks=entries.get(registry);if(callbacks==null)return;
        for(var entry:callbacks)if(entry.accepts(AddCallback.class) && entry.callback() instanceof AddCallback<?> add)
            ((AddCallback<T>)add).onAdd(registry,registry.getId(value),key,value);
    }
    @SuppressWarnings("unchecked")
    public static <T> void bake(Registry<T> registry){
        var callbacks=entries.get(registry);if(callbacks==null)return;
        for(var entry:callbacks)if(entry.accepts(BakeCallback.class) && entry.callback() instanceof BakeCallback<?> bake)((BakeCallback<T>)bake).onBake(registry);
    }
    public static synchronized void clear(){entries=Map.of();}
}
