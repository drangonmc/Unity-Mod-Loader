package mc.unity.bootstrap;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.CodeSigner;
import java.security.CodeSource;
import java.util.*;
import java.util.function.BiFunction;
import java.util.jar.*;

/** Owns game class definition. Transformations apply only to pinned vanilla classes in this loader. */
public final class GameLoader extends URLClassLoader {
    static {
        registerAsParallelCapable();
    }
    private final Object packageLock = new Object();
    private final JarFile vanilla;
    private final URL origin;
    private volatile Map<String, byte[]> patches = Map.of();
    private Map<String,byte[]> initialPatches=Map.of();
    private boolean mixinStarted;
    private volatile boolean fullFabricApi;
    private volatile boolean physicalClient;
    private volatile BiFunction<String,byte[],byte[]> optionalGuard,processors;
    public boolean alreadyDefined(String name) {return findLoadedClass(name)!=null;}
    private volatile Map<Path,String> childLocations=Map.of();
    public Map<Path,String> childLocations(){return childLocations;}
    private volatile Map<Path, Path> containers = Map.of();
    public Path vanillaPath() {
        return Path.of(vanilla.getName());
    }
    public void bootstrapGraphics(String[] args) throws Exception {
        String typeName="net.neoforged.neoforgespi.earlywindow.GraphicsBootstrapper";
        Class<?> api=Class.forName(typeName,false,this);
        for(var provider:ServiceLoader.load(api,this).stream().toList()){
            Class<?> type=provider.type();
            var source=type.getProtectionDomain().getCodeSource();
            if(source==null || !neoMods.contains(Path.of(source.getLocation().toURI())))continue;
            api.getMethod("bootstrap",String[].class).invoke(provider.get(),(Object)args.clone());
        }
    }
    public Map<Path, Path> containers() {
        return containers;
    }
    public static Set<String> clientEntries(JarFile jar) throws IOException {
        var mf = jar.getManifest();
        if (mf == null)
            return Set.of();
        var value = mf.getMainAttributes().getValue("Fabric-Loom-Client-Only-Entries");
        return value == null ? Set.of() : new HashSet<>(Arrays.asList(value.split(";")));
    }
    public boolean fullFabricApi() {
        return fullFabricApi;
    }
    private final Set<Path> forgeMods = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final Set<Path> neoMods = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private volatile String[] gameArguments;

    public String[] gameArguments() { return gameArguments.clone(); }

    public Object clientInstance() throws ReflectiveOperationException {
        var client = findLoadedClass("net.minecraft.client.Minecraft");
        return client == null ? null : client.getMethod("getInstance").invoke(null);
    }

    GameLoader(URL[] urls, Path game) throws IOException {
        this(urls, game, new String[0]);
    }

