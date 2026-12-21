package mc.unity.core;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;

/** Immutable pending tags and a per-reload cache for registries without a pending snapshot. */
public final class ReloadTags {
    private static final ClassValue<VarHandle> CONTENTS = new ClassValue<>() {
        @Override protected VarHandle computeValue(Class<?> type) {
            try {
                // 26.2 MappedRegistry.prepareTagReload captures the new members before binding Named sets.
                return MethodHandles.privateLookupIn(type, MethodHandles.lookup())
                    .findVarHandle(type, "val$pendingContents", Map.class);
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException("Cannot read pending tags for " + type.getName(), failure);
            }
        }
    };
    private final Map<ResourceKey<?>, Map<Identifier, List<? extends Holder<?>>>> contents = new ConcurrentHashMap<>();

    public ReloadTags(List<Registry.PendingTags<?>> pending) {
        for (var batch : pending) {
            @SuppressWarnings("unchecked")
            var incoming = (Map<TagKey<?>, List<? extends Holder<?>>>) CONTENTS.get(batch.getClass()).get(batch);
            var members = new HashMap<Identifier, List<? extends Holder<?>>>();
            incoming.forEach((tag, values) -> members.put(tag.location(), List.copyOf(values)));
            contents.put(batch.key(), Map.copyOf(members));
        }
    }

    public void clear() { contents.clear(); }

    public <T> boolean contains(TagKey<T> tag, HolderGetter.Provider registries) {
        var map = contents.get(tag.registry());
        return map == null ? registries.get(tag).isPresent() : map.containsKey(tag.location());
    }

    @SuppressWarnings("unchecked")
    public <T> List<Holder<T>> values(TagKey<T> tag, HolderGetter.Provider registries) {
        var map = contents.get(tag.registry());
        if (map != null) return (List<Holder<T>>) map.getOrDefault(tag.location(), List.of());
        return registries.get(tag).map(named -> stream(named).toList()).orElseGet(List::of);
    }

    /** Use a single loader for the current set of resources. An absent optional registry has no tags. */
    public <T> void load(TagKey<T> tag, RegistryAccess access, ResourceManager manager) {
        contents.computeIfAbsent(tag.registry(), unused -> {
            var registry = access.lookup(tag.registry());
            if (registry.isEmpty()) return Map.of();
            var loader = new TagLoader<>(TagLoader.ElementLookup.fromFrozenRegistry(registry.get()),
                Registries.tagsDirPath(tag.registry()));
            var resolved = new HashMap<Identifier, List<? extends Holder<?>>>();
            loader.build(loader.load(manager)).forEach((id, members) -> resolved.put(id, List.copyOf(members)));
            return Map.copyOf(resolved);
        });
    }

    /** A decoded tag can precede binding. Resolve it on use so reloads see new membership. */
    private static <T> HolderSet<T> current(HolderSet<T> set) {
        if (!(set instanceof HolderSet.Named<T> named)) return set;
        if (!named.isBound()) return HolderSet.direct();
        // MappedRegistry can replace a Named holder on reload. Existing recipes still reference
        // the original holder, so re-resolve the name on the current built-in registry.
        var lookup = net.minecraft.core.registries.BuiltInRegistries.REGISTRY.getValue(named.key().registry().identifier());
        @SuppressWarnings("unchecked") var registry = (Registry<T>)lookup;
        if (registry == null || !named.canSerializeIn(registry)) return named;
        return registry.get(named.key()).<HolderSet<T>>map(value -> value).orElseGet(HolderSet::direct);
    }
    public static <T> Stream<Holder<T>> stream(HolderSet<T> set) {
        return current(set).stream();
    }

    public static <T> boolean contains(HolderSet<T> set, Holder<T> holder) {
        return current(set).contains(holder);
    }
}
