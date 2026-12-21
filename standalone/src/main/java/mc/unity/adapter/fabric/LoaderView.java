package mc.unity.adapter.fabric;
import net.fabricmc.loader.api.*;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.api.EnvType;
import java.util.*;
import java.io.*;
import java.nio.file.*;
import mc.unity.adapter.Entry;
import mc.unity.adapter.common.FmlDescriptor;
public final class LoaderView implements FabricLoader, AutoCloseable {
    private volatile net.fabricmc.loader.api.ObjectShare share=net.fabricmc.loader.impl.UnityObjectShare.create();
    public net.fabricmc.loader.api.ObjectShare getObjectShare(){return share;}
    public static final LoaderView INSTANCE = new LoaderView();
    public static final LanguageAdapter DEFAULT_ADAPTER=new LanguageAdapter(){
        public <T>T create(ModContainer owner,String definition,Class<T> type)throws LanguageAdapterException{
            try{return type.cast(resolve(definition,type));}catch(ReflectiveOperationException | IllegalArgumentException | ClassCastException ex){throw new LanguageAdapterException(definition,ex);}
        }
    };
    private record Provider(View owner,String implementation){}
    private Map<String,Provider> adapters=Map.of();
    private volatile Map<String, View> mods = Map.of();
    private volatile Map<String,View> aliases=Map.of();
    private volatile Path game;
    private boolean upstream;
    public static void installRegistryMirror(){
        mc.unity.core.WorldRegistries.mirror(new mc.unity.core.WorldRegistries.Mirror(){
            public <T> void register(net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<T>> key,
                com.mojang.serialization.Codec<T> file,com.mojang.serialization.Codec<T> wire,boolean skipEmpty){
                if(wire==null)net.fabricmc.fabric.api.event.registry.DynamicRegistries.register(key,file);
                else net.fabricmc.fabric.api.event.registry.DynamicRegistries.registerSynced(key,file,wire,skipEmpty
                    ?new net.fabricmc.fabric.api.event.registry.DynamicRegistries.SyncOption[]{net.fabricmc.fabric.api.event.registry.DynamicRegistries.SyncOption.SKIP_WHEN_EMPTY}
                    :new net.fabricmc.fabric.api.event.registry.DynamicRegistries.SyncOption[0]);
            }
        });
    }
    public static boolean upstream() {
        return INSTANCE.upstream;
    }
    private volatile EnvType side;
    private volatile String[] launchArguments = new String[0];
    private static final Set<String> SENSITIVE_OPTIONS = Set.of(
        "accesstoken", "clientid", "profileproperties", "proxypass", "proxyuser",
        "username", "userproperties", "uuid", "xuid");

    @Override
    public String[] getLaunchArguments(boolean sanitize) {
        String[] snapshot = launchArguments;
        if (!sanitize) return snapshot.clone();
        List<String> visible = new ArrayList<>(snapshot.length);
        for (int i = 0; i < snapshot.length; i++) {
            String arg = snapshot[i];
            if (arg.startsWith("--")) {
                int separator = arg.indexOf('=');
                String option = arg.substring(2, separator < 0 ? arg.length() : separator);
                if (SENSITIVE_OPTIONS.contains(option.toLowerCase(Locale.ROOT))) {
                    if (separator < 0 && i + 1 < snapshot.length && !snapshot[i + 1].startsWith("--")) i++;
                    continue;
                }
            }
            visible.add(arg);
        }
        return visible.toArray(String[]::new);
    }