    GameLoader(URL[] urls, Path game, String[] arguments) throws IOException {
        super("Unity Minecraft 26.2", urls, ClassLoader.getPlatformClassLoader());
        gameArguments = arguments.clone();
        if(urls.length==0)throw new IllegalArgumentException("Missing Unity bootstrap URL");
        origin = game.toUri().toURL();
        gameLibraries.addAll(Arrays.asList(urls));
        gameLibraries.remove(urls[0]);
        gameLibraries.remove(origin);
        vanilla = new JarFile(game.toFile(), true, JarFile.OPEN_READ, Runtime.version());
    }
    void install(Map<String, byte[]> classes) throws ClassNotFoundException {
        if (!patches.isEmpty())
            throw new IllegalStateException("Game hooks already installed");
        initialPatches = patches = Map.copyOf(classes);
    }
    private final Map<Path, JarFile> mods = new LinkedHashMap<>();
    private volatile Map<String, List<JarFile>> resources = Map.of();
    private final Map<URL, JarFile> libraries = new HashMap<>();
    private final Set<URL> gameLibraries = new HashSet<>();
    private volatile BiFunction<String, byte[], byte[]> mixin;
    private final Map<String, String> mixinOwners = new java.util.concurrent.ConcurrentHashMap<>();
    private volatile Path mounted;
    private AutoCloseable nested;
    private volatile Map<Path,String[]> generatedLibraries=Map.of();
    public String[] generatedLibrary(Path path){var ids=generatedLibraries.get(path);return ids==null?null:ids.clone();}
    private volatile Set<Path> plainLibraries = Set.of();
    private volatile Map<Path, String> dependencyStamps = Map.of();
    public boolean plainLibrary(Path path) {
        return plainLibraries.contains(path);
    }
    public Map<Path, String> dependencyStamps() {
        return dependencyStamps;
    }
    private static final Set<String> trustedFabricModules = trustedModules();
    private static Set<String> trustedModules() {
        try (var in = GameLoader.class.getResourceAsStream("/META-INF/unity/platform-libraries.sha256")) {
            if (in == null)
                throw new IOException("Missing platform library lock");
            return Set.copyOf(
                new BufferedReader(new InputStreamReader(in, java.nio.charset.StandardCharsets.US_ASCII))
                    .lines()
                    .toList());
        } catch (IOException e) {
            throw new ExceptionInInitializerError(e);
        }
    }
    public static boolean reserved(String n) {
        if(n.startsWith("net/fabricmc/language/"))return false; // Language providers are distributed as mods. The Loader APIs live under loader/ and api/.
        return List
            .of("java/", "javax/", "jdk/", "mc/unity/", "net/minecraft/", "net/minecraftforge/",
                "net/neoforged/", "net/fabricmc/", "org/spongepowered/asm/", "org/objectweb/asm/")
            .stream()
            .anyMatch(n::startsWith);
    }
    private volatile LanguageLayer languageLayer;
    public ModuleLayer modLanguageLayer(){return languageLayer.layer;}
    @Override protected Class<?> findClass(String moduleName,String name){
        if(moduleName==null)return super.findClass(moduleName,name);
        var view=languageLayer;
        if(view==null)return null;
        var jar=view.modules.get(moduleName);
        if(jar==null || jar.getJarEntry(name.replace('.','/')+".class")==null)return null;
        try{var type=loadClass(name);return moduleName.equals(type.getModule().getName())?type:null;}
        catch(ClassNotFoundException ex){return null;}
    }
    @Override protected URL findResource(String moduleName,String name)throws IOException{
        if(moduleName==null)return super.findResource(moduleName,name);
        var view=languageLayer;
        var jar=view==null?null:view.modules.get(moduleName);
        return jar==null||jar.getJarEntry(name)==null?null:url(jar,name);
    }
    private volatile Path instanceDirectory;
    public Path instanceDirectory(){return Objects.requireNonNull(instanceDirectory,"Game directory not assigned");}
    void mixins(Path game, boolean client) throws Exception {
        archives(game, client);
    }
    public synchronized Map<Path, JarFile> archives(Path game, boolean client) throws Exception {
        game = game.toAbsolutePath().normalize();
        if(instanceDirectory==null)instanceDirectory=game;
        if (mounted != null) {
            if (!mounted.equals(game))
                throw new IOException("Loader already assigned to " + mounted);
            return Map.copyOf(mods);
        }
        mounted = game;physicalClient=client;
        var configs = new LinkedHashSet<String>();
        var clientApiOnly=new HashMap<String,JarFile>();
        var index = new HashMap<String, List<JarFile>>();
        try {
            var reader = Class.forName("mc.unity.adapter.common.MixinDeclarations", true, this)
                             .getMethod("read", JarFile.class, boolean.class);
            var resolver = Class.forName("mc.unity.adapter.common.NestedArchives", true, this);
            nested = (AutoCloseable)resolver.getMethod("resolve", Path.class, boolean.class)
                         .invoke(null, game.resolve("mods"), client);
            childLocations = (Map<Path,String>)resolver.getMethod("childLocations").invoke(nested);
            containers = (Map<Path, Path>)resolver.getMethod("containers").invoke(nested);
            generatedLibraries=(Map<Path,String[]>)resolver.getMethod("generatedLibraries").invoke(nested);
            plainLibraries = (Set<Path>)resolver.getMethod("plainLibraries").invoke(nested);
            dependencyStamps = (Map<Path, String>)resolver.getMethod("fingerprints").invoke(nested);
            {
                var selected = (List<Path>)resolver.getMethod("files").invoke(nested);
                var upstreamModules = (Set<Path>)resolver.getMethod("fabricProviders").invoke(nested);
                fullFabricApi = !upstreamModules.isEmpty();
                for (var file : selected) {
                    var jar = new JarFile(file.toFile(), true, JarFile.OPEN_READ, Runtime.version());
                    mods.put(file, jar);
                    if (jar.getJarEntry("fabric.mod.json") == null &&
                        jar.getJarEntry("META-INF/neoforge.mods.toml") != null)
                        neoMods.add(file);
                    if(jar.getEntry("META-INF/mods.toml")!=null && jar.getEntry("fabric.mod.json")==null && jar.getEntry("META-INF/neoforge.mods.toml")==null)forgeMods.add(file);
                    Boolean fabricModule = null;
                    @SuppressWarnings("unchecked") var list = (List<String>)reader.invoke(null, jar, client);
                    if (list == null) {
                        mods.remove(file);
                        neoMods.remove(file);
                        forgeMods.remove(file);
                        jar.close();
                        continue;
                    }
                    var omitted = client ? Set.<String>of() : clientEntries(jar);
                    if(upstreamModules.contains(file))for(var name:omitted){
                        if(name.startsWith("net/fabricmc/fabric/api/") && name.endsWith(".class"))clientApiOnly.put(name,jar);
                    }
                    for (var name : list) {
                        if (omitted.contains(name))
                            continue;
                        if (jar.getJarEntry(name) == null || !configs.add(name))
                            throw new IOException("Missing or duplicate Mixin configuration " + name +
                                                  " in " + file.getFileName() + ", previous " +
                                                  mixinOwners.get(name));
                        mixinOwners.put(name, file.getFileName().toString());
                    }
                    for (var entries = jar.versionedStream().iterator(); entries.hasNext();) {
                        var entry = entries.next();
                        String n = entry.getName();
                        if (entry.isDirectory() || omitted.contains(n) ||
                            n.startsWith("META-INF/versions/") || n.equals("module-info.class") ||
                            n.equals("META-INF/MANIFEST.MF"))
                            continue;
                        boolean fabricClass = n.endsWith(".class") && n.startsWith("net/fabricmc/fabric/");
                        if (fabricClass && fabricModule == null)
                            fabricModule =
                                jar.getEntry("fabric.mod.json") != null &&
                                (upstreamModules.contains(file) || trustedFabricModules.contains(VanillaBundle.hash(file)));
                        if(n.endsWith(".class")){
                            boolean trusted=fabricClass && Boolean.TRUE.equals(fabricModule);
                            if(reserved(n) && !trusted)throw new IOException("Reserved platform class "+n+" in "+file);
                            var earlier=index.get(n);
                            if(earlier!=null){
                                var first=earlier.getFirst();
                                try(var left=first.getInputStream(first.getJarEntry(n));var right=jar.getInputStream(entry)){
                                    if(java.util.Arrays.equals(left.readAllBytes(),right.readAllBytes()))continue;
                                }
                                if(first.getJarEntry("fabric.mod.json")!=null && jar.getJarEntry("fabric.mod.json")!=null && !reserved(n)){
                                    System.getLogger("mc.unity").log(System.Logger.Level.WARNING,"Duplicate Fabric class "+n+"; using "+first.getName()+" before "+file);
                                    continue;
                                }
                                throw new IOException("Conflicting class "+n+" in "+first.getName()+" and "+file);
                            }
                            var library=super.findResource(n);
                            if(library!=null && !(fullFabricApi && trusted && findLoadedClass(n.substring(0,n.length()-6).replace('/','.'))==null)){
                                try(var left=uncached(library);var right=jar.getInputStream(entry)){
                                    if(java.util.Arrays.equals(left.readAllBytes(),right.readAllBytes()))continue;
                                }
                                throw new IOException("Conflicting class "+n+" in "+library+" and "+file);
                            }
                        }
                        index.computeIfAbsent(n, k -> new ArrayList<>()).add(jar);
                    }
                }
            }
            for (String config : configs)
                if (index.getOrDefault(config, List.of()).size() != 1 || super.findResource(config) != null)
                    throw new IOException("Ambiguous config " + config);
            index.replaceAll((n, owners) -> List.copyOf(owners));
            resources = Map.copyOf(index);
            var targets=(Map<Path,String>)resolver.getMethod("languageModules").invoke(nested);
            languageLayer=LanguageLayer.create(this,targets,mods,resources);
            var transforms = Class.forName("mc.unity.adapter.common.AccessTransforms", true, this);
            var overlay = (Map<String, byte[]>)transforms
                              .getMethod("prepare", Collection.class, ClassLoader.class, boolean.class)
                              .invoke(null, mods.values(), this, client);
            if (!overlay.isEmpty()) {
                var updated = new HashMap<>(patches);
                for (var patch : overlay.entrySet()) {
                    if (findLoadedClass(patch.getKey().replace('/', '.')) != null)
                        throw new IOException("Access target already defined: " + patch.getKey());
                    updated.put(patch.getKey(), patch.getValue());
                }
                patches = Map.copyOf(updated);
                System.out.println("[Unity] Access transforms " + overlay.keySet());
            }
            var scripted = new HashMap<>(patches);
            Class.forName("mc.unity.adapter.forge.CoreModScripts",true,this).getMethod("prepare",Collection.class,boolean.class,Map.class,ClassLoader.class)
                .invoke(null,mods.values(),client,scripted,this);
            patches=Map.copyOf(scripted);
            java.util.function.Function<String,InputStream> oppositeSideBytes=path->{
                var jar=clientApiOnly.get(path);
                if(jar==null)return getResourceAsStream(path);
                try{return jar.getInputStream(jar.getJarEntry(path));}catch(IOException ex){throw new UncheckedIOException(ex);}
            };
            optionalGuard=(BiFunction<String,byte[],byte[]>)Class.forName("mc.unity.adapter.common.OptionalLinkage",true,this)
                .getMethod("transformer",Set.class,java.util.function.Function.class).invoke(null,Set.copyOf(clientApiOnly.keySet()),oppositeSideBytes);
            if(!fullFabricApi && mods.values().stream().anyMatch(jar->jar.getEntry("fabric.mod.json")!=null)) {
                configs.add("unity-resource-conditions.mixins.json");
                configs.add("unity-argument-types.mixins.json");
                configs.add("unity-light-recipes.mixins.json");
                configs.add("unity-light-transfer.mixins.json");
                configs.add("unity-light-interaction.mixins.json");
                configs.add("unity-light-event.mixins.json");
                configs.add("unity-light-serialization.mixins.json");
            }
            if(client && !mods.isEmpty())configs.add("unity-gui-health.mixins.json");
            if (client && !fullFabricApi && mods.values().stream().anyMatch(jar -> jar.getJarEntry("fabric.mod.json") != null)) {
                configs.add("unity-screens.client.mixins.json");
                configs.add("unity-hud.client.mixins.json");
                configs.add("unity-commands-help.mixins.json");
                configs.add("unity-commands-client.mixins.json");
            }
            if (!configs.isEmpty()) {
                var fabric = Class.forName("mc.unity.adapter.fabric.LoaderView", true, this);
                fabric.getMethod("bootstrap", Path.class, boolean.class, Collection.class)
                    .invoke(null, game, client, resolver.getMethod("metadata").invoke(nested));
                mixinStarted = true;
                var impl = Class.forName("mc.unity.mixin.UnityMixinService", true, this);
                @SuppressWarnings("unchecked")
                var transformer =
                    (BiFunction<String, byte[], byte[]>)impl.getMethod("start", List.class, boolean.class)
                        .invoke(null, List.copyOf(configs), client);
                mixin = transformer;
                System.out.println("[Unity] Mixin configurations " + configs);
            }
            if(neoMods.stream().map(mods::get).anyMatch(jar->
                    jar.getEntry("META-INF/services/net.neoforged.neoforgespi.transformation.ClassProcessor")!=null ||
                    jar.getEntry("META-INF/services/net.neoforged.neoforgespi.transformation.ClassProcessorProvider")!=null)){
                java.util.function.Function<String,byte[]> original=name->{
                    try{return rawMixinInput(name);}
                    catch(IOException failure){throw new java.io.UncheckedIOException(failure);}
                };
                java.util.function.Function<String,byte[]> prepared=name->beforeMixins(name,original.apply(name));
                processors=(BiFunction<String,byte[],byte[]>)Class.forName("mc.unity.adapter.neoforge.ProcessorServices",true,this)
                    .getMethod("install",Set.class,BiFunction.class,java.util.function.Function.class,java.util.function.Function.class)
                    .invoke(null,Set.copyOf(neoMods),mixin,original,prepared);
            }
            return Collections.unmodifiableMap(new LinkedHashMap<>(mods));
        } catch (Exception | LinkageError e) {
            ModDiagnostics.failure(game, mixinStarted ? "Mixin / 初始化" : "发现模组", e, mixinOwners);
            Throwable primary = e instanceof java.lang.reflect.InvocationTargetException invocation &&
                                        invocation.getCause() instanceof Exception
                                    ? invocation.getCause()
                                    : e;
            try {
                releaseMods();
            } catch (IOException close) {
                primary.addSuppressed(close);
            }
            if (primary instanceof Exception exception)
                throw exception;
            throw (LinkageError)primary;
        }
    }
    public synchronized void releaseMods() throws IOException {
        var handles = List.copyOf(mods.values());
        // A Mixin plugin can open Fabric root paths before Platforms owns the session.
        IOException metadataFailure = null;
        if (findLoadedClass("mc.unity.adapter.fabric.LoaderView") != null) {
            try {
                var view = findLoadedClass("mc.unity.adapter.fabric.LoaderView");
                ((AutoCloseable)view.getField("INSTANCE").get(null)).close();
            } catch (Exception e) {
                metadataFailure = new IOException("Closing early mod metadata", e);
            }
        }
        if(mixinStarted){
            mixinStarted=false;
            try {
                Class.forName("mc.unity.mixin.UnityMixinService",false,this).getMethod("finish").invoke(null);
            } catch(ReflectiveOperationException | LinkageError e) {
                var error=new IOException("Closing Mixin service",e);
                if(metadataFailure==null)metadataFailure=error;else metadataFailure.addSuppressed(error);
            }
        }
        mixin=null;processors=null;
        invalidMixinClasses.clear();
        patches=initialPatches;
        languageLayer=null;
        mods.clear();
        neoMods.clear();
        forgeMods.clear();
        resources = Map.of();
        mixinOwners.clear();
        mounted = null;
        fullFabricApi = false;
        childLocations=Map.of();containers = Map.of();
        var linkage=findLoadedClass("mc.unity.adapter.common.OptionalLinkage");
        if(linkage!=null){
            try{linkage.getMethod("clear").invoke(null);}
            catch(ReflectiveOperationException e){var ex=new IOException("Clearing optional ABI state",e);if(metadataFailure==null)metadataFailure=ex;else metadataFailure.addSuppressed(ex);}
        }
        optionalGuard = null;
        generatedLibraries=Map.of();plainLibraries = Set.of();
        dependencyStamps = Map.of();
        try (Closeable nestedArchives = this::closeNested; Closeable modFiles = () -> closeAll(handles)) {
            if (metadataFailure != null)
                throw metadataFailure;
        }
    }
    private void closeNested() throws IOException {
        if (nested == null)
            return;
        try {
            var archives=nested;
            nested=null;
            archives.close();
        } catch (Exception e) {
            throw new IOException("Closing nested archives", e);
        }
    }
    private void closeLibraries() throws IOException {
        try {
            synchronized(libraries) { closeAll(libraries.values()); }
        } finally {
            synchronized(libraries) { libraries.clear(); }
        }
    }
    private static void closeAll(Collection<JarFile> files) throws IOException {
        IOException failure = null;
        for (var f : files)
            try {
                f.close();
            } catch (IOException e) {
                if (failure == null)
                    failure = e;
                else
                    failure.addSuppressed(e);
            }
        if (failure != null)
            throw failure;
    }
    public static InputStream uncached(URL url) throws IOException {
        var connection=url.openConnection();
        connection.setUseCaches(false);
        return connection.getInputStream();
    }
    private URL url(JarFile jar, String name) throws IOException {
        java.net.URI uri;
        try {
            var entryPath = new java.net.URI(null, null, "/" + name, null).toASCIIString();
            uri = java.net.URI.create("unityjar:" + Path.of(jar.getName()).toUri().toASCIIString() + "!" +
                                      entryPath);
        } catch (java.net.URISyntaxException | IllegalArgumentException e) {
            throw new IOException("Invalid archive resource " + name, e);
        }
        return URL.of(uri, new URLStreamHandler() {
            protected URLConnection openConnection(URL u) {
                return new URLConnection(u) {
                    public void connect() {}
                    public InputStream getInputStream() throws IOException {
                        try {
                            var entry = jar.getJarEntry(name);
                            if (entry == null)
                                throw new FileNotFoundException(jar.getName() + "!/" + name);
                            return jar.getInputStream(entry);
                        } catch (IllegalStateException closed) {
                            throw new IOException("Archive closed: " + jar.getName() + "!/" + name, closed);
                        }
                    }
                };
            }
        });
    }
    public InputStream mixinFabricMetadata(String config) throws IOException {
        var owners=resources.get(config);
        if(owners==null || owners.size()!=1)return null;
        var jar=owners.getFirst();
        var entry=jar.getJarEntry("fabric.mod.json");
        return entry==null?null:jar.getInputStream(entry);
    }
    private static boolean processorService(String n){
        return n.equals("META-INF/services/net.neoforged.neoforgespi.transformation.ClassProcessor") ||
               n.equals("META-INF/services/net.neoforged.neoforgespi.transformation.ClassProcessorProvider");
    }
    private boolean privateService(String n) {
        if (n.equals("META-INF/services/net.neoforged.neoforgespi.language.IModLanguageLoader") ||
            n.equals("META-INF/services/net.neoforged.neoforgespi.earlywindow.GraphicsBootstrapper")) return false;
        return n.startsWith("META-INF/services/") &&
            reserved(n.substring("META-INF/services/".length()).replace('.', '/'));
    }
    @Override
    public URL findResource(String name) {
        if (fullFabricApi && name.startsWith("net/fabricmc/fabric/") && name.endsWith(".class")) {
            var owners = resources.get(name);
            if (owners != null)
                try {
                    return url(owners.getFirst(), name);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
        }
        var base = super.findResource(name);
        if (base != null || privateService(name))
            return base;
        var files = resources.get(name);
        if (files == null)
            return null;
        try {
            return url(files.getFirst(), name);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
    @Override
    public Enumeration<URL> findResources(String n) throws IOException {
        var list = Collections.list(super.findResources(n));
        if(processorService(n)){
            list.clear();
            for(var file:resources.getOrDefault(n,List.of()))
                if(neoMods.contains(Path.of(file.getName())))list.add(url(file,n));
        }else if (!privateService(n))
            for (var file : resources.getOrDefault(n, List.of()))
                list.add(url(file, n));
        return Collections.enumeration(list);
    }
    @Override
    public InputStream getResourceAsStream(String name) {
        if (name.endsWith(".class")) {
            var patch = patches.get(name.substring(0, name.length() - 6));
            if (patch != null)
                return new ByteArrayInputStream(patch);
        }
        // Nested mod archives use a managed unityjar URL. The URLClassLoader tracks
        // its own class path resources and releases their handles when close() runs.
        return super.getResourceAsStream(name);
    }
    private JarFile library(URL archive) throws Exception {
        synchronized (libraries) {
        var jar = libraries.get(archive);
        if (jar == null) {
            jar = new JarFile(Path.of(archive.toURI()).toFile(), true, JarFile.OPEN_READ, Runtime.version());
            libraries.put(archive, jar);
        }
        return jar;
        }
    }
    private final Set<String> invalidMixinClasses=java.util.concurrent.ConcurrentHashMap.newKeySet();
    public void invalidMixin(String name){invalidMixinClasses.add(name.replace('/','.'));}
    public byte[] sideView(String name,byte[] bytes){
        String key=name.replace('.','/');
        var owners=resources.get(key+".class");
        if(owners!=null && owners.getFirst().getJarEntry("fabric.mod.json")!=null)
            bytes=FabricSides.members(bytes,physicalClient,this);
            if (!physicalClient && (key.equals("net/minecraftforge/common/extensions/IForgeBlock") || key.equals("net/minecraftforge/common/extensions/IForgeBlockState"))){
                var cf=java.lang.classfile.ClassFile.of();
                bytes=cf.transformClass(cf.parse(bytes),(builder,element)->{
                    if (!(element instanceof java.lang.classfile.MethodModel method && method.methodName().equalsString("getAppearance") &&
                        method.methodType().stringValue().contains("Lnet/minecraft/client/renderer/block/BlockAndTintGetter;"))) builder.with(element);
                });
            }
        return bytes;
    }
    /** The Mixin metadata reader needs the untransformed bytes. Reuse only archives
     * owned by this domain. URLConnection's JVM-global JAR cache outlives a session. */
    public byte[] rawMixinInput(String name) throws IOException {
        String path=name.replace('.','/')+".class";
        var resource=getResource(path);
        if(resource==null)return null;
        var connection=resource.openConnection();
        connection.setUseCaches(false);
        if(connection instanceof JarURLConnection jar){
            URL url=jar.getJarFileURL();
            if(origin.equals(url) || gameLibraries.contains(url) || url.equals(getURLs()[0])){
                try {
                    var archive=origin.equals(url)?vanilla:library(url);
                    var entry=archive.getJarEntry(jar.getEntryName());
                    if(entry==null)return null;
                    try(var input=archive.getInputStream(entry)){return input.readAllBytes();}
                } catch(IOException e){throw e;}catch(Exception e){throw new IOException(path,e);}
            }
        }
        try(var input=connection.getInputStream()){return input.readAllBytes();}
    }
    public byte[] beforeMixins(String name,byte[] bytes) {
        if(bytes==null)return null;
        String key=name.replace('.','/');
        var owners=resources.get(key+".class");
        Path file=owners==null?null:Path.of(owners.getFirst().getName());
        bytes = sideView(name,patches.getOrDefault(key, bytes));
        if (owners != null && optionalGuard != null) bytes=optionalGuard.apply(file.getFileName().toString(),bytes);
        if (owners != null && neoMods.contains(file))
            bytes = TypedListeners.adapt(bytes, this);
        if (owners != null && forgeMods.contains(file)) bytes = SpawnPatches.mod(bytes, this);
        return bytes;
    }
    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
        if(invalidMixinClasses.contains(name)) throw new ClassNotFoundException("Mixin class may not be loaded directly: "+name);
        String key = name.replace('.', '/'), path = key + ".class";
        int dot = name.lastIndexOf('.');
        try {
            var owners = resources.get(path);
            JarFile jar = owners == null ? vanilla : owners.getFirst();
            var entry = jar.getJarEntry(path);
            URL source = owners == null ? origin : Path.of(jar.getName()).toUri().toURL();
            if (entry == null) {
                // Transformable libraries use the same verified, derived signer domain from their first load,
                // even before Mixin startup.
                var active=mixin;
                if(active!=null && super.findResource(path)==null &&
                        (name.lastIndexOf('$')>dot || name.startsWith("org.spongepowered.asm.synthetic."))){
                    Class<?> outer=null;
                    for(int i=name.lastIndexOf('$');i>dot && outer==null;i=name.lastIndexOf('$',i-1))
                        outer=findLoadedClass(name.substring(0,i));
                    byte[] generated=active.apply(name,null);
                    if(generated!=null){
                        var protection=outer==null?getClass().getProtectionDomain():outer.getProtectionDomain();
                        return defineClass(name,generated,0,generated.length,protection);
                    }
                }
                // Bundled accessor mixins need the same Mixin post-processing as accessors from a mod JAR.
                boolean sidedAppearance = !physicalClient && (key.equals("net/minecraftforge/common/extensions/IForgeBlock") || key.equals("net/minecraftforge/common/extensions/IForgeBlockState"));
                boolean adapterApi = sidedAppearance || mixin != null && (key.startsWith("net/neoforged/neoforge/") ||
                    key.startsWith("net/fabricmc/fabric/mixin/") || key.startsWith("mc/unity/client/mixin/"));
                if (reserved(key) && !adapterApi)
                    return super.findClass(name);
                var resource = super.findResource(path);
                if (resource == null || !(resource.openConnection() instanceof JarURLConnection conn) ||
                    !(gameLibraries.contains(conn.getJarFileURL()) ||
                      adapterApi && conn.getJarFileURL().equals(getURLs()[0])))
                    return super.findClass(name);
                source = conn.getJarFileURL();
                jar = library(source);
                entry = jar.getJarEntry(path);
            }
            // Read the original in full for signature verification. Runtime definitions use the original URL.
            byte[] bytes;
            try (var in = jar.getInputStream(entry)) {
                bytes = in.readAllBytes();
            }
            bytes = beforeMixins(name,bytes);
            var pipeline=processors;
            var transformer=pipeline!=null && (jar==vanilla || owners!=null && !reserved(key))?pipeline:mixin;
            if (transformer != null) {
                try {
                    bytes = transformer.apply(name, bytes);
                    if (fullFabricApi)
                        bytes = ContentPatches.routeLogin(this, key, bytes);
                } catch (RuntimeException | Error e) {
                    if (e instanceof VirtualMachineError || e instanceof ThreadDeath)
                        throw e;
                    ModDiagnostics.failure(mounted, "Mixin / " + name, e, mixinOwners);
                    throw e;
                }
            }

            if(fullFabricApi && key.equals("net/minecraft/world/inventory/EnchantmentMenu")) bytes=InteractionExtensions62.finishShelfCalculation(bytes,this);
            if (key.equals("net/minecraft/server/level/ServerPlayerGameMode") || key.equals("net/minecraft/client/multiplayer/MultiPlayerGameMode"))
                bytes=HarvestPatches.afterMixins(bytes);
            if (dot > 0) {
                String pkg = name.substring(0, dot);
                synchronized (packageLock) {
                    if (getDefinedPackage(pkg) == null) {
                        var mf = jar.getManifest();
                        if (mf == null)
                            definePackage(pkg, null, null, null, null, null, null, null);
                        else
                            definePackage(pkg, mf, source);
                    } else {
                        Package defined = getDefinedPackage(pkg);
                        if (defined.isSealed() && !defined.isSealed(source))
                            throw new SecurityException("Sealed package " + pkg);
                        var mf = jar.getManifest();
                        if (!defined.isSealed() && mf != null) {
                            var perPackage = mf.getAttributes(pkg.replace('.', '/') + "/");
                            String sealed =
                                perPackage == null ? null : perPackage.getValue(Attributes.Name.SEALED);
                            if (sealed == null)
                                sealed = mf.getMainAttributes().getValue(Attributes.Name.SEALED);
                            if (Boolean.parseBoolean(sealed))
                                throw new SecurityException("Cannot seal an existing package " + pkg);
                        }
                    }
                }
            }
            return defineClass(name, bytes, 0, bytes.length, new CodeSource(source, (CodeSigner[])null));
        } catch (IOException e) {
            throw new ClassNotFoundException(name, e);
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new ClassNotFoundException(name, e);
        }
    }
    @Override
    public synchronized void close() throws IOException {
        gameArguments = new String[0];
        try (Closeable game = vanilla; Closeable urls = super::close; Closeable deps = this::closeLibraries;
             Closeable mods = this::releaseMods) {
            // releaseMods runs first and restores the immutable bootstrap overlay.
        }
    }
}
