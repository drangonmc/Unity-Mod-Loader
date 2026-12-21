package mc.unity.runtime;
import java.io.*;
import java.lang.classfile.*;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.JarFile;
import mc.unity.adapter.Entry;
import mc.unity.adapter.common.*;
import mc.unity.adapter.fabric.*;
import mc.unity.adapter.forge.ForgeCommands;
import mc.unity.adapter.neoforge.*;
import mc.unity.core.*;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
public final class Platforms implements AutoCloseable {
    private static volatile Platforms active;
    private boolean client;
    private final Map<String, List<String>> neoSubscribers = new HashMap<>();
    private final Map<String, net.neoforged.fml.ModContainer> neoContainers = new LinkedHashMap<>();
    private final Set<String> presentationCandidates=new HashSet<>();
    private final Map<String,FMLJavaModLoadingContext> forgeById=new LinkedHashMap<>();
    private List<Entry> ordered = List.of();
    private boolean hasNeoMods, hasForgeMods;
    private final Set<net.minecraft.resources.Identifier> forgeBlocks=java.util.concurrent.ConcurrentHashMap.newKeySet();
    public static void registeredForgeBlock(net.minecraft.core.Registry<?> registry,net.minecraft.resources.Identifier id){
        var session=active;
        if(session!=null && registry.key().equals(net.minecraft.core.registries.Registries.BLOCK)) session.forgeBlocks.add(id);
    }
    public static boolean isForgeRegistration(net.minecraft.world.level.block.Block block){
        var session=active;
        return session!=null && session.forgeBlocks.contains(block.builtInRegistryHolder().key().identifier());
    }
    public static boolean hasForgeMods(){var session=active;return session!=null && session.hasForgeMods;}
    public static boolean hasNeoMods(){
        var session=active;
        return session!=null && session.hasNeoMods;
    }
    private Set<String> ids = Set.of();
    private boolean closed;
    public static net.minecraftforge.fml.ModLoadingContext forgeContext(String id){return active==null?null:active.forgeById.get(id);}
    public static Entry.Kind ownerKind(Class<?> type){
        var session=active;
        var source=type.getProtectionDomain().getCodeSource();
        if(session==null || source==null)return null;
        var url=source.getLocation();
        if(!url.getProtocol().equals("file"))return null;
        try{
            var path=Path.of(url.toURI()).toAbsolutePath().normalize();
            for(var entry:session.ordered)if(entry.file().toAbsolutePath().normalize().equals(path))return entry.kind();
            return null;
        }catch(java.net.URISyntaxException invalid){throw new IllegalStateException(url.toString(),invalid);}
    }
    public static boolean present(String id) {
        return "minecraft".equals(id) || active != null && active.ids.contains(id);
    }
    /** A provider-owned bus can register listeners without passing through NeoBus. */
    public static boolean mayHaveClientModListener(Class<? extends net.neoforged.fml.event.IModBusEvent> type) {
        var session=active;
        return session!=null && session.client && (!session.languages.isEmpty() || NeoBus.clientEvent(type));
    }
    public static void clientModEvent(net.neoforged.bus.api.Event event){
        var session=active;if(session==null || !session.client)return;
        modEvent(event);
    }
    private final Set<java.io.Closeable> resources=Collections.newSetFromMap(new IdentityHashMap<>());
    public static void ownResource(java.io.Closeable resource){
        var session=active;
        if(session==null)return; // A standalone data provider can close its helper explicitly.
        synchronized(session.resources){
            if(session.closed)throw new IllegalStateException("Mod session already closed");
            session.resources.add(resource);
        }
    }
    public static void releaseResource(java.io.Closeable resource){
        var session=active;
        if(session!=null)synchronized(session.resources){session.resources.remove(resource);}
    }
    public static boolean available(){return active!=null;}
    public static void modEvent(net.neoforged.bus.api.Event event){
        var session=active;if(session==null)return;
        for(var owner:session.neoContainers.values()){
            var previous=net.neoforged.fml.ModLoadingContext.enter(owner);
            try{owner.unityPost(event);}finally{net.neoforged.fml.ModLoadingContext.enter(previous);}
        }
    }
    public List<String> ids() {
        return ordered.stream().map(Entry::id).toList();
    }
    private final Map<String,net.neoforged.neoforgespi.language.IModLanguageLoader> languageProviders=new HashMap<>();
    private JavaLanguage javaLanguage;
    public static net.neoforged.neoforgespi.language.IModLanguageLoader language(String id){
        var current=active;
        if(current==null)throw new IllegalStateException("Language lookup outside a mod session");
        return current.languageProviders.getOrDefault(id,current.javaLanguage);
    }
    private final Map<String,FmlDescriptor.Language> languages=new LinkedHashMap<>();
    private static ClassLoader domain() {
        return Platforms.class.getClassLoader();
    }
    public static Platforms open(Path game, Collection<String> reserved) throws Exception {
        return open(game, reserved, "SERVER");
    }
    public static Platforms open(Path game, Collection<String> reserved, String side) throws Exception {
        if (active != null)
            throw new IllegalStateException("Duplicate mod session");
        var session = new Platforms();
        session.client = side.equals("CLIENT");
        active = session;
        try {
            Map<Path, JarFile> jars;
            try {
                @SuppressWarnings("unchecked")
                var mounted = (Map<Path, JarFile>)domain()
                                  .getClass()
                                  .getMethod("archives", Path.class, boolean.class)
                                  .invoke(domain(), game, side.equals("CLIENT"));
                jars = mounted;
            } catch (InvocationTargetException e) {
                if (e.getCause() instanceof Exception cause)
                    throw cause;
                throw e;
            }
            var byId = new TreeMap<String, Entry>();
            var seen = new HashSet<>(reserved);
            var metadata = new HashMap<String, FmlDescriptor.Meta>();
            var abi = new PlatformAbi();
            var unsupported = new TreeMap<String, LinkedHashMap<String, String>>();
            for (var j : jars.entrySet()) {
                Path file = j.getKey();
                JarFile jar = j.getValue();
                try {
                    boolean f = jar.getEntry("fabric.mod.json") != null,
                            n = jar.getEntry("META-INF/neoforge.mods.toml") != null,
                            g = jar.getEntry("META-INF/mods.toml") != null;
                    boolean plain = (boolean)domain()
                                        .getClass()
                                        .getMethod("plainLibrary", Path.class)
                                        .invoke(domain(), file);

                    boolean dataPack = f && (g || n) && UniversalData.matches(jar);
                    var choice = PlatformChoice.read(jar);
                    if (choice.multiple())
                        System.out.println("[Unity] " + file.getFileName() + " selected " + choice.kind() +
                                           " on " + side);
                    if (!plain && choice.kind() == null)
                        throw new IOException("Expected one supported platform descriptor");
                    var annotated = new ArrayList<ClassModel>();
                    var models = new ArrayList<ClassModel>();
                    var omitted =
                        session.client ? Set.<String>of() : mc.unity.bootstrap.GameLoader.clientEntries(jar);
                    for (var entry : jar.versionedStream()
                                         .filter(it
                                                 -> !it.getName().startsWith("META-INF/versions/") &&
                                                        !omitted.contains(it.getName()))
                                         .toList())
                        if (entry.getName().endsWith(".class") &&
                            !entry.getName().equals("module-info.class")) {
                            try (var in = jar.getInputStream(entry)) {
                                byte[] bytes=in.readAllBytes();
                                var m=ClassFile.of().parse(f?mc.unity.bootstrap.FabricSides.members(bytes,session.client,domain()):bytes);
                                if (!(m.thisClass().asInternalName() + ".class").equals(entry.getName()))
                                    throw new IOException("Class name/path mismatch " + entry.getName());
                                models.add(m);
                                if (m.findAttribute(Attributes.runtimeVisibleAnnotations()).isPresent())
                                    annotated.add(m);
                            }
                        }
                    var inactive = FabricEntrypoints.inactive(
                        f ? NestedArchives.json(jar, "fabric.mod.json") : null, session.client, models);
                    inactive = new HashSet<>(inactive);
                    inactive.addAll(mc.unity.adapter.common.SidedClasses.inactive(
                        models, choice, session.client,
                        f ? NestedArchives.json(jar, "fabric.mod.json") : null));
                    for (var model : models)
                        if (!inactive.contains(model.thisClass().asInternalName())) {
                            try {
                                String name=model.thisClass().asInternalName();
                                java.util.function.Predicate<String> dormant=reason -> false;
                                try { abi.verify(model,dormant); }
                                catch (IOException first) {
                                    String archive=file.getFileName().toString();
                                    try(var input=jar.getInputStream(jar.getJarEntry(name+".class"))) {
                                        OptionalLinkage.check(archive,model,input.readAllBytes(),abi,dormant);
                                    }
                                    if (!OptionalLinkage.transformed(archive,name) &&
                                            (boolean)domain().getClass().getMethod("alreadyDefined",String.class).invoke(domain(),name.replace('/','.')))
                                        throw new IOException("Optional ABI guard required after early definition: "+name);
                                    System.out.println("[Unity] Optional ABI guard "+archive+" "+name+" — "+first.getMessage());
                                }
                            } catch (IOException missing) {
                                unsupported
                                    .computeIfAbsent(file.getFileName().toString(),
                                                     key -> new LinkedHashMap<>())
                                    .putIfAbsent(missing.getMessage(), model.thisClass().asInternalName());
                            }
                        }
                    if(plain){
                        var alias=(String[])domain().getClass().getMethod("generatedLibrary",Path.class).invoke(domain(),file);
                        if(alias!=null){
                            var entry=new Entry(alias[0],alias[1],List.of(),Entry.Kind.FABRIC,file,List.of());
                            if(!seen.add(alias[0]) || byId.putIfAbsent(alias[0],entry)!=null)throw new IOException("Duplicate generated library "+alias[0]);
                        }
                        continue;
                    }
                    var entries = new ArrayList<Entry>();
                    if (f) {
                        var e = FabricAdapter.read(jar, file, side, dataPack);
                        if (e != null)
                            entries.add(e);
                    } else {
                        // GameLoader processed the selected Forge script declarations before defining target classes.
                        var metas = FmlDescriptor.mods(jar, side, n);
                        var ids = metas.stream()
                                      .map(FmlDescriptor.Meta::id)
                                      .collect(java.util.stream.Collectors.toSet());
                        String annotation =
                            n ? "Lnet/neoforged/fml/common/Mod;" : "Lnet/minecraftforge/fml/common/Mod;";
                        for (var model : annotated)
                            for (var a : model.findAttribute(Attributes.runtimeVisibleAnnotations())
                                             .orElseThrow()
                                             .annotations()) {
                                if (a.className().equalsString(annotation) &&
                                    a.elements().stream().noneMatch(el
                                                                    -> el.name().equalsString("value") &&
                                                                           el.value() instanceof
                                                                               AnnotationValue.OfString v &&
                                                                           ids.contains(v.stringValue())))
                                    throw new IOException("Annotation refers to undeclared mod in " +
                                                          model.thisClass().asInternalName());
                            }
                        for (var meta : metas) {
                            metadata.put(meta.id(), meta);
                            if (n) {
                                var language=FmlDescriptor.language(jar);
                                if(!language.name().equals("javafml")){
                                    session.languages.put(meta.id(),language);
                                    entries.add(new Entry(meta.id(),meta.version(),List.of(),Entry.Kind.NEOFORGE,file,meta.dependencies()));
                                    continue;
                                }
                            }
                            if (n) session.neoSubscribers.put(meta.id(),
                                NeoAdapter.subscribers(annotated, inactive, meta.id(), metas.size() == 1));
                            entries.add(
                                n ? NeoAdapter.read(file, side, annotated, meta,metas.size()==1)
                                  : ForgeCommands.read(file, side, annotated, meta, metas.size() == 1));
                        }
                    }
                    for (var e : entries) {
                        if (!e.id().matches("[a-z][a-z0-9_-]{1,63}") || !seen.add(e.id()))
                            throw new IOException("Duplicate or invalid mod ID " + e.id());
                        byId.put(e.id(), e);
                    }
                } catch (IOException | RuntimeException ex) {
                    throw new IOException(file.getFileName() + ": " + ex.getMessage(), ex);
                }
            }
            if (!unsupported.isEmpty()) {
                var failures =
                    new StringBuilder("Unsupported platform types or members before initialization");
                unsupported.forEach((archive, issues) -> {
                    failures.append("\n")
                        .append(archive)
                        .append(" (")
                        .append(issues.size())
                        .append(" distinct first errors across classes)");
                    issues.forEach(
                        (reason,
                         owner) -> failures.append("\n  ").append(reason).append(" in ").append(owner));
                });
                throw new IOException(failures.toString());
            }
            for (var entry : byId.values()) seen.add(switch (entry.kind()) {
                case FORGE -> "forge"; case NEOFORGE -> "neoforge"; case FABRIC -> "fabricloader";
            });
            OptionalLinkage.finishPreflight();
            session.ids = Set.copyOf(seen);
            session.ordered = order(byId);
            session.hasForgeMods = session.ordered.stream().anyMatch(entry -> entry.kind()==Entry.Kind.FORGE);
            session.hasNeoMods = session.ordered.stream().anyMatch(entry -> entry.kind()==Entry.Kind.NEOFORGE);
            session.javaLanguage=new JavaLanguage(byId,domain());
            for (var e : session.ordered) {
                Content.version(e.id(), e.version());
                var forgeContext=new FMLJavaModLoadingContext(BusGroup.create(e.id()));
                session.forgeById.put(e.id(),forgeContext);
                var sourceInfo=metadata.get(e.id());
                if(sourceInfo!=null)net.minecraftforge.fml.ModList.document(e.id(),FmlDescriptor.document(jars.get(e.file()),e.kind()==Entry.Kind.NEOFORGE));
                if(sourceInfo!=null)net.minecraftforge.fml.ModList.config(e.id(),FmlDescriptor.modConfiguration(jars.get(e.file()),e.kind()==Entry.Kind.NEOFORGE,e.id()));
                net.minecraftforge.fml.ModList.register(e.id(),sourceInfo==null?e.id():sourceInfo.title(),sourceInfo==null?"":sourceInfo.description(),e.version(),e.file(),forgeContext.getActiveContainer(),sourceInfo==null?"":FmlDescriptor.license(jars.get(e.file()),e.kind()==Entry.Kind.NEOFORGE),
                        sourceInfo==null?null:FmlDescriptor.issueTracker(jars.get(e.file()),e.kind()==Entry.Kind.NEOFORGE));
                var jar = jars.get(e.file());
                if (e.kind() == Entry.Kind.NEOFORGE && !session.languages.containsKey(e.id())) {
                    var fileInfo=net.neoforged.fml.loading.LoadingModList.get().getModFileById(e.id());
                    var info=fileInfo.getMods().stream().filter(m->m.getModId().equals(e.id())).findFirst().orElseThrow();
                    var container=session.javaLanguage.container(info);
                    session.neoContainers.put(e.id(),container);
                }
                boolean clientOnly=e.kind()==Entry.Kind.FORGE && FmlDescriptor.clientSideOnly(jar);
                if(clientOnly)Content.localResources(e.id());
                var fabric = NestedArchives.json(jar, "fabric.mod.json");
                // Full Fabric Resource Loader mounts every non-builtin container exposed by LoaderView.
                if(LoaderView.upstream())Content.upstreamPack(e.file());
                if (fabric != null && fabric.has("environment") &&
                    !Set.of("","*").contains(fabric.get("environment").getAsString()))
                    Content.localResources(e.id());
                boolean assetOnly=jar.versionedStream().noneMatch(x->!x.isDirectory() && x.getName().startsWith("data/"));
                if (assetOnly && e.kind()==Entry.Kind.FABRIC && fabric!=null && fabric.has("entrypoints")) {
                    var points=fabric.getAsJsonObject("entrypoints");
                    if(points.has("client") && !points.getAsJsonArray("client").isEmpty() &&
                       List.of("main","server","preLaunch").stream().noneMatch(key->points.has(key) && !points.getAsJsonArray(key).isEmpty()))
                        Content.localResources(e.id());
                }
                if(assetOnly && e.kind()==Entry.Kind.NEOFORGE && clientMixinsOnly(jar,FmlDescriptor.mixinConfigs(jar)))
                    Content.localResources(e.id());
                if(assetOnly && e.kind()==Entry.Kind.FORGE && FmlDescriptor.clientDependencies(jar,e.id()))
                    Content.localResources(e.id());
                if(e.kind()==Entry.Kind.FORGE && assetOnly){
                    session.presentationCandidates.add(e.id());
                    Object policy=net.minecraftforge.fml.ModList.configValue(e.id(),"displayTest").orElse("");
                    if("IGNORE_ALL_VERSION".equals(policy) || "IGNORE_SERVER_VERSION".equals(policy) || clientMixinsOnly(jar))Content.localResources(e.id());
                }
                if (fabric != null && UniversalData.matches(jar)) {
                    Content.dataArchive(e.id(), e.file(), UniversalData.hasAssets(jar),
                                        UniversalData.hasData(jar));
                    continue;
                }
                // The data namespace belongs to the registry or pack author, and may differ from the mod ID.
                boolean hasAssets = assetOnly && jar.versionedStream().anyMatch(member ->
                    !member.isDirectory() && member.getName().startsWith("assets/"));
                // A client texture override can target any namespace, including vanilla. Registering
                // synchronized content later promotes the pack to a required owner via Content.include.
                if (hasAssets && jar.versionedStream().noneMatch(member ->
                        !member.isDirectory() && member.getName().startsWith("assets/" + e.id() + "/")))
                    Content.localResources(e.id());
                Content.source(e.id(), e.file(), !assetOnly || hasAssets);
            }
            net.minecraftforge.fml.loading.FMLPaths.setup(game);
            Content.dependencies(
                (Map<Path, String>)domain().getClass().getMethod("dependencyStamps").invoke(domain()));
            if(!session.languages.isEmpty()) {
                var layer=(ModuleLayer)domain().getClass().getMethod("modLanguageLayer").invoke(domain());
                LanguageServices.load(session.languages,session.ordered,session.neoContainers,session.languageProviders,layer,domain());
            }
            net.neoforged.fml.ModList.bind(session.neoContainers);
            net.neoforged.fml.loading.FMLPaths.bind(game);
            net.neoforged.fml.config.ModConfigs.bind(game, session.client);
            LoaderView.INSTANCE.bind(game, session.client, session.ordered);
            for(var pre:LoaderView.INSTANCE.getEntrypointContainers("preLaunch",net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint.class))
                pre.getEntrypoint().onPreLaunch();
            Events.REGISTRY.listen(registry->{for(var context:session.forgeContexts)net.minecraftforge.registries.RegisterEvent.fire(context,registry);});
            mc.unity.adapter.forge.SpawnHooks.install();
            Events.CONVERTED.listen(e->{
                net.minecraftforge.event.ForgeEventFactory.onLivingConvert(e.original(),e.outcome());
                net.neoforged.neoforge.event.EventHooks.onLivingConvert(e.original(),e.outcome());
            });
            Events.CHUNK_UNLOAD.listen(mc.unity.adapter.neoforge.CapabilityChanges::unloaded);
            Events.LEVEL_UNLOAD.listen(mc.unity.adapter.forge.PlainItemTransactions::unloaded);
            Events.SERVER_TICK_POST.listen((server,budget)->{
                if(server.getTickCount()%20==0)mc.unity.adapter.neoforge.CapabilityChanges.clean(server);
            });
            Events.PLAY_REGISTRATION.listen(v -> {
                mc.unity.adapter.neoforge.RecipeSync.install();
                net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent.fire(session.forgeContexts);net.minecraftforge.fml.ModLoadingStage.COMMON_SETUP.getDeferredWorkQueue().runTasks();
                session.dispatchNeo(net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent::new);
                if (!session.client){
                    session.dispatchNeo(net.neoforged.fml.event.lifecycle.FMLDedicatedServerSetupEvent::new);
                    net.minecraftforge.fml.event.lifecycle.FMLDedicatedServerSetupEvent.fire(session.forgeContexts);net.minecraftforge.fml.ModLoadingStage.SIDED_SETUP.getDeferredWorkQueue().runTasks();
                    net.minecraftforge.fml.event.lifecycle.InterModEnqueueEvent.fire(session.forgeContexts);net.minecraftforge.fml.ModLoadingStage.ENQUEUE_IMC.getDeferredWorkQueue().runTasks();
                    net.minecraftforge.fml.event.lifecycle.InterModProcessEvent.fire(session.forgeContexts);net.minecraftforge.fml.ModLoadingStage.PROCESS_IMC.getDeferredWorkQueue().runTasks();
                    net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent.fire(session.forgeContexts);
                    net.minecraftforge.fml.ModLoadingStage.COMPLETE.getDeferredWorkQueue().runTasks();
                    session.dispatchNeo(net.neoforged.fml.event.lifecycle.InterModEnqueueEvent::new);
                    session.dispatchNeo(net.neoforged.fml.event.lifecycle.InterModProcessEvent::new);
                    session.dispatchNeo(net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent::new);
                }
            });
            if(session.client)Events.CLIENT_SETUP.listen(v->{
                session.clientSetup();
                net.minecraftforge.fml.event.lifecycle.InterModEnqueueEvent.fire(session.forgeContexts);
                net.minecraftforge.fml.ModLoadingStage.ENQUEUE_IMC.getDeferredWorkQueue().runTasks();
                session.dispatchNeo(net.neoforged.fml.event.lifecycle.InterModEnqueueEvent::new);
                net.minecraftforge.fml.event.lifecycle.InterModProcessEvent.fire(session.forgeContexts);
                net.minecraftforge.fml.ModLoadingStage.PROCESS_IMC.getDeferredWorkQueue().runTasks();
                session.dispatchNeo(net.neoforged.fml.event.lifecycle.InterModProcessEvent::new);
                net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent.fire(session.forgeContexts);
                net.minecraftforge.fml.ModLoadingStage.COMPLETE.getDeferredWorkQueue().runTasks();
                session.dispatchNeo(net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent::new);
            });
            mc.unity.core.EntityAttributes.MODIFICATION.listen(values->{mc.unity.adapter.neoforge.ContentEvents.attributes(values);mc.unity.adapter.neoforge.ContentEvents.components();});
            mc.unity.core.EntityAttributes.REGISTRATION.listen(values -> {
                for (var mod : session.neoContainers.values())
                    mod.unityPost(
                        new net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent());
                var spawnBus = net.minecraftforge.event.entity.SpawnPlacementRegisterEvent.BUS;
                if (spawnBus.hasListeners())
                    SpawnRules
                        .<net.minecraftforge.event.entity.SpawnPlacementRegisterEvent.MergedSpawnPredicate<
                            ?>>edit(net.minecraftforge.event.entity.SpawnPlacementRegisterEvent
                                        .MergedSpawnPredicate::new,
                                    rows
                                    -> spawnBus.post(
                                        new net.minecraftforge.event.entity.SpawnPlacementRegisterEvent(
                                            rows)));
                if (!session.neoContainers.isEmpty())
                    SpawnRules
                        .<net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent
                              .MergedSpawnPredicate<?>>edit(net.neoforged.neoforge.event.entity
                                                                .RegisterSpawnPlacementsEvent
                                                                .MergedSpawnPredicate::new,
                                                            rows -> {
                                                                var event =
                                                                    new net.neoforged.neoforge.event.entity
                                                                        .RegisterSpawnPlacementsEvent(rows);
                                                                for (var mod : session.neoContainers.values())
                                                                    mod.unityPost(event);
                                                            });
                var forgeEvent = new net.minecraftforge.event.entity.EntityAttributeCreationEvent(values);
                net.minecraftforge.event.entity.EntityAttributeCreationEvent.BUS.post(forgeEvent);
                for (var mod : session.neoContainers.values())
                    mod.unityPost(
                        new net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent(values));
            });
            if (!LoaderView.upstream())
                FabricGameEvents.wire();
            ForgeCommands.wire(side);
            mc.unity.adapter.neoforge.Gameplay52.install();
            Events.INIT.listen(ignored -> {
                try {
                    if(LoaderView.upstream())mc.unity.adapter.fabric.LoaderView.installRegistryMirror();
                    net.neoforged.neoforge.registries.NeoForgeRegistries.initialize();
                    mc.unity.adapter.neoforge.NeoBiomes.install();
                    LootModifiers.install();
                    session.initialize();
                    net.minecraftforge.fml.event.lifecycle.FMLConstructModEvent.fire(session.forgeContexts);
                    net.minecraftforge.common.capabilities.CapabilityManager.injectCapabilities();
                    net.minecraftforge.registries.NewRegistryEvent.fire();
                    for(var mod:session.neoContainers.values()){
                        var event=new net.neoforged.neoforge.registries.NewRegistryEvent();
                        mod.unityPost(event);
                        if(event.unityCommit())Content.include(mod.getModId());
                    }
                    session.registerWorldContent();
                } catch (ReflectiveOperationException | IOException e) {
                    throw new IllegalStateException("Platform initialization failed: "+e.getMessage(), e);
                }
            });
            Content.own(session);
            return session;
        } catch (Exception | LinkageError e) {
            mc.unity.bootstrap.ModDiagnostics.failure(game, "检查模组与依赖", e, Map.of());
            try {
                session.close();
            } catch (Exception x) {
                e.addSuppressed(x);
            }
            throw e;
        }
    }
    static List<Entry> order(Map<String, Entry> mods) throws IOException {
        var providers=new LinkedHashMap<>(mods);
        for (var entry: mods.values()) for(String alias:entry.provides()) {
            var prior=providers.putIfAbsent(alias,entry);
            if(prior!=null && prior!=entry) throw new IOException("Conflicting providers for "+alias+": "+prior.file()+" and "+entry.file());
        }
        var frameworks=new HashMap<String,String>();
        for(var entry:mods.values())switch(entry.kind()) {
            case FABRIC -> frameworks.put("fabricloader",FabricAdapter.fixed("fabricloader"));
            case FORGE -> frameworks.put("forge","65.1.5");
            case NEOFORGE -> frameworks.put("neoforge","26.2.0.93");
        }
        var edges = new TreeMap<String, Set<String>>();
        mods.keySet().forEach(k -> edges.put(k, new TreeSet<>()));
        for (var mod : mods.values())
            for (var d : mod.deps()) {
                var required = providers.get(d.id());
                if (required == null && frameworks.containsKey(d.id())) {
                    if(mod.kind()==Entry.Kind.FABRIC)FabricAdapter.validate(mod.id(),d,frameworks.get(d.id()));
                    else d.validate(mod.id(),frameworks.get(d.id()));
                    continue;
                }
                if (required == null) {
                    if (d.required())
                        throw new IOException("Missing " + mod.kind() + " dependency " + d.id() + " for " +
                                              mod.id());
                    continue;
                }
                if (mod.kind() == Entry.Kind.FABRIC)
                    FabricAdapter.validate(mod.id(),d,required.version());
                else
                    d.validate(mod.id(),required.version());
                if (d.negative()) continue;
                // Fabric depends is a version requirement, not an entrypoint ordering promise.
                if(mod.kind()==Entry.Kind.FABRIC && required.kind()==Entry.Kind.FABRIC)continue;
                switch (d.ordering()) {
                case "BEFORE" -> edges.get(required.id()).add(mod.id());
                case "AFTER" -> edges.get(mod.id()).add(required.id());
                case "NONE" -> {
                    if (d.required())
                        edges.get(mod.id()).add(required.id());
                }
                default -> throw new IOException("Invalid dependency ordering " + d.ordering());
                }
            }
        var order = new ArrayList<Entry>();
        while (!edges.isEmpty()) {
            String ready = edges.entrySet()
                               .stream()
                               .filter(e -> e.getValue().isEmpty())
                               .map(Map.Entry::getKey)
                               .findFirst()
                               .orElseThrow(() -> new IOException("Platform dependency cycle " + edges));
            edges.remove(ready);
            edges.values().forEach(set -> set.remove(ready));
            order.add(mods.get(ready));
        }
        return List.copyOf(order);
    }
    private final List<net.minecraftforge.fml.ModLoadingContext> forgeContexts=new ArrayList<>();
    private static boolean clientMixinsOnly(JarFile jar)throws IOException{
        var manifest=jar.getManifest();
        String configs=manifest==null?null:manifest.getMainAttributes().getValue("MixinConfigs");
        if(configs==null || configs.isBlank())return false;
        return clientMixinsOnly(jar,Arrays.asList(configs.split(",")));
    }
    private static boolean clientMixinsOnly(JarFile jar,List<String> configs)throws IOException{
        boolean hasClient=false;
        for(String name:configs){
            var entry=jar.getJarEntry(name.strip());
            if(entry==null)return false;
            try(var reader=new InputStreamReader(jar.getInputStream(entry),java.nio.charset.StandardCharsets.UTF_8)){
                var config=com.google.gson.JsonParser.parseReader(reader).getAsJsonObject();
                if(config.has("plugin"))return false;
                for(String key:List.of("mixins","server"))if(config.has(key) && !config.getAsJsonArray(key).isEmpty())return false;
                hasClient |= config.has("client") && !config.getAsJsonArray("client").isEmpty();
            }
        }
        return hasClient;
    }
    public void initialize() throws ReflectiveOperationException, IOException {
        for (var e : ordered) {
            try {
            if(e.kind()==Entry.Kind.FABRIC){
                int before=Content.registrySize();
                for(var point:LoaderView.INSTANCE.entriesFor(e.id(),"main",net.fabricmc.api.ModInitializer.class))point.getEntrypoint().onInitialize();
                if(before!=Content.registrySize())Content.include(e.id());
                continue;
            }
            int registrationsBefore=Content.registrySize();
            if(e.kind()==Entry.Kind.NEOFORGE){
                var container=neoContainers.get(e.id());
                var previous=net.neoforged.fml.ModLoadingContext.enter(container);
                try { container.unityConstructMod(); } finally { net.neoforged.fml.ModLoadingContext.enter(previous); }
                if(Content.registrySize()!=registrationsBefore)Content.include(e.id());
                continue;
            }
            for (String entry : e.classes()) {
                Class<?> type = Class.forName(entry.split("::", 2)[0], false, domain());
                if (type.getClassLoader() != domain() ||
                    !Files.isSameFile(
                        e.file(),
                        Path.of(java.net.URI.create(
                            type.getProtectionDomain().getCodeSource().getLocation().toExternalForm()))))
                    throw new IOException("Foreign entrypoint " + entry);
                switch (e.kind()) {
                case FORGE -> {
                    var context=forgeById.get(e.id());
                    var bus=context.getModBusGroup();
                    forgeContexts.add(context);
                    var previous = net.minecraftforge.fml.ModLoadingContext.enter(context);
                    try {
                        Constructor<?> constructor;
                        try {
                            constructor = type.getConstructor(FMLJavaModLoadingContext.class);
                        } catch (NoSuchMethodException absent) {
                            constructor = type.getConstructor();
                        }
                        Object instance = constructor.newInstance(
                            constructor.getParameterCount() == 0 ? new Object[0] : new Object[] {context});
                        net.minecraftforge.fml.ModList.bindInstance(instance, context.getActiveContainer());
                        ForgeCommands.subscribe(e.id(), domain(), bus);
                    } finally {
                        net.minecraftforge.fml.ModLoadingContext.enter(previous);
                    }
                    if(Content.registrySize()!=registrationsBefore)Content.include(e.id());
                    if(presentationCandidates.contains(e.id())){
                        var display=context.getActiveContainer().getCustomExtension(net.minecraftforge.fml.IExtensionPoint.DisplayTest.class);
                        if(display.isPresent() && display.get().remoteVersionTest().test("ABSENT",true))Content.localResources(e.id());
                    }
                }
                }
            }
            }catch(ReflectiveOperationException | IOException | RuntimeException | LinkageError failure){
                throw new IOException("Initializing "+e.kind()+" mod "+e.id()+" from "+e.file().getFileName(),failure);
            }
        }
        for (var entry : ordered) {
            var container = neoContainers.get(entry.id());
            if (container == null) continue;
            var previous = net.neoforged.fml.ModLoadingContext.enter(container);
            try {
                for (var name : neoSubscribers.getOrDefault(entry.id(), List.of())) {
                    var listener = Class.forName(name, true, domain());
                    ((NeoBus) container.getEventBus()).register(listener, true);
                    ((NeoBus) net.neoforged.neoforge.common.NeoForge.EVENT_BUS).register(listener, true);
                }
            } finally { net.neoforged.fml.ModLoadingContext.enter(previous); }
        }
    }
    private void registerWorldContent() throws ReflectiveOperationException, IOException {
        net.neoforged.neoforge.registries.NeoForgeRegistries.unityModify();
        net.minecraftforge.registries.DataPackRegistryEvent.NewRegistry.fire();
        for (var container : neoContainers.values()) {
            var previous = net.neoforged.fml.ModLoadingContext.enter(container);
            try {
                container.unityPost(
                    new net.neoforged.neoforge.registries.DataPackRegistryEvent.NewRegistry());
                container.unityPost(
                    new net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent());
            } finally {
                net.neoforged.fml.ModLoadingContext.enter(previous);
            }
        }
        if (ids.contains("fabric-biome-api-v1"))
            Class.forName("mc.unity.adapter.ecology.BiomeRules", true, domain())
                .getMethod("install")
                .invoke(null);
        if (ids.contains("fabric-transfer-api-v1")) {
            Class.forName("mc.unity.adapter.transfer.FabricInventory", true, domain())
                .getMethod("install")
                .invoke(null);
        }
        DataMaps.start();
        net.neoforged.fml.config.ModConfigs.loadCommon();
        if (client) {
            Events.CLIENT_BEFORE_OPTIONS.listen(unused -> {
                try {
                    initializeSided();
                } catch (ReflectiveOperationException | IOException e) {
                    throw new IllegalStateException("Fabric client initialization failed", e);
                }
            });
        } else
            initializeSided();
    }
    private void clientSetup(){
        var forge=new HashMap<String,net.minecraftforge.fml.ModLoadingContext>();
        for(var context:forgeContexts)forge.put(context.getActiveContainer().getModId(),context);
        var tasks=new ArrayDeque<Runnable>();
        for(var entry:ordered){
            var context=forge.get(entry.id());
            if(context!=null){
                var old=net.minecraftforge.fml.ModLoadingContext.enter(context);
                try{
                    net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent.fire(context.getActiveContainer().getModBusGroup(),task->tasks.add(()->{
                        var previous=net.minecraftforge.fml.ModLoadingContext.enter(context);
                        try{task.run();}finally{net.minecraftforge.fml.ModLoadingContext.enter(previous);}
                    }));
                }finally{net.minecraftforge.fml.ModLoadingContext.enter(old);}
            }
            var owner=neoContainers.get(entry.id());
            if(owner!=null){
                var old=net.neoforged.fml.ModLoadingContext.enter(owner);
                try{
                    owner.unityPost(new net.neoforged.fml.event.lifecycle.FMLClientSetupEvent(owner,task->tasks.add(()->{
                        var previous=net.neoforged.fml.ModLoadingContext.enter(owner);
                        try{task.run();}finally{net.neoforged.fml.ModLoadingContext.enter(previous);}
                    })));
                }finally{net.neoforged.fml.ModLoadingContext.enter(old);}
            }
        }
        net.minecraftforge.fml.ModLoadingStage.SIDED_SETUP.getDeferredWorkQueue().runTasks();
        while(!tasks.isEmpty())tasks.remove().run();
    }
    private void dispatchNeo(
        java.util.function.BiFunction<net.neoforged.fml.ModContainer, java.util.concurrent.Executor,
                                      net.neoforged.fml.event.lifecycle.ParallelDispatchEvent> phase) {
        var work = new ArrayDeque<Runnable>();
        for (var entry : ordered) {
            var owner = neoContainers.get(entry.id());
            if (owner == null)continue;
            var previous=net.neoforged.fml.ModLoadingContext.enter(owner);
            try {
                owner.unityPost(phase.apply(owner, task -> work.add(() -> {
                    var outer=net.neoforged.fml.ModLoadingContext.enter(owner);
                    try{task.run();}finally{net.neoforged.fml.ModLoadingContext.enter(outer);}
                })));
            } finally {net.neoforged.fml.ModLoadingContext.enter(previous);}
        }
        while (!work.isEmpty())
            work.remove().run();
    }
    private void initializeSided() throws ReflectiveOperationException, IOException {
        for(var e:ordered){
            if(e.kind()!=Entry.Kind.FABRIC || e.sideClasses().isEmpty())continue;
            int before=Content.registrySize();
            try {
                if (client) {
                    for (var point : LoaderView.INSTANCE.entriesFor(e.id(), "client", net.fabricmc.api.ClientModInitializer.class))
                        point.getEntrypoint().onInitializeClient();
                } else {
                    for (var point : LoaderView.INSTANCE.entriesFor(e.id(), "server", net.fabricmc.api.DedicatedServerModInitializer.class))
                        point.getEntrypoint().onInitializeServer();
                }
            } catch (RuntimeException | LinkageError failure) {
                throw new IOException("Initializing Fabric " + (client ? "client" : "server") + " entrypoint for "
                    + e.id() + " from " + e.file().getFileName(), failure);
            }
            if(before!=Content.registrySize())Content.include(e.id());
        }
    }
    public void close() throws IOException {
        List<java.io.Closeable> owned;
        synchronized(resources){
            if(closed)return;
            closed=true;owned=List.copyOf(resources);resources.clear();
        }
        mc.unity.adapter.forge.AttachedCapabilities.clear();
        mc.unity.adapter.neoforge.ConditionalData.clear();mc.unity.core.AuxiliaryLights.clear();
        mc.unity.adapter.fabric.LightEvent.clearAll();
        mc.unity.adapter.fabric.LightRecipes.clear();net.neoforged.neoforge.server.permission.PermissionAPI.unityClose();mc.unity.adapter.forge.SpawnHooks.clear();mc.unity.adapter.neoforge.RecipeSync.clear();mc.unity.adapter.neoforge.CapabilityChanges.clear();mc.unity.adapter.forge.PlainItemTransactions.clear();net.neoforged.fml.InterModComms.clear();net.minecraftforge.fml.InterModComms.clear();net.minecraftforge.fml.event.lifecycle.InterModEnqueueEvent.clear();net.minecraftforge.fml.event.lifecycle.InterModProcessEvent.clear();((mc.unity.adapter.forge.CommandBus<?>)net.minecraftforge.event.AddPackFindersEvent.BUS).clear();((mc.unity.adapter.forge.CommandBus<?>)net.minecraftforge.event.TagsUpdatedEvent.BUS).clear();net.minecraftforge.fml.ModLoadingStage.clearQueues();net.minecraftforge.registries.RegisterEvent.clear();forgeContexts.clear();forgeById.clear();net.minecraftforge.fml.ModList.clear();net.minecraftforge.common.capabilities.CapabilityManager.clear();
        try {
            for(var resource:owned)try{resource.close();}catch(IOException|RuntimeException failure){
                com.mojang.logging.LogUtils.getLogger().warn("Closing resources owned by mod session",failure);
            }
            try {
                try {
                    net.neoforged.fml.config.ModConfigs.close();
                } finally {
                    net.minecraftforge.fml.event.config.ModConfigEvent.Buses.clear();
                    net.neoforged.neoforge.capabilities.BlockCapability.resetProviders();
                    net.neoforged.neoforge.capabilities.ItemCapability.resetProviders();
                    net.neoforged.neoforge.capabilities.EntityCapability.resetProviders();
                    net.neoforged.neoforge.network.registration.PayloadRegistrar.clearClients();
                    SidedFluids.bind(null);
                    SidedItems.bind(null);
                    DataMaps.close();
                    mc.unity.adapter.neoforge.ContentEvents.clear();mc.unity.adapter.neoforge.RegistryCallbacks.clear();
                    net.neoforged.fml.ModList.clear();
                    OptionalLinkage.clear();
                    neoContainers.clear();languages.clear();languageProviders.clear();javaLanguage=null;
                    net.neoforged.fml.loading.FMLPaths.bind(null);
                    LoaderView.INSTANCE.close();
                }
            } finally {
                SessionEvent.clear();
                ForgeCommands.clear();
                mc.unity.adapter.neoforge.MenuData.close();
                net.neoforged.neoforge.attachment.AttachmentWire.close();
                NeoBus.clear();
            }
        } finally {
            active = null;
            Content.reset();
            try {
                domain().getClass().getMethod("releaseMods").invoke(domain());
            } catch (ReflectiveOperationException e) {
                throw new IOException(e);
            }
        }
    }
}