    @Override
    @Deprecated
    public Object getGameInstance() {
        if (side == EnvType.SERVER) return mc.unity.runtime.ServerHooks.currentServer();
        if (side != EnvType.CLIENT) return null;
        // A preLaunch entrypoint must not trigger early linking of the Minecraft client.
        var loader = getClass().getClassLoader();
        try {
            return loader.getClass().getMethod("clientInstance").invoke(loader);
        } catch (NoSuchMethodException ordinaryClasspath) {
            return null;
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot read the current Minecraft client", failure);
        }
    }
    private record Number(String getFriendlyString) implements Version {
        public int compareTo(Version o) {
            try {
                return FabricVersions.compare(getFriendlyString, o.getFriendlyString());
            } catch (IOException e) {
                return getFriendlyString.compareTo(o.getFriendlyString());
            }
        }
    }
    private static final class View implements ModContainer, ModMetadata {
        final Entry entry;
        final String name;
        FileSystem fs;
        com.google.gson.JsonObject metadata = new com.google.gson.JsonObject();
        View parent;
        String subLocation;
        public net.fabricmc.loader.api.metadata.ModOrigin getOrigin(){
            return new net.fabricmc.loader.api.metadata.ModOrigin(){
                public Kind getKind(){return parent==null?Kind.PATH:Kind.NESTED;}
                public List<Path> getPaths(){if(parent!=null)throw new UnsupportedOperationException("Nested origin");return List.of(entry.file());}
                public String getParentModId(){if(parent==null)throw new UnsupportedOperationException("File origin");return parent.getId();}
                public String getParentSubLocation(){if(parent==null)throw new UnsupportedOperationException("File origin");return Objects.requireNonNull(subLocation);}
            };
        }
        private volatile List<net.fabricmc.loader.api.metadata.ModDependency> dependencies;
        public Collection<net.fabricmc.loader.api.metadata.ModDependency> getDependencies(){
            var cached=dependencies;
            if(cached!=null)return cached;
            var parsed=new ArrayList<net.fabricmc.loader.api.metadata.ModDependency>();
            for(var kind:net.fabricmc.loader.api.metadata.ModDependency.Kind.values()){
                var declarations=metadata.getAsJsonObject(kind.getKey());
                if(declarations==null)continue;
                for(var row:declarations.entrySet()){
                    var value=row.getValue();
                    var ranges=value.isJsonArray()?value.getAsJsonArray().asList().stream().map(com.google.gson.JsonElement::getAsString).toList():List.of(value.getAsString());
                    try{parsed.add(new net.fabricmc.loader.impl.metadata.ModDependencyImpl(kind,row.getKey(),ranges));}
                    catch(net.fabricmc.loader.api.VersionParsingException ex){throw new IllegalArgumentException(getId()+" "+kind.getKey()+" "+row.getKey(),ex);}
                }
            }
            return dependencies=List.copyOf(parsed);
        }
        public boolean containsCustomElement(String key){return containsCustomValue(key);}
        public Collection<String> getLicense(){
            var license=metadata.get("license");if(license==null)return List.of();
            if(license.isJsonPrimitive())return List.of(license.getAsString());
            var result=new ArrayList<String>();license.getAsJsonArray().forEach(x->result.add(x.getAsString()));return List.copyOf(result);
        }
        public Collection<net.fabricmc.loader.api.metadata.Person> getAuthors(){
            return people("authors");
        }
        public Collection<net.fabricmc.loader.api.metadata.Person> getContributors(){return people("contributors");}
        private static net.fabricmc.loader.api.metadata.ContactInformation contact(com.google.gson.JsonObject holder){
            var links=new LinkedHashMap<String,String>();if(holder.has("contact"))
                holder.getAsJsonObject("contact").entrySet().forEach(x->links.put(x.getKey(),x.getValue().getAsString()));
            var data=Map.copyOf(links);
            return new net.fabricmc.loader.api.metadata.ContactInformation(){public Optional<String> get(String key){return Optional.ofNullable(data.get(key));}public Map<String,String> asMap(){return data;}};
        }
        public net.fabricmc.loader.api.metadata.ContactInformation getContact(){return contact(metadata);}
        public net.fabricmc.loader.api.metadata.ModEnvironment getEnvironment(){
            var value=metadata.get("environment");return value==null || value.getAsString().isEmpty() || value.getAsString().equals("*")?net.fabricmc.loader.api.metadata.ModEnvironment.UNIVERSAL:
                net.fabricmc.loader.api.metadata.ModEnvironment.valueOf(value.getAsString().toUpperCase(Locale.ROOT));
        }
        public Collection<String> getProvides(){
            if(!metadata.has("provides"))return List.of();
            var ids=new ArrayList<String>();metadata.getAsJsonArray("provides").forEach(v->ids.add(v.getAsString()));return List.copyOf(ids);
        }
        private Collection<net.fabricmc.loader.api.metadata.Person> people(String key){
            if(!metadata.has(key))return List.of();var result=new ArrayList<net.fabricmc.loader.api.metadata.Person>();
            for(var el:metadata.getAsJsonArray(key)){
                var name=el.isJsonPrimitive()?el.getAsString():el.getAsJsonObject().get("name").getAsString();
                var info=el.isJsonObject()?contact(el.getAsJsonObject()):net.fabricmc.loader.api.metadata.ContactInformation.EMPTY;
                result.add(new net.fabricmc.loader.api.metadata.Person(){public String getName(){return name;}public net.fabricmc.loader.api.metadata.ContactInformation getContact(){return info;}});
            }return List.copyOf(result);
        }
        final List<ModContainer> children = new ArrayList<>();
        final Map<EntryKey, Resolution> instances = new HashMap<>();
        public Optional<ModContainer> getContainingMod() {
            return Optional.ofNullable(parent);
        }
        public Collection<ModContainer> getContainedMods() {
            return List.copyOf(children);
        }
        public String getType() {
            return entry.id().equals("fabricloader") || entry.id().equals("minecraft") ||
                    entry.id().equals("java")
                ? "builtin"
                : "fabric";
        }
        public boolean containsCustomValue(String key) {
            return metadata.has("custom") && metadata.getAsJsonObject("custom").has(key);
        }
        public String getDescription(){return metadata.has("description")?metadata.get("description").getAsString():"";}
        public Map<String,net.fabricmc.loader.api.metadata.CustomValue> getCustomValues(){
            if(!metadata.has("custom") || !metadata.get("custom").isJsonObject())return Map.of();
            var values=new LinkedHashMap<String,net.fabricmc.loader.api.metadata.CustomValue>();
            metadata.getAsJsonObject("custom").entrySet().forEach(e->values.put(e.getKey(),MetadataValue.of(e.getValue())));
            return Collections.unmodifiableMap(values);
        }
        public net.fabricmc.loader.api.metadata.CustomValue getCustomValue(String key) {
            return containsCustomValue(key) ? MetadataValue.of(metadata.getAsJsonObject("custom").get(key))
                                            : null;
        }
        public Optional<String> getIconPath(int size) {
            var icon = metadata.get("icon");
            if (icon == null)
                return Optional.empty();
            if (icon.isJsonPrimitive())
                return Optional.of(icon.getAsString());
            var sizes = new TreeMap<Integer, String>();
            icon.getAsJsonObject().entrySet().forEach(
                e -> sizes.put(Integer.parseInt(e.getKey()), e.getValue().getAsString()));
            if (sizes.isEmpty())
                return Optional.empty();
            var result = sizes.ceilingEntry(size);
            return Optional.of((result == null ? sizes.lastEntry() : result).getValue());
        }
        View(Entry entry, String title) {
            this.entry = entry;
            this.name = title;
        }
        public ModMetadata getMetadata() {
            return this;
        }
        public String getId() {
            return entry.id();
        }
        public String getName() {
            return name;
        }
        public Version getVersion() {
            try { return Version.parse(entry.version()); }
            catch (net.fabricmc.loader.api.VersionParsingException invalid) { throw new IllegalStateException("Invalid version for "+entry.id(), invalid); }
        }
        public synchronized List<Path> getRootPaths() {
            try {
                if (Files.isDirectory(entry.file()))
                    return List.of(entry.file());
                if (fs == null)
                    fs = FileSystems.newFileSystem(entry.file());
                return List.of(fs.getPath("/"));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        synchronized void close() throws IOException {
            if (fs != null)
                fs.close();
        }
    }
    public static void bootstrap(Path game, boolean client, Collection<Entry> entries) throws Exception {
        INSTANCE.bind(game, client, entries);
    }
    public void bind(Path game, boolean client, Collection<Entry> entries) throws Exception {
        this.game = game;
        var domain = getClass().getClassLoader();
        try {
            launchArguments = (String[]) domain.getClass().getMethod("gameArguments").invoke(domain);
        } catch (NoSuchMethodException ordinaryClasspath) {
            launchArguments = new String[0];
        }
        try {
            upstream = (boolean)getClass()
                           .getClassLoader()
                           .getClass()
                           .getMethod("fullFabricApi")
                           .invoke(getClass().getClassLoader());
        } catch (NoSuchMethodException ordinaryClasspath) {
            upstream = false;
        }
        side = client ? EnvType.CLIENT : EnvType.SERVER;
        var map = new LinkedHashMap<String, View>();
        for (var e : entries) {
            String name = e.id();
            com.google.gson.JsonObject metadata = null;
            if (e.kind() == Entry.Kind.FABRIC) {
                if (Files.isDirectory(e.file())) {
                    Path descriptor=e.file().resolve("fabric.mod.json");
                    try (var reader=Files.newBufferedReader(descriptor)) {
                        metadata=com.google.gson.JsonParser.parseReader(reader).getAsJsonObject();
                    }
                } else try (var jar = new java.util.jar.JarFile(e.file().toFile(), true)) {
                    metadata=mc.unity.adapter.common.NestedArchives.json(jar, "fabric.mod.json");
                }
                if (metadata!=null && metadata.has("name")) name=metadata.get("name").getAsString();
            }
            var early = mods.get(e.id());
            var v = early != null && early.entry.file().equals(e.file()) ? early : new View(e, name);
            if (metadata != null)
                v.metadata = metadata;
            v.children.clear();
            v.parent = null;
            map.put(e.id(), v);
        }
        {
            var javaEntry = new Entry("java", Integer.toString(Runtime.version().feature()), List.of(),
                                      Entry.Kind.FABRIC, Path.of(System.getProperty("java.home")), List.of());
            map.put("java", mods.getOrDefault("java", new View(javaEntry, "Java")));
        }
        Path own = Path.of(LoaderView.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        for (String id :
             List.of("fabricloader", "fabric-api", "fabric-api-lookup-api-v1", "fabric-lifecycle-events-v1", "fabric-entity-events-v1",
                     "fabric-api-base", "fabric-resource-loader-v1", "fabric-data-attachment-api-v1",
                     "fabric-resource-conditions-api-v1","fabric-screen-api-v1","fabric-object-builder-api-v1", "fabric-networking-api-v1", "fabric-command-api-v2",
                     "fabric-message-api-v1", "fabric-convention-tags-v2", "fabric-serialization-api-v1", "fabric-transfer-api-v1",
                     "fabric-creative-tab-api-v1", "fabric-registry-sync-v0", "fabric-rendering-v1",
                     "fabric-model-loading-api-v1", "fabric-events-interaction-v0", "fabric-recipe-api-v1")) {
            if (!client && FabricAdapter.clientModule(id)) continue;
            if (upstream && !id.equals("fabricloader"))
                continue;
            var e = new Entry(id, FabricAdapter.fixed(id), List.of(), Entry.Kind.FABRIC, own, List.of());
            map.putIfAbsent(id, mods.getOrDefault(id, new View(e, id + " (Unity compatibility)")));
        }
        try {
            var loader = getClass().getClassLoader();
            var vanilla = (Path)loader.getClass().getMethod("vanillaPath").invoke(loader);
            var mc = new Entry("minecraft", "26.2", List.of(), Entry.Kind.FABRIC, vanilla, List.of());
            map.put("minecraft", mods.getOrDefault("minecraft", new View(mc, "Minecraft")));
            @SuppressWarnings("unchecked")
            var parents = (Map<Path, Path>)loader.getClass().getMethod("containers").invoke(loader);
            var locations=(Map<Path,String>)loader.getClass().getMethod("childLocations").invoke(loader);
            var owners = new HashMap<Path, View>();
            map.values().forEach(v -> owners.putIfAbsent(v.entry.file(), v));
            for (var v : map.values()) {
                var file = parents.get(v.entry.file());
                var parent = file == null ? null : owners.get(file);
                if (parent != null) {
                    v.parent = parent;v.subLocation=locations.get(v.entry.file());
                    parent.children.add(v);
                }
            }
        } catch (NoSuchMethodException ordinaryClasspath) {}
        var providers=new LinkedHashMap<String,Provider>();
        for(var view:map.values()){
            if(!view.metadata.has("languageAdapters"))continue;
            for(var row:view.metadata.getAsJsonObject("languageAdapters").entrySet()){
                var name=row.getKey();var klass=row.getValue().getAsString();
                if(name.isBlank() || name.equals("default") || providers.putIfAbsent(name,new Provider(view,klass))!=null)
                    throw new IOException("Duplicate or reserved Fabric language adapter "+name+" in "+view.getId());
            }
        }
        var provided=new HashMap<String,View>();
        for(var entry:entries)for(String id:entry.provides())provided.putIfAbsent(id,map.get(entry.id()));
        var previous=mods;
        aliases=Map.copyOf(provided);adapters=Map.copyOf(providers);mods=Collections.unmodifiableMap(map);
        IOException failure=null;
        for(var old:previous.values())if(map.get(old.getId())!=old){
            try{old.close();}catch(IOException ex){if(failure==null)failure=ex;else failure.addSuppressed(ex);}
        }
        if(failure!=null)throw failure;
    }
    public MappingResolver getMappingResolver() {
        return Names.INSTANCE;
    }
    public <T> List<net.fabricmc.loader.api.entrypoint.EntrypointContainer<T>>
    getEntrypointContainers(String key, Class<T> type) {
        var result = new ArrayList<net.fabricmc.loader.api.entrypoint.EntrypointContainer<T>>();
        for(var v:mods.values())result.addAll(entriesFor(v,key,type));
        return List.copyOf(result);
    }
    public <T> List<net.fabricmc.loader.api.entrypoint.EntrypointContainer<T>> entriesFor(String id,String key,Class<T> type){
        var v=mods.get(id);return v==null?List.of():entriesFor(v,key,type);
    }
    private <T> List<net.fabricmc.loader.api.entrypoint.EntrypointContainer<T>> entriesFor(View v,String key,Class<T> type){
        var result=new ArrayList<net.fabricmc.loader.api.entrypoint.EntrypointContainer<T>>();
        {
            var points = v.metadata.getAsJsonObject("entrypoints");
            if (points == null || !points.has(key))return List.of();
            for (var row : points.getAsJsonArray(key)) {
                var definition = row.isJsonPrimitive() ? row.getAsString()
                                                       : row.getAsJsonObject().get("value").getAsString();
                String adapter=row.isJsonPrimitive() || !row.getAsJsonObject().has("adapter")?"default":row.getAsJsonObject().get("adapter").getAsString();
                result.add(new net.fabricmc.loader.api.entrypoint.EntrypointContainer<T>() {
                    public ModContainer getProvider() {
                        return v;
                    }
                    public String getDefinition() {
                        return definition;
                    }
                    public T getEntrypoint() {
                        return instance(v, new EntryKey(key,definition,type,adapter), type);
                    }
                });
            }
        }
        return List.copyOf(result);
    }
    private record EntryKey(String stage,String definition,Class<?> type,String adapter) {}
    private static final class Resolution {
        Thread owner = Thread.currentThread();
        final java.util.concurrent.CompletableFuture<Object> result =
            new java.util.concurrent.CompletableFuture<>();
    }
    private final Map<Thread, Resolution> waiting = new IdentityHashMap<>();
    private <T> T instance(View view, EntryKey key, Class<T> type) {
        Thread caller = Thread.currentThread();
        Resolution slot;
        boolean construct;
        synchronized (waiting) {
            slot = view.instances.get(key);
            construct = slot == null;
            if (construct) {
                slot = new Resolution();
                view.instances.put(key, slot);
            } else if (!slot.result.isDone()) {
                for (var dependency = slot; dependency != null && !dependency.result.isDone();
                     dependency = waiting.get(dependency.owner)) {
                    if (dependency.owner == caller)
                        throw new IllegalStateException("Circular Fabric entrypoint " + view.getId() + " " +
                                                        key.definition);
                }
                waiting.put(caller, slot);
            }
        }
        if (construct) {
            try {
                LanguageAdapter adapter=DEFAULT_ADAPTER;
                if(!key.adapter.equals("default")){
                    Provider provider=adapters.get(key.adapter);
                    if(provider==null)throw new LanguageAdapterException("Unknown "+key.adapter+" for "+view.getId()+"/"+key.stage);
                    adapter=instance(provider.owner,new EntryKey("languageAdapter",provider.implementation,LanguageAdapter.class,"default"),LanguageAdapter.class);
                }
                if(key.stage.equals("languageAdapter")){
                    var impl=Class.forName(key.definition,false,getClass().getClassLoader());
                    if(!LanguageAdapter.class.isAssignableFrom(impl) || !Files.isSameFile(view.entry.file(),Path.of(impl.getProtectionDomain().getCodeSource().getLocation().toURI())))
                        throw new IOException("Foreign Fabric language adapter "+key.definition+" in "+view.getId());
                }
                if(key.adapter.equals("default") && Set.of("preLaunch","main","client","server").contains(key.stage)){
                    var origin=Class.forName(key.definition.split("::",2)[0],false,getClass().getClassLoader()).getProtectionDomain().getCodeSource();
                    if(origin==null || !Files.isSameFile(view.entry.file(),Path.of(origin.getLocation().toURI())))throw new IOException("Foreign "+key.stage+" entrypoint "+key.definition);
                }
                Object value=Objects.requireNonNull(adapter.create(view,key.definition,type),"null entrypoint");
                synchronized (waiting) {
                    slot.owner = null;
                }
                slot.result.complete(value);
            } catch (Throwable failure) {
                synchronized (waiting) {
                    view.instances.remove(key, slot);
                    slot.owner = null;
                }
                slot.result.completeExceptionally(failure);
            }
        }
        try {
            return type.cast(slot.result.join());
        } catch (java.util.concurrent.CompletionException ex) {
            if (ex.getCause() instanceof Error error)
                throw error;
            throw new net.fabricmc.loader.api.EntrypointException(key.stage, view.getId(),
                                            ex.getCause());
        } finally {
            synchronized (waiting) {
                waiting.remove(caller, slot);
            }
        }
    }
    private static java.lang.reflect.Method sam(Class<?> type) {
        java.lang.reflect.Method result = null;
        for (var method : type.getMethods()) {
            if (!java.lang.reflect.Modifier.isAbstract(method.getModifiers()) || method.isBridge())
                continue;
            try {
                Object.class.getMethod(method.getName(), method.getParameterTypes());
                continue;
            } catch (NoSuchMethodException realAbstractMethod) {}
            if (result == null)
                result = method;
            else if (!result.getName().equals(method.getName()) ||
                     !Arrays.equals(result.getParameterTypes(), method.getParameterTypes()))
                throw new IllegalArgumentException("Expected a functional entrypoint interface " +
                                                   type.getName());
            else if (result.getReturnType().isAssignableFrom(method.getReturnType()))
                result = method;
        }
        if (!type.isInterface() || result == null)
            throw new IllegalArgumentException("Expected a functional entrypoint interface " +
                                               type.getName());
        return result;
    }
    public <T> T entrypoint(String id, String key, String definition, Class<T> type) {
        for (var container : getEntrypointContainers(key, type))
            if (container.getProvider().getMetadata().getId().equals(id) &&
                container.getDefinition().equals(definition))
                return container.getEntrypoint();
        throw new IllegalArgumentException("Unknown " + key + " entrypoint " + id + " " + definition);
    }
    private static <T> Object resolve(String definition, Class<T> type) throws ReflectiveOperationException {
        var parts = definition.split("::", 2);
        var cls = Class.forName(parts[0], true, LoaderView.class.getClassLoader());
        if (parts.length == 1)
            return cls.asSubclass(type).getDeclaredConstructor().newInstance();
        if (parts[1].equals("<init>")) {
            sam(type);
            var constructors = cls.getDeclaredConstructors();
            if (constructors.length != 1) throw new IllegalArgumentException("Ambiguous constructor " + definition);
            var handle = java.lang.invoke.MethodHandles.publicLookup().unreflectConstructor(constructors[0]);
            return java.lang.invoke.MethodHandleProxies.asInterfaceInstance(type, handle);
        }
        try {
            var field = cls.getField(parts[1]);
            if (!java.lang.reflect.Modifier.isStatic(field.getModifiers()) ||
                    !type.isAssignableFrom(field.getType()) ||
                    Arrays.stream(cls.getDeclaredMethods()).anyMatch(method -> method.getName().equals(parts[1])))
                throw new IllegalArgumentException("Invalid or ambiguous Fabric entrypoint " + definition);
            return type.cast(field.get(null));
        } catch (NoSuchFieldException absent) {
            var abstractMethod = sam(type);
            java.lang.reflect.Method method;
            try {
                method = cls.getMethod(parts[1], abstractMethod.getParameterTypes());
            } catch (NoSuchMethodException differentErasure) {
                var named = Arrays.stream(cls.getMethods())
                                .filter(m
                                        -> !m.isBridge() && m.getName().equals(parts[1]) &&
                                               m.getParameterCount() == abstractMethod.getParameterCount())
                                .toList();
                if (named.size() != 1)
                    throw differentErasure;
                method = named.getFirst();
            }
            var handle = java.lang.invoke.MethodHandles.publicLookup().unreflect(method);
            if (!java.lang.reflect.Modifier.isStatic(method.getModifiers()))
                handle = handle.bindTo(cls.getConstructor().newInstance());
            return java.lang.invoke.MethodHandleProxies.asInterfaceInstance(type, handle);
        }
    }
    public void close() throws IOException {
        try {
            IOException failure = null;
            for (var view : mods.values()) {
                try {
                    view.close();
                } catch (IOException e) {
                    if (failure == null)
                        failure = e;
                    else
                        failure.addSuppressed(e);
                }
            }
            if (failure != null)
                throw failure;
        } finally {
            share=net.fabricmc.loader.impl.UnityObjectShare.create();
            adapters=Map.of();mods=Map.of();aliases=Map.of();
            if (side != null && !upstream) {
                net.fabricmc.fabric.impl.lookup.block.BlockApiLookupImpl.clearSession();
                net.fabricmc.fabric.impl.lookup.entity.EntityApiLookupImpl.clearSession();
                net.fabricmc.fabric.impl.lookup.item.ItemApiLookupImpl.clearSession();
            }
            upstream = false;
            game = null;
            side = null;
            launchArguments = new String[0];
        }
    }
    public EnvType getEnvironmentType() {
        return side;
    }
    public boolean isDevelopmentEnvironment() {
        return false;
    }
    public Path getGameDir() {
        Path directory = game;
        if (directory == null) throw new IllegalStateException("Fabric loader has no active game directory");
        return directory;
    }
    public Path getConfigDir() {
        try {
            return Files.createDirectories(getGameDir().resolve("config"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
    public boolean isModLoaded(String id) {
        return getModContainer(id).isPresent();
    }
    public Optional<ModContainer> getModContainer(String id) {
        return Optional.ofNullable(mods.getOrDefault(id.equals("fabric")?"fabric-api":id,aliases.get(id)));
    }
    public Collection<ModContainer> getAllMods() {
        return List.copyOf(mods.values());
    }
}
