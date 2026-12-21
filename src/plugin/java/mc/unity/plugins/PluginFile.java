package mc.unity.plugins;

import io.papermc.paper.plugin.configuration.PluginMeta;
import io.papermc.paper.plugin.provider.classloader.*;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.JarFile;
import java.util.logging.Logger;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.java.JavaPlugin;
import org.yaml.snakeyaml.*;
import org.yaml.snakeyaml.constructor.SafeConstructor;

record PluginFile(Path jar, PluginDescriptionFile description, boolean paper, List<String> requires,
                  List<String> after, List<String> before, Set<String> imports) {
    String name() {
        return description.getName();
    }
    static PluginFile read(Path path) throws Exception {
        try (var zip = new JarFile(path.toFile())) {
            boolean paper = zip.getEntry("paper-plugin.yml") != null;
            var entry = zip.getEntry(paper ? "paper-plugin.yml" : "plugin.yml");
            if (entry == null)
                throw new IOException("Missing plugin descriptor in " + path);
            byte[] bytes;
            try (var in = zip.getInputStream(entry)) {
                bytes = in.readAllBytes();
            }
            var yaml = new Yaml(new SafeConstructor(new LoaderOptions()));
            Map<?, ?> raw = yaml.load(new ByteArrayInputStream(bytes));
            if (paper && (raw.containsKey("loader") || raw.containsKey("bootstrapper") ||
                    raw.get("dependencies") instanceof Map<?, ?> deps &&
                    deps.get("bootstrap") instanceof Map<?, ?> bootstrap && !bootstrap.isEmpty())) {
                var legacy = zip.getJarEntry("plugin.yml");
                if (legacy != null) {
                    try (var in=zip.getInputStream(legacy)) {bytes=in.readAllBytes();}
                    raw=yaml.load(new ByteArrayInputStream(bytes));
                    paper=false;
                }
            }
            var desc = new PluginDescriptionFile(new ByteArrayInputStream(bytes));
            if (!desc.getName().matches("[A-Za-z0-9_.-]+") || desc.getName().equals(".") || desc.getName().equals(".."))
                throw new IOException("Invalid plugin name in " + path);
            if (raw.containsKey("bootstrapper") || raw.containsKey("loader"))
                throw new IOException(
                    desc.getName() +
                    " requires a custom bootstrap or loader outside the supported API");
            if(raw.containsKey("libraries") && !(raw.get("libraries") instanceof List<?>))
                throw new IOException("Expected a list of Maven coordinates in "+path);
            for (String coordinate:desc.getLibraries()) {
                if (!coordinate.matches("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_-]+)*:[A-Za-z0-9][A-Za-z0-9_.-]*:[A-Za-z0-9][A-Za-z0-9_.+-]*") ||
                        coordinate.contains(".."))
                    throw new IOException("Invalid Bukkit library coordinate "+coordinate+" in "+path);
            }
            var needs = new ArrayList<String>(desc.getDepend());
            var after = new ArrayList<String>(desc.getSoftDepend());
            var before = new ArrayList<String>(desc.getLoadBefore());
            var imports = new LinkedHashSet<String>(needs);
            imports.addAll(after);
            if (paper && raw.get("dependencies") instanceof Map<?,?> scopes) {
                if (scopes.get("bootstrap") instanceof Map<?,?> b && !b.isEmpty())
                    throw new IOException("Unsupported bootstrap dependencies: " + path);
                if (scopes.get("server") instanceof Map<?,?> deps)
                    for (var e : deps.entrySet()) {
                        String id = e.getKey().toString();
                    if (!(e.getValue() instanceof Map<?,?> opt))
                        throw new IOException("Invalid Paper dependency: " + id);
                    if (!Boolean.FALSE.equals(opt.get("required")))
                        needs.add(id);
                    if ("BEFORE".equals(opt.get("load")))
                        after.add(id);
                    if ("AFTER".equals(opt.get("load")))
                        before.add(id);
                    if (!Boolean.FALSE.equals(opt.get("join-classpath")))
                        imports.add(id);
                    }
            }
            return new PluginFile(path, desc, paper, needs, after, before, imports);
        }
    }
    static List<PluginFile> ordered(Path... directories) throws Exception {
        var files = new TreeMap<String, PluginFile>(String.CASE_INSENSITIVE_ORDER);
        for(var directory:new LinkedHashSet<>(Arrays.asList(directories)))try (var list = Files.list(Files.createDirectories(directory))) {
            for (var jar : list.filter(p
                                       -> Files.isRegularFile(p) &&
                                              p.toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                               .sorted()
                               .toList()) {
                PluginFile file;
                try {file=read(jar);} catch(Exception invalid){
                    Host.LOG.log(java.util.logging.Level.WARNING,"Skipping invalid plugin "+jar,invalid);continue;
                }
                var previous=files.putIfAbsent(file.name(),file);
                if(previous!=null)Host.LOG.warning("Skipping duplicate "+file.name()+" in "+jar+"; using "+previous.jar);

            }
        }
        Map<String,String> names;
        boolean removed;
        do {
            removed=false;
            names=providers(files.values());
            for(var it=files.values().iterator();it.hasNext();){
                var f=it.next();var missing=new ArrayList<>(f.requires);missing.removeIf(names::containsKey);
                if(!missing.isEmpty()){Host.LOG.warning("Skipping "+f.name()+"; missing dependencies "+missing);it.remove();removed=true;}
            }
        } while(removed);
        var edges = new TreeMap<String, Set<String>>(String.CASE_INSENSITIVE_ORDER);
        var preferred = new TreeMap<String, Set<String>>(String.CASE_INSENSITIVE_ORDER);
        files.keySet().forEach(n -> {
            edges.put(n, new TreeSet<>(String.CASE_INSENSITIVE_ORDER));
            preferred.put(n, new TreeSet<>(String.CASE_INSENSITIVE_ORDER));
        });
        for (var f : files.values()) {
            for (var n : f.requires) {
                if (!names.containsKey(n))
                    throw new IOException(f.name() + " requires missing plugin " + n);
                if (!f.paper)
                    edges.get(f.name()).add(names.get(n));
            }
            for (var n : f.after)
                if (names.containsKey(n))
                    (f.paper && f.requires.contains(n) ? edges : preferred).get(f.name()).add(names.get(n));
            for (var n : f.before)
                if (names.containsKey(n))
                    (f.paper && f.requires.contains(n) ? edges : preferred).get(names.get(n)).add(f.name());
        }
        var result = new ArrayList<PluginFile>();
        while (!edges.isEmpty()) {
            // Only relax a preference if there is no node with all predecessors satisfied.
            String firstMandatory = null;
            String selected = null;
            for (var row : edges.entrySet()) {
                if (!row.getValue().isEmpty()) continue;
                String name = row.getKey();
                if (preferred.get(name).isEmpty()) { selected=name; break; }
                if (firstMandatory == null || preferred.get(name).size() < preferred.get(firstMandatory).size())
                    firstMandatory=name;
            }
            var next = selected!=null ? selected : firstMandatory;
            if(next==null){Host.LOG.warning("Skipping plugins blocked by mandatory dependency cycle: "+edges);break;}
            result.add(files.get(next));
            edges.remove(next);
            edges.values().forEach(d -> d.remove(next));
            preferred.values().forEach(d -> d.remove(next));
        }
        return result;
    }

    static Map<String, String> providers(Collection<PluginFile> files) throws IOException {
        var names = new TreeMap<String, String>(String.CASE_INSENSITIVE_ORDER);
        for (var file : files)
            names.put(file.name(), file.name());
        for (var file : files) {
            for (String alias : file.description().getProvides()) {
                String previous = names.putIfAbsent(alias, file.name());
                if (previous != null && !previous.equalsIgnoreCase(file.name()) &&
                    files.stream().noneMatch(f -> f.name().equalsIgnoreCase(alias)))
                    Host.LOG.warning("Ignoring duplicate provider for "+alias+" from "+file.name()+"; using "+previous);
            }
        }
        return names;
    }

    public static final class DriverCleanup {
        public static void release(ClassLoader plugin,ClassLoader libraries) {
            for(var driver : java.sql.DriverManager.drivers().toList()) {
                ClassLoader owner=driver.getClass().getClassLoader();
                if(owner==plugin || libraries!=null && owner==libraries) {
                    try { java.sql.DriverManager.deregisterDriver(driver); }
                    catch(java.sql.SQLException | RuntimeException failure) {
                        java.util.logging.Logger.getLogger("mc.unity.plugins").log(
                            java.util.logging.Level.WARNING,"Unable to unregister plugin JDBC driver",failure);
                    }
                }
            }
        }
    }
    static final class Loader extends URLClassLoader implements ConfiguredPluginClassLoader {
        static {
            if (!registerAsParallelCapable())
                throw new ExceptionInInitializerError("Plugin classloader registration");
        }
        private volatile List<Loader> dependencies = List.of();
        final PluginFile file;
        final Host host;
        private volatile URLClassLoader libraries;
        boolean owns(ClassLoader definingLoader) {
            return definingLoader==this || definingLoader!=null && definingLoader==libraries;
        }
        void unlink(Loader failed) {
            dependencies=dependencies.stream().filter(dep->dep!=failed).toList();
        }
        private final Set<java.util.Timer> timers = Collections.newSetFromMap(new IdentityHashMap<>());
        private final Set<java.util.concurrent.ExecutorService> pools = Collections.newSetFromMap(new IdentityHashMap<>());
        private final java.lang.ref.ReferenceQueue<Thread> releasedThreads = new java.lang.ref.ReferenceQueue<>();
        private final Set<java.lang.ref.WeakReference<Thread>> threads = new HashSet<>();
        private boolean resourcesClosed;

        void own(Object resource) {
            List<java.util.concurrent.ExecutorService> older = List.of();
            boolean closing;
            synchronized (this) {
                closing=resourcesClosed;
                if (!closing) {
                    if (resource instanceof java.util.Timer timer) {
                        timers.add(timer);
                    } else if (resource instanceof java.util.concurrent.ExecutorService pool) {
                        older = List.copyOf(pools);
                        pools.add(pool);
                    } else if (resource instanceof Thread thread) {
                        for (var stale=releasedThreads.poll(); stale!=null; stale=releasedThreads.poll()) threads.remove(stale);
                        threads.add(new java.lang.ref.WeakReference<>(thread,releasedThreads));
                    }
                }
            }
            if (closing) { stop(resource); return; }
            // A third-party executor can implement isTerminated itself. Query outside the loader lock.
            for (var pool : older) {
                if (pool==resource) continue;
                try {
                    if (pool.isTerminated()) synchronized (this) { pools.remove(pool); }
                } catch (RuntimeException failure) {
                    Host.LOG.log(java.util.logging.Level.WARNING,"Checking plugin executor termination",failure);
                }
            }
        }

        private static void stop(Object resource) {
            if (resource instanceof java.util.Timer timer) timer.cancel();
            else if (resource instanceof java.util.concurrent.ExecutorService pool) pool.shutdownNow();
            else if (resource instanceof Thread thread && thread!=Thread.currentThread() && thread.isAlive()) thread.interrupt();
        }

        private void closeResources() {
            var snapshot = new ArrayList<Object>();
            synchronized (this) {
                resourcesClosed = true;
                snapshot.addAll(timers);
                snapshot.addAll(pools);
                threads.forEach(ref -> { var thread=ref.get(); if (thread!=null) snapshot.add(thread); });
                timers.clear();
                pools.clear();
                threads.clear();
            }
            for (var resource : snapshot) {
                try { stop(resource); }
                catch (RuntimeException failure) { Host.LOG.log(java.util.logging.Level.WARNING,"Closing plugin resource",failure); }
            }
        }
        JavaPlugin plugin;
        void enable() { plugin.setEnabled(true); }
        private void releaseDrivers() {
            // DriverManager filters by the immediate caller's class loader. Define this small
            // Java-only helper in the plugin domain so plugin and library drivers are visible.
            String name=PluginFile.class.getName()+"$DriverCleanup";
            try (var stream=PluginFile.class.getResourceAsStream("/"+name.replace('.','/')+".class")) {
                if(stream==null)throw new IOException("Driver cleanup helper missing");
                byte[] bytes=stream.readAllBytes();
                var helper=defineClass(name,bytes,0,bytes.length);
                helper.getMethod("release",ClassLoader.class,ClassLoader.class).invoke(null,this,libraries);
            } catch (ReflectiveOperationException | IOException | RuntimeException | LinkageError failure) {
                Host.LOG.log(java.util.logging.Level.WARNING,"Closing JDBC drivers for "+file.name(),failure);
            }
        }
        private final java.util.concurrent.atomic.AtomicBoolean closed=new java.util.concurrent.atomic.AtomicBoolean();
        @Override public void close() throws IOException {
            if(!closed.compareAndSet(false,true))return;
            try {
                closeResources();
                releaseDrivers();
            } finally {
                try { if (libraries != null) libraries.close(); }
                finally { try { closeArchive(); } finally { super.close(); } }
            }
        }
        private URL ownResource(String name) {return super.findResource(name);}
        @Override public URL getResource(String name) {
            if(name.endsWith(".class"))return super.getResource(name);
            var local=ownResource(name);
            return local!=null?local:super.getResource(name);
        }
        @Override public URL findResource(String name) {
            var local=ownResource(name);
            return local!=null || libraries==null?local:libraries.findResource(name);
        }
        @Override public Enumeration<URL> findResources(String name)throws IOException {
            var urls=new LinkedHashSet<>(Collections.list(super.findResources(name)));
            if(libraries!=null)urls.addAll(Collections.list(libraries.findResources(name)));
            return Collections.enumeration(urls);
        }
        private final java.util.concurrent.locks.ReentrantReadWriteLock archiveAccess = new java.util.concurrent.locks.ReentrantReadWriteLock();
        private JarFile archive;
        private void closeArchive() throws IOException {
            var lock=archiveAccess.writeLock();lock.lock();
            try {if(archive!=null){archive.close();archive=null;}}finally{lock.unlock();}
        }
        private java.util.jar.Manifest manifest;
        @Override protected Class<?> findClass(String name) throws ClassNotFoundException {
            try {
                byte[] bytes;
                java.security.CodeSigner[] signers;
                var lock=archiveAccess.readLock();lock.lock();
                try {
                    if(archive==null)throw new ClassNotFoundException("Plugin closed: "+name);
                    var entry=archive.getJarEntry(name.replace('.','/')+".class");
                    if(entry==null)throw new ClassNotFoundException(name);
                    try(var in=archive.getInputStream(entry)){bytes=in.readAllBytes();}
                    signers=entry.getCodeSigners();
                }finally{lock.unlock();}
                if(signers==null){
                    bytes=PluginResources.transform(bytes,this);
                    bytes=ModernMaterials.transform(bytes,this,file.description().getAPIVersion()!=null);
                }
                var origin=file.jar().toUri().toURL();
                int dot=name.lastIndexOf('.');
                if(dot>0){
                    String pkg=name.substring(0,dot);
                    
                    if(getDefinedPackage(pkg)==null)try{
                        if(manifest!=null)definePackage(pkg,manifest,origin);else definePackage(pkg,null,null,null,null,null,null,null);
                    }catch(IllegalArgumentException race){if(getDefinedPackage(pkg)==null)throw race;}
                    if(getDefinedPackage(pkg).isSealed() && !getDefinedPackage(pkg).isSealed(origin))throw new SecurityException("Sealed package "+pkg);
                }
                return defineClass(name,bytes,0,bytes.length,new java.security.CodeSource(origin,signers));
            }catch(IOException failure){throw new ClassNotFoundException(name,failure);}
        }

        Loader(PluginFile file, Host host) throws Exception {
            super(file.name(), new URL[] {file.jar.toUri().toURL()}, Host.class.getClassLoader());
            this.file = file;
            this.host = host;
            archive=new JarFile(file.jar().toFile(),true,java.util.zip.ZipFile.OPEN_READ,Runtime.version());
            try{manifest=archive.getManifest();}catch(IOException failure){archive.close();throw failure;}
        }
        void link(Map<String, Loader> available) {
            if (!file.description().getLibraries().isEmpty()) {
                var resolver=new org.bukkit.plugin.java.LibraryLoader(Host.LOG);
                try {
                    var field=java.lang.invoke.MethodHandles.privateLookupIn(resolver.getClass(),java.lang.invoke.MethodHandles.lookup())
                        .findVarHandle(resolver.getClass(),"repository",org.eclipse.aether.RepositorySystem.class);
                    var system=(org.eclipse.aether.RepositorySystem)field.get(resolver);
                    try { libraries=(URLClassLoader)resolver.createLoader(file.description()); }
                    finally {system.shutdown();}
                } catch (ReflectiveOperationException e){throw new IllegalStateException("Paper library resolver contract",e);}
            }
            var seen = new LinkedHashSet<Loader>();
            var queue = new ArrayDeque<Loader>();
            seen.add(this);
            queue.add(this);
            while (!queue.isEmpty()) {
                for (String id : queue.remove().file.imports()) {
                    var next = available.get(id);
                    if (next != null && seen.add(next))
                        queue.add(next);
                }
            }
            seen.remove(this);
            dependencies = List.copyOf(seen);
        }
        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            return loadVisible(name, resolve, true, true);
        }
        private Class<?> loadVisible(String name, boolean resolve, boolean imports, boolean useLibraries)
            throws ClassNotFoundException {
            try {
                Class<?> result = super.loadClass(name, resolve);
                if (!imports && result.getClassLoader() instanceof Loader owner && owner != this)
                    throw new ClassNotFoundException(name);
                return result;
            } catch (ClassNotFoundException missing) {
                if (useLibraries && libraries!=null)
                    try {return libraries.loadClass(name);} catch (ClassNotFoundException absent) { /* Try exported plugin types next. */ }
                if (imports) {
                    String path = name.replace('.', '/') + ".class";
                    var candidates=new LinkedHashSet<>(dependencies);
                    // Classic Bukkit exports plugin API types to legacy plugins with undeclared soft dependencies.
                    if(!file.paper()) candidates.addAll(host.loaders.values());
                    candidates.remove(this);
                    for (var owner : candidates) {
                        if (owner.closed.get())continue;
                        if (owner.ownResource(path) != null)
                            return owner.local(name, resolve);
                        if (useLibraries && dependencies.contains(owner) && owner.libraries!=null &&
                                owner.libraries.findResource(path)!=null)
                            return owner.libraries.loadClass(name);
                    }
                }
                throw missing;
            }
        }
        private Class<?> local(String name, boolean resolve) throws ClassNotFoundException {
            synchronized (getClassLoadingLock(name)) {
                var found = findLoadedClass(name);
                if (found == null)
                    found = findClass(name);
                if (resolve)
                    resolveClass(found);
                return found;
            }
        }
        @Override
        public Class<?> loadClass(String name, boolean resolve, boolean global, boolean libraries)
            throws ClassNotFoundException {
            return loadVisible(name, resolve, global, libraries);
        }
        @Override
        public PluginMeta getConfiguration() {
            return file.description;
        }
        @Override
        public JavaPlugin getPlugin() {
            return plugin;
        }
        @Override
        public PluginClassLoaderGroup getGroup() {
            return null;
        }
        @Override
        public void init(JavaPlugin instance) {
            if (plugin != null)
                throw new IllegalStateException("Already initialized " + file.name());
            plugin = instance;
            instance.init(host.server, file.description, host.dataFolder(file).toFile(),
                          file.jar.toFile(), this, file.description, Logger.getLogger(file.name()));
        }
    }
}
