package mc.unity.core;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.*;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.repository.*;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;

public final class Content {
    public static final PackSource MOD_SOURCE = PackSource.create(PackSource.NO_DECORATION, true);
    private record Group(String owner, ResourceKey<?> type, Consumer<Registry<?>> register) {}
    private static final List<Group> groups = new ArrayList<>();
    private static final Map<String, Path> sources = new TreeMap<>();
    private static final Map<String, Path> packs = new TreeMap<>();
    private static final Set<String> networkOwners=new HashSet<>();
    private static final Set<String> localResourcePacks = new HashSet<>();
    private static Map<Path, String> dependencyStamps = Map.of();
    public static void dependencies(Map<Path, String> values) {
        dependencyStamps = Map.copyOf(values);
    }
    private static final Map<String, String> versions = new HashMap<>();
    static volatile LoginInventory inventory = LoginInventory.snapshot(Map.of(), Map.of());
    public static void version(String id, String version) {
        versions.put(id, version);
    }
    private static boolean frozen;
    private static volatile String digest = "";
    private static volatile Set<String> serializerPrefixes=Set.of();
    public static boolean matchesServer(String value){return serializerPrefixes.contains(value);}
    private static int nextColumn = 7;
    private static final Map<CreativeModeTab.Builder, List<ResourceKey<CreativeModeTab>>> requestedOrder =
        new IdentityHashMap<>();
    private static final Map<CreativeModeTab, List<ResourceKey<CreativeModeTab>>> tabOrder =
        new IdentityHashMap<>();
    public static CreativeModeTab.Builder tabBuilder() {
        return CreativeModeTab.builder(CreativeModeTab.Row.TOP, nextColumn++);
    }
    public static CreativeModeTab.Builder tabsBefore(CreativeModeTab.Builder b,
                                                     ResourceKey<CreativeModeTab>[] refs) {
        requestedOrder.put(b, List.copyOf(Arrays.asList(refs)));
        return b;
    }
    public static void built(CreativeModeTab tab, CreativeModeTab.Builder b) {
        var order = requestedOrder.remove(b);
        if (order != null)
            tabOrder.put(tab, order);
    }
    public static java.util.stream.Stream<CreativeModeTab>
    order(java.util.stream.Stream<CreativeModeTab> vanilla) {
        if (tabOrder.isEmpty())
            return vanilla;
        var todo = new ArrayList<>(vanilla.toList());
        var done = new ArrayList<CreativeModeTab>();
        while (!todo.isEmpty()) {
            var next =
                todo.stream()
                    .filter(
                        tab
                        -> tabOrder.getOrDefault(tab, List.of())
                               .stream()
                               .noneMatch(
                                   key -> todo.contains(BuiltInRegistries.CREATIVE_MODE_TAB.getValue(key))))
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("Cyclic creative tab order"));
            todo.remove(next);
            done.add(next);
        }
        return done.stream();
    }
    private static AutoCloseable owner;
    public static void own(AutoCloseable session) {
        if (owner != null)
            throw new IllegalStateException("A mod session is already open");
        owner = session;
    }
    private static void abort(Throwable failure) {
        var session = owner;
        try {
            if (session != null)
                session.close();
        } catch (Exception e) {
            failure.addSuppressed(e);
        } finally {
            reset();
        }
    }
    private static final class RootEntries {
        private static final java.lang.invoke.VarHandle VALUES;
        static {
            try {
                var lookup=java.lang.invoke.MethodHandles.privateLookupIn(net.minecraft.core.MappedRegistry.class,
                    java.lang.invoke.MethodHandles.lookup());
                VALUES=lookup.findVarHandle(net.minecraft.core.MappedRegistry.class,"byValue",Map.class);
            } catch(ReflectiveOperationException e){throw new ExceptionInInitializerError(e);}
        }
        @SuppressWarnings("unchecked")
        static List<Registry<?>> ordered() {
            var root=(Registry<Registry<?>>)(Object)BuiltInRegistries.REGISTRY;
            var values=(Map<Registry<?>,?>)VALUES.get(root);
            var sorted=new ArrayList<>(values.keySet());
            sorted.sort(Comparator.comparingInt(root::getId));
            return sorted;
        }
    }
    @SuppressWarnings("unchecked")
    public static <T> Registry<T> registry(ResourceKey<? extends Registry<T>> key){
        var holder=BuiltInRegistries.REGISTRY.get(key.identifier());
        if(holder.isPresent() && holder.get().isBound())return (Registry<T>)holder.get().value();
        for(var registered:registries())if(registered.key().equals(key))return (Registry<T>)registered;
        return null;
    }
    public static List<Registry<?>> registries() {
        // Dependencies with eager suppliers precede their consumers. The remainder follows Mojang's root order.
        var all = new java.util.LinkedHashSet<Registry<?>>();
        Collections.addAll(all, BuiltInRegistries.DATA_COMPONENT_TYPE, BuiltInRegistries.SOUND_EVENT,
            BuiltInRegistries.FLUID, BuiltInRegistries.BLOCK, BuiltInRegistries.ATTRIBUTE, BuiltInRegistries.MOB_EFFECT,
            BuiltInRegistries.POTION, BuiltInRegistries.PARTICLE_TYPE, BuiltInRegistries.ENTITY_TYPE,
            BuiltInRegistries.ITEM, BuiltInRegistries.BLOCK_ENTITY_TYPE, BuiltInRegistries.MENU,
            BuiltInRegistries.RECIPE_TYPE, BuiltInRegistries.RECIPE_SERIALIZER);
        // Holder.Reference.value() is unavailable until the root freezes. The registered values
        // and their assigned numeric IDs already exist at this point.
        all.addAll(RootEntries.ordered());
        all.remove(BuiltInRegistries.CREATIVE_MODE_TAB);
        all.addAll(ExtraRegistries.all());
        all.add(BuiltInRegistries.CREATIVE_MODE_TAB);
        return List.copyOf(all);
    }
    public static int registrySize() {
        return registries().stream().mapToInt(Registry::size).sum();
    }
    public static void localResources(String id) {
        if(!networkOwners.contains(id))localResourcePacks.add(id);
    }
    public static void include(String id) {
        networkOwners.add(id);localResourcePacks.remove(id);
        packs.put(id, Objects.requireNonNull(sources.get(id), id));
    }
    public static void checkOpen() {
        if (frozen)
            throw new IllegalStateException("Registries are frozen");
    }
    public static void attach(String owner, ResourceKey<?> type, Consumer<Registry<?>> reg) {
        checkOpen();
        // NewRegistryEvent publishes mod-defined registries after the mod constructors.
        if (!type.isFor(BuiltInRegistries.REGISTRY.key()))
            throw new IllegalArgumentException("Invalid registry key " + type);
        if (groups.stream().anyMatch(g -> g.register == reg))
            throw new IllegalStateException("Duplicate register " + owner);
        networkOwners.add(owner);localResourcePacks.remove(owner);
        packs.put(owner, Objects.requireNonNull(sources.get(owner), "Undiscovered owner " + owner));
        groups.add(new Group(owner, type, reg));
    }
    public static void source(String id, Path path, boolean hasResources) {
        sources.put(id, path);
        if (hasResources)
            packs.put(id, path);
    }
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void register() {
        try {
            net.minecraft.world.level.block.UnityBlockExperience.verifyRuntime();
            net.minecraft.world.item.UnityTabContents.verifyRuntime();
            Events.INIT.post(null);
            var available=registries();
            for(var group:groups)
                if(available.stream().noneMatch(registry->registry.key().equals(group.type)))
                    throw new IllegalArgumentException("Unregistered registry "+group.type+" requested by "+group.owner);
            for (Registry registry : available) {
                Events.REGISTRY.post(registry);
                Iterable<Group> registrations = groups;
                if (registry == BuiltInRegistries.RECIPE_SERIALIZER) {
                    // Both peers have registered their blocks and items by this phase. Give their
                    // serializers the same IDs before allocating IDs for client display recipes.
                    var gameplayNamespaces = new HashSet<String>();
                    BuiltInRegistries.BLOCK.keySet().forEach(id -> gameplayNamespaces.add(id.getNamespace()));
                    BuiltInRegistries.ITEM.keySet().forEach(id -> gameplayNamespaces.add(id.getNamespace()));
                    registrations = groups.stream().filter(group -> registry.key().equals(group.type))
                        .sorted(Comparator.comparing(group -> !gameplayNamespaces.contains(group.owner))).toList();
                }
                for (var group : registrations)
                    if (registry.key().equals(group.type)) {
                        try {
                            group.register.accept(registry);
                        } catch (RuntimeException | LinkageError failure) {
                            throw new IllegalStateException("Registering " + registry.key().identifier() + " for "
                                + group.owner + " (" + sources.get(group.owner) + ")", failure);
                        }
                    }
            }
            Attachments.register(PluginData.KEY);
            Attachments.register(PluginData.DEATH_STATE);
            Attachments.register(mc.unity.runtime.ProtectionHooks.REFUNDS);
            Events.SERVER_TICK_POST.listen((server,time)->{
                if(server.getTickCount()%20==0)for(var player:server.getPlayerList().getPlayers())mc.unity.runtime.ProtectionHooks.returnPending(player);
            });
            Attachments.register(AuxiliaryLights.VALUES);
            Attachments.register(mc.unity.api.MachineActors.OWNER);
            ExtraRegistries.freeze();
            frozen = true;

        } catch (Exception | LinkageError e) {
            mc.unity.bootstrap.ModDiagnostics.failure(Path.of("."), "初始化模组与注册内容", e, Map.of());
            abort(e);
            throw new IllegalStateException("Content registration failed: " + e.getMessage(), e);
        }
    }
    public static void finish() {
        try {
            EntityAttributes.finish();
        } catch (RuntimeException | LinkageError failure) {
            abort(failure);
            throw failure;
        }
        // Vanilla Items.registerItem also binds each BlockItem to Block.asItem(). Deferred registers bypass
        // it.
        for (Item item : BuiltInRegistries.ITEM)
            if (item instanceof BlockItem block && !Item.BY_BLOCK.containsKey(block.getBlock()))
                block.registerBlocks(Item.BY_BLOCK, item);

        // Register wire schemas after the built-in registries freeze and before sealing the login digest.
        try{Events.PLAY_REGISTRATION.post(null);Events.PLAY_HANDLERS.post(null);}catch(RuntimeException|Error failure){abort(failure);throw failure;}
        if (localResourcePacks.containsAll(packs.keySet()) && WorldRegistries.networkKeys().isEmpty() &&
            ConfigurationNetwork.manifest().isEmpty() && PlayNetwork.manifest().isEmpty())
            return;
        try {
            var hash = MessageDigest.getInstance("SHA-256");
            line(hash, "unity:content/8 " + mc.unity.bootstrap.VanillaBundle.hash(coreArchive()));
            var owners = new TreeMap<String, String>();
            var registriesByName = new TreeMap<String, String>();
            for (var entry : packs.entrySet()) {
                if (localResourcePacks.contains(entry.getKey()))
                    continue;
                var archiveHash = mc.unity.bootstrap.VanillaBundle.hash(entry.getValue());
                owners.put(entry.getKey(),
                           versions.getOrDefault(entry.getKey(), "?") + "@" + archiveHash.substring(0, 12));
                line(hash, entry.getKey() + " " + archiveHash + " " +
                               dependencyStamps.getOrDefault(entry.getValue(), ""));
            }
            ExtraRegistries.digest(row->line(hash,row));
            for (Block block : BuiltInRegistries.BLOCK) {
                for (var state : block.getStateDefinition().getPossibleStates()) {
                    if (Block.BLOCK_STATE_REGISTRY.getId(state) < 0) {
                        Block.BLOCK_STATE_REGISTRY.add(state);
                        state.initCache();
                    }
                    line(hash, "S " + Block.getId(state) + " " + state);
                }
            }
            var serializerRows=new ArrayList<String>();
            int requiredSerializers=0;
            for (Registry registry : registries()) {
                var byName = MessageDigest.getInstance("SHA-256");
                for (Object value : registry) {
                    String row = registry.key().identifier() + " " + registry.getId(value) + " " +
                                 registry.getKey(value);
                    if(Boolean.getBoolean("mc.unity.registryQA") && registry.key().equals(net.minecraft.core.registries.Registries.RECIPE_SERIALIZER))System.out.println("[Unity registry QA] "+row);
                    if(registry.key().equals(net.minecraft.core.registries.Registries.RECIPE_SERIALIZER)){
                        serializerRows.add(row);
                        if("minecraft".equals(registry.getKey(value).getNamespace()))requiredSerializers=serializerRows.size();
                    }else line(hash,row);
                    line(byName, row);
                }
                registriesByName.put(registry.key().identifier().toString(),
                                     HexFormat.of().formatHex(byName.digest()));
            }
            inventory = LoginInventory.snapshot(owners, registriesByName);
            for (var key : WorldRegistries.networkKeys())
                line(hash, "world registry " + key);
            for (String channel : ConfigurationNetwork.manifest())
                line(hash, "configuration " + channel);
            for (String channel : PlayNetwork.manifest())
                line(hash, "play " + channel);
            // The server supplies recipes. A client may own extra display-only serializers at
            // the tail. Commit every common numeric ID and name, all other registries and mods.
            var prefixes=new HashSet<String>();byte[] state=hash.digest();
            for(int i=0;i<serializerRows.size();i++){
                hash.update(state);line(hash,serializerRows.get(i));state=hash.digest();
                if(i+1>=requiredSerializers)prefixes.add(HexFormat.of().formatHex(state));
            }
            serializerPrefixes=Set.copyOf(prefixes);digest=HexFormat.of().formatHex(state);
            System.out.println("[Unity] Registered content " + packs.keySet() + " registry " + digest);
        } catch (Exception | LinkageError e) {
            abort(e);
            throw new IllegalStateException("Registry digest failed", e);
        }
    }
    private static void line(MessageDigest h, String s) {
        h.update((s + "\n").getBytes(StandardCharsets.UTF_8));
    }
    public static String digest() {
        return digest;
    }
    static String declaringArchiveHash() {
        var owners = Set.copyOf(sources.values());
        var origin = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE)
                         .walk(frames
                               -> frames.map(f -> f.getDeclaringClass().getProtectionDomain().getCodeSource())
                                      .filter(Objects::nonNull)
                                      .map(cs -> cs.getLocation())
                                      .filter(url -> url.getProtocol().equals("file"))
                                      .map(url -> {
                                          try {
                                              return Path.of(url.toURI());
                                          } catch (java.net.URISyntaxException e) {
                                              throw new IllegalStateException(e);
                                          }
                                      })
                                      .filter(owners::contains)
                                      .findFirst())
                         .orElse(coreArchive());
        try {
            return mc.unity.bootstrap.VanillaBundle.hash(origin);
        } catch (Exception e) {
            throw new IllegalStateException("Registry declaration source " + origin, e);
        }
    }
    private static Path coreArchive() {
        try {
            return Path.of(Content.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        } catch (java.net.URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }
    private static final Set<Path> upstreamPacks=new HashSet<>();
    public static void upstreamPack(Path file){upstreamPacks.add(file);}
    private static final Set<Path> dataArchives = new HashSet<>();
    private static final Set<Path> assetArchives = new HashSet<>();
    public static void dataArchive(String id, Path file, boolean assets, boolean data) {
        if (assets)
            assetArchives.add(file);
        source(id, file, true);
        localResources(id);
        if (data)
            dataArchives.add(file);
    }
    public static void packs(Map<String, Pack> target, Set<RepositorySource> sources) {
        var type = sources.stream().anyMatch(ServerPacksSource.class ::isInstance)
                       ? PackType.SERVER_DATA
                       : PackType.CLIENT_RESOURCES;
        for (var e : packs.entrySet())
            if (!upstreamPacks.contains(e.getValue()) && (type == PackType.SERVER_DATA ? dataArchives : assetArchives).contains(e.getValue())) {
                String name = "unity/" + e.getKey();
                var title = Component.literal(e.getKey());
                var pack =
                    Pack.readMetaAndCreate(new PackLocationInfo(name, title, MOD_SOURCE, Optional.empty()),
                                           new FilePackResources.FileResourcesSupplier(e.getValue()), type,
                                           new PackSelectionConfig(true, Pack.Position.TOP, false));
                if (pack == null || target.putIfAbsent(name, pack) != null)
                    throw new IllegalStateException("Invalid or duplicate data pack " + name);
            }
        packs(target);
    }
    public static void packs(Map<String, Pack> target) {
        mount(target, "unity_common_tags", "Unity common item tags", coreArchive());
        var mounted = new HashSet<Path>();
        packs.forEach((id, file) -> {
            if (!upstreamPacks.contains(file) && !dataArchives.contains(file) && !assetArchives.contains(file) && mounted.add(file))
                mount(target, "unity/" + id, id, file);
        });
    }
    private static void mount(Map<String, Pack> target, String name, String label, Path file) {
        var title = Component.literal(label);
        var info = new PackLocationInfo(name, title, MOD_SOURCE, Optional.empty());
        var meta = new Pack.Metadata(title, PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), List.of());
        var pack = new Pack(info, new FilePackResources.FileResourcesSupplier(file), meta,
                            new PackSelectionConfig(true, Pack.Position.TOP, false));
        if (target.putIfAbsent(name, pack) != null)
            throw new IllegalStateException("Duplicate resource pack " + name);
    }
    public static void creative(CreativeModeTab tab, Object out,
                                CreativeModeTab.ItemDisplayParameters context) {
        TabPages.invalidate();
        if (!Events.CREATIVE.empty())
            UnityTabContents.edit(out, context,
                                  entries -> Events.CREATIVE.post(new Events.Tab(tab,entries,context)));
    }
    public static void resetIfUnowned() {
        if (owner == null)
            reset();
    }
    public static void reset() {
        TabPages.reset();
        owner = null;
        groups.clear();
        sources.clear();
        WorldRegistries.reset();
        Drops.clear();
        SpawnRules.clear();
        ExtraRegistries.clear();
        EntityAttributes.clear();
        packs.clear();
        dataArchives.clear(); upstreamPacks.clear();
        assetArchives.clear();
        localResourcePacks.clear();networkOwners.clear();
        versions.clear();
        inventory = LoginInventory.snapshot(Map.of(), Map.of());
        dependencyStamps = Map.of();
        frozen = false;
        digest = "";serializerPrefixes=Set.of();
        nextColumn = 7;
        requestedOrder.clear();
        tabOrder.clear();
        Events.clear();
        ConfigurationNetwork.clear();
        LivingFlow.clear();
        PlayNetwork.clear();
        LoginSync.clear();
    }
}
