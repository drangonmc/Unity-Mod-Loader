import java.io.*;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import javax.tools.ToolProvider;

/** JDK-only source build. Arguments: project directory, original 26.2 Mojang server bundle. */
class Build {
    static final String VERSION = "0.7.2-Beta";
    public static void main(String[] args) throws Exception {
        if (args.length < 2 || args.length > 3)
            throw new IllegalArgumentException(
                "java standalone/Build.java <project> <original-server.jar> [vanilla-client-home]");
        Path root = Path.of(args[0]).toRealPath(), bundle = Path.of(args[1]).toRealPath();
        Path workRoot = Files.createDirectories(Path.of(System.getProperty("mc.unity.buildWork",System.getenv().getOrDefault("UNITY_BUILD_WORK",root.resolve(".work").toString())))).toRealPath();
        Path src = root.resolve("standalone/src"),
             work = Files.createTempDirectory(workRoot, "unity-build-");
        try {
            Path bootstrap = work.resolve("bootstrap"), classes = work.resolve("classes"),
                 example = work.resolve("example");
            Path empty = Files.createDirectory(work.resolve("empty"));
            compile(List.of(src.resolve("main/java/mc/unity/bootstrap/VanillaBundle.java"),src.resolve("main/java/mc/unity/bootstrap/ClientFiles.java")), List.of(empty), bootstrap, empty);
            List<Path> game = new ArrayList<>();
            try (var loader = new URLClassLoader(
                     new URL[] {bootstrap.toUri().toURL()}, ClassLoader.getPlatformClassLoader())) {
                var type = loader.loadClass("mc.unity.bootstrap.VanillaBundle");
                var runtime = type.getMethod("prepare", Path.class, Path.class)
                                  .invoke(null, Path.of(System.getProperty("mc.unity.buildCache",
                                      System.getenv().getOrDefault("UNITY_BUILD_CACHE",root.resolve("cache/" + VERSION).toString()))), bundle);
                game.add((Path) runtime.getClass().getMethod("game").invoke(runtime));
                for (var path : (List<?>) runtime.getClass().getMethod("libraries").invoke(runtime))
                    game.add((Path) path);
            }
            // NeoForge's holder type implements the vanilla interface. Present the same
            // unsealed 26.2 interface to javac that the runtime supplies to the JVM.
            Path compileApi=work.resolve("compile-api");
            String holder="net/minecraft/core/Holder.class";
            try(var original=new JarFile(game.getFirst().toFile(),true);var in=original.getInputStream(original.getJarEntry(holder))){
                var cf=java.lang.classfile.ClassFile.of();var def=cf.parse(in.readAllBytes());
                byte[] adjusted=cf.transformClass(def,(b,e)->{if(!(e instanceof java.lang.classfile.attribute.PermittedSubclassesAttribute))b.with(e);});
                Files.createDirectories(compileApi.resolve(holder).getParent());Files.write(compileApi.resolve(holder),adjusted);
            }
            if(new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin","java").toString(),
                    src.resolve("main/java/mc/unity/bootstrap/CommonApiAccess.java").toString(),game.getFirst().toString(),compileApi.toString()).inheritIO().start().waitFor()!=0)
                throw new IOException("Unable to prepare item component SDK access");
            game.addFirst(compileApi);
            var sources = javaFiles(src.resolve("main/java"));
            sources.add(root.resolve("src/main/java/mc/unity/api/UnityMod.java"));
            sources.add(root.resolve("src/main/java/mc/unity/api/PluginHost.java"));
            sources.add(root.resolve("src/main/java/mc/unity/api/ProtectionEvents.java"));
            sources.add(root.resolve("src/main/java/mc/unity/loader/NativeLoader.java"));
            sources.add(root.resolve("src/main/java/net/minecraftforge/fml/common/Mod.java"));
            var libraryDir=root.resolve("standalone/lib");
            var bundled=Files.createDirectory(work.resolve("bytecode-libraries"));
            var baseline=root.resolve("standalone/vendor/fabric-api-0.161.0+26.2.jar");
            if(!HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(baseline))).equals("e5b858ceb13290c274e31cb888ff5a1a40cb91067e7ffab0b5b775aec51e216a"))
                throw new IOException("Changed Fabric API 26.2 baseline");
            var fabricTarget=bundled.resolve("META-INF/unity/baseline/fabric-api.jar");
            Files.createDirectories(fabricTarget.getParent());Files.copy(baseline,fabricTarget);
            writeFabricExports(baseline,src.resolve("main/resources/META-INF/unity/fabric-api-modules.sha256"),fabricTarget.resolveSibling("exports.tsv"));
            for(String row:Files.readAllLines(root.resolve("standalone/lib/SHA256SUMS"))){
                var part=row.split("  ");var file=libraryDir.resolve(part[1]);var md=java.security.MessageDigest.getInstance("SHA-256");
                if(!HexFormat.of().formatHex(md.digest(Files.readAllBytes(file))).equals(part[0]))throw new IOException("Changed bytecode library "+file);
                game.add(file);
                if(part[1].startsWith("mixinextras-common-")){
                    var version=part[1].substring("mixinextras-common-".length(),part[1].length()-4);
                    var input=bundled.resolve("META-INF/unity/hosted-libraries.properties");
                    Files.createDirectories(input.getParent());
                    Files.writeString(input,"io.github.llamalad7/mixinextras-common="+version+"\n"+
                        "io.github.llamalad7/mixinextras-forge="+version+"\n"+
                        "io.github.llamalad7/mixinextras-neoforge="+version+"\n");
                }
                try(var jar=new JarFile(file.toFile(),true,JarFile.OPEN_READ,Runtime.version())){
                for(var e:jar.versionedStream().toList()){
                    var n=e.getName();if(e.isDirectory()||n.endsWith("module-info.class")||n.startsWith("META-INF/versions/")||n.startsWith("org/spongepowered/tools/"))continue;
                    boolean license=n.toLowerCase(Locale.ROOT).contains("license")||n.toLowerCase(Locale.ROOT).contains("notice");
                    boolean correspondingSource= n.startsWith("META-INF/unity-sources/") && n.endsWith(".java");
                    if(!n.endsWith(".class")&&!n.equals("org/spongepowered/asm/mixin/refmap/mixin.refmap.json")&&!license&&!correspondingSource&&!(part[1].startsWith("nashorn-core-")&&n.startsWith("org/openjdk/nashorn/")))continue;
                    var out=license?bundled.resolve("META-INF/licenses/"+part[1]+"/"+n):bundled.resolve(n);
                    Files.createDirectories(out.getParent());try(var in=jar.getInputStream(e)){Files.copy(in,out);}
                }}
            }
            List<Path> compileGame = new ArrayList<>(game);
            if (args.length == 3) {
                try (var loader = new URLClassLoader(new URL[]{bootstrap.toUri().toURL()}, ClassLoader.getPlatformClassLoader())) {
                    for (var file : (List<?>) loader.loadClass("mc.unity.bootstrap.ClientFiles").getMethod("paths", Path.class).invoke(null, Path.of(args[2]).toRealPath()))
                        compileGame.add((Path) file);
                }
            } else {
                // The dedicated-only SDK lacks the client class named by the Fabric tick callback.
                // This signature lives in the temporary javac class path and never enters the loader JAR.
                var type = java.lang.constant.ClassDesc.of("net.minecraft.client.Minecraft");
                var tint=java.lang.constant.ClassDesc.of("net.minecraft.client.renderer.block.BlockAndTintGetter");
                var tintFile=compileApi.resolve("net/minecraft/client/renderer/block/BlockAndTintGetter.class");
                Files.createDirectories(tintFile.getParent());
                Files.write(tintFile,java.lang.classfile.ClassFile.of().build(tint,b->b.withFlags(java.lang.reflect.AccessFlag.PUBLIC,java.lang.reflect.AccessFlag.ABSTRACT,java.lang.reflect.AccessFlag.INTERFACE)));
                var delta=java.lang.constant.ClassDesc.of("net.minecraft.client.DeltaTracker");
                var deltaFile=compileApi.resolve("net/minecraft/client/DeltaTracker.class");Files.createDirectories(deltaFile.getParent());
                Files.write(deltaFile,java.lang.classfile.ClassFile.of().build(delta,b->b.withFlags(java.lang.reflect.AccessFlag.PUBLIC,java.lang.reflect.AccessFlag.ABSTRACT,java.lang.reflect.AccessFlag.INTERFACE)));
                Path declaration = compileApi.resolve("net/minecraft/client/Minecraft.class");
                Files.createDirectories(declaration.getParent());
                Files.write(declaration, java.lang.classfile.ClassFile.of().build(type,
                    b -> b.withFlags(java.lang.reflect.AccessFlag.PUBLIC).withMethod("getInstance",
                        java.lang.constant.MethodTypeDesc.of(type), java.lang.classfile.ClassFile.ACC_PUBLIC |
                        java.lang.classfile.ClassFile.ACC_STATIC | java.lang.classfile.ClassFile.ACC_NATIVE, m -> {})));
            }
            compileGame.add(root.resolve("standalone/vendor/bukkit/annotations-26.1.0.jar"));
            compile(sources, compileGame, classes, empty);
            var manifest = new Manifest();
            var attr = manifest.getMainAttributes();
            attr.putValue("Manifest-Version", "1.0");
            attr.putValue("Main-Class", "mc.unity.bootstrap.Main");
            attr.putValue("Implementation-Version", VERSION);
            var asmVersion=new Attributes();asmVersion.putValue("Implementation-Version","9.10.1");manifest.getEntries().put("org/objectweb/asm/",asmVersion);
            Path pluginDir=root.resolve("standalone/vendor/bukkit");
            Path embedded=Files.createDirectories(bundled.resolve("META-INF/unity/bukkit"));
            List<Path> pluginClasspath=new ArrayList<>(List.of(classes));
            List<String> pluginIndex=new ArrayList<>();
            for(String row:Files.readAllLines(pluginDir.resolve("SHA256SUMS"))){
                var fields=row.split("  ",2);var lib=pluginDir.resolve(fields[1]);
                if(!checksum(lib).equals(fields[0]))throw new IOException("Changed Bukkit API dependency "+lib);
                if(fields[1].startsWith("org.eclipse.sisu.inject-"))continue;
                pluginClasspath.add(lib); Files.copy(lib,embedded.resolve(fields[1]));
                try(var jar=new java.util.jar.JarFile(lib.toFile())){
                    boolean nativeCode=jar.stream().map(java.util.zip.ZipEntry::getName)
                        .anyMatch(n->n.endsWith(".dll") || n.endsWith(".so") || n.endsWith(".dylib"));
                    pluginIndex.add(nativeCode?row+"  native":row);
                }
            }
            pluginClasspath.addAll(game);
            var adapterClasses=work.resolve("plugin-classes");
            compile(javaFiles(root.resolve("src/plugin/java")),pluginClasspath,adapterClasses,empty);
            var apiList=work.resolve("facade-classpath.txt");
            Files.write(apiList,pluginClasspath.stream().map(Path::toString).toList());
            if(new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin","java").toString(),
                    root.resolve("standalone/FacadeBuild.java").toString(),adapterClasses.toString(),apiList.toString()).inheritIO().start().waitFor()!=0)
                throw new IOException("Bukkit facade generation failed");
            var adapter=embedded.resolve("unity-bukkit.jar");
            var metadata=new Manifest();metadata.getMainAttributes().putValue("Manifest-Version","1.0");
            pack(adapter,metadata,adapterClasses,root.resolve("src/plugin/resources"));
            pluginIndex.add(checksum(adapter)+"  unity-bukkit.jar");
            Files.writeString(embedded.resolve("index"),String.join("\n",pluginIndex)+"\n");
            var sourceRoots=new ArrayList<>(List.of(src.resolve("main/java"), root.resolve("src/main/java"),root.resolve("src/plugin/java")));
            try(var directories=Files.list(root.resolve("standalone/adapters"))){
                directories.map(dir->dir.resolve("src")).filter(Files::isDirectory).forEach(sourceRoots::add);
            }
            for(var sourceRoot:sourceRoots)for(var source:javaFiles(sourceRoot)){
                var relative=sourceRoot.relativize(source);
                String name=relative.toString().replace('\\','/');
                var compiled=name.substring(0,name.length()-5)+".class";
                if(!Files.exists(classes.resolve(compiled)) && !Files.exists(adapterClasses.resolve(compiled)) && !Files.exists(bundled.resolve(compiled)))continue;
                String notice=Files.readString(source).toLowerCase(Locale.ROOT);
                boolean corresponding=name.startsWith("net/neoforged/bus/") || name.startsWith("net/jodah/typetools/")
                    || notice.contains("lgpl") || notice.contains("lesser general public");
                if(corresponding){
                    var out=bundled.resolve("META-INF/unity-sources").resolve(relative);
                    Files.createDirectories(out.getParent());
                    if(!Files.exists(out))Files.copy(source,out);
                    else if(Files.mismatch(source,out)!=-1)throw new IOException("Conflicting corresponding source "+name);
                }
            }
            Path artifact = work.resolve("unity-loader-" + VERSION + ".jar");
            pack(artifact, manifest, classes, src.resolve("main/resources"),bundled);
            game.add(0, artifact);
            var modManifest = new Manifest();
            modManifest.getMainAttributes().putValue("Manifest-Version", "1.0");
            Path release = Files.createDirectories(Path.of(System.getProperty("mc.unity.buildOutput",
                root.resolve("versions/" + VERSION).toString())));
            var outputs = new ArrayList<>(List.of(artifact));
            if (args.length == 3 && Boolean.getBoolean("mc.unity.buildClientWitness")) {
                Path home = Path.of(args[2]).toRealPath();
                List<Path> clientPath = new ArrayList<>(List.of(artifact));
                try(var loader=new URLClassLoader(new URL[]{bootstrap.toUri().toURL()},ClassLoader.getPlatformClassLoader())){
                    for(var file:(List<?>)loader.loadClass("mc.unity.bootstrap.ClientFiles").getMethod("paths",Path.class).invoke(null,home))clientPath.add((Path)file);
                }
                var exampleClient = work.resolve("client-example");
                var clientExamples=javaFiles(src.resolve("client-example/java"));clientExamples.addAll(javaFiles(src.resolve("testsupport/java")));
                compile(clientExamples,clientPath,exampleClient,empty);
                var clientMod = work.resolve("unity-client-witness.jar");
                pack(clientMod, modManifest, exampleClient, src.resolve("client-example/resources"));
                outputs.add(clientMod);
            }
            for (Path file : outputs) {
                Path target = release.resolve(file.getFileName());
                try {
                    Files.move(file, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException otherVolume) {
                    Path staged = Files.createTempFile(release, file.getFileName().toString(), ".tmp");
                    try {
                        Files.copy(file, staged, StandardCopyOption.REPLACE_EXISTING);
                        try {Files.move(staged,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
                        catch(AtomicMoveNotSupportedException unsupported){Files.move(staged,target,StandardCopyOption.REPLACE_EXISTING);}
                    } finally {
                        Files.deleteIfExists(staged);
                    }
                }
            }
            System.out.println("Built independent Unity in " + release);
        } finally {
            if (!work.toRealPath().getParent().equals(workRoot))
                throw new IOException("Unexpected build directory");
            try (var paths = Files.walk(work)) {
                for (var p : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
            }
        }
    }
    private static String checksum(Path file) throws Exception {
        return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));
    }
    private static ArrayList<Path> javaFiles(Path dir) throws IOException {
        try (var files = Files.walk(dir)) {
            return new ArrayList<>(files.filter(p -> p.toString().endsWith(".java")).sorted().toList());
        }
    }
    private static void writeFabricExports(Path bundle,Path lock,Path target)throws Exception{
        Map<String,String> modules=new HashMap<>();
        for(String row:Files.readAllLines(lock)){
            String[] data=row.split(" ");
            modules.put(data[0],data[1]);
        }
        var names=new TreeMap<String,String>();
        int parsed=0;
        try(var outer=new JarFile(bundle.toFile())){
            for(var member:Collections.list(outer.entries())){
                if(!member.getName().startsWith("META-INF/jars/")||!member.getName().endsWith(".jar"))continue;
                byte[] data;try(var in=outer.getInputStream(member)){data=in.readAllBytes();}
                String hash=HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(data));
                String id=modules.get(hash);if(id==null)throw new IOException("Unrecognized Fabric module "+member.getName());
                parsed++;
                try(var module=new java.util.zip.ZipInputStream(new ByteArrayInputStream(data))){
                    for(java.util.zip.ZipEntry file;(file=module.getNextEntry())!=null;){
                        String name=file.getName();
                        if(name.startsWith("net/fabricmc/fabric/api/") && name.endsWith(".class") && !name.endsWith("package-info.class")){
                            var cls=java.lang.classfile.ClassFile.of().parse(module.readAllBytes());
                            var parents=new ArrayList<String>();
                            cls.superclass().map(c->c.asInternalName()).filter(c->!c.equals("java/lang/Object")).ifPresent(parents::add);
                            cls.interfaces().forEach(c->parents.add(c.asInternalName()));
                            if(names.put(name.substring(0,name.length()-6),id+"\t"+String.join(",",parents))!=null)throw new IOException("Duplicate Fabric export "+name);
                        }
                    }
                }
            }
        }
        if(parsed!=modules.size())throw new IOException("Incomplete Fabric bundle");
        var text=new StringBuilder();names.forEach((name,id)->text.append(name).append('\t').append(id).append('\n'));
        Files.writeString(target,text);
    }
    private static void compile(List<Path> sources, List<Path> cp, Path output, Path empty) throws IOException {
        Files.createDirectories(output);
        var args = new ArrayList<>(List.of("--release", "25", "-encoding", "UTF-8", "-g:lines,source", "-proc:none", "-sourcepath",
            empty.toString(), "-d", output.toString(), "-classpath",
            String.join(File.pathSeparator, cp.stream().map(Path::toString).toList())));
        sources.forEach(p -> args.add(p.toString()));
        var compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null || compiler.run(null, null, null, args.toArray(String[] ::new)) != 0)
            throw new IOException("Compilation failed");
    }
    private static void pack(Path output, Manifest manifest, Path... roots) throws IOException {
        try (var jar = new JarOutputStream(Files.newOutputStream(output))) {
            var entry = new JarEntry("META-INF/MANIFEST.MF");
            entry.setTime(0);
            jar.putNextEntry(entry);
            manifest.write(jar);
            jar.closeEntry();
            for (var root : roots) try (var files = Files.walk(root)) {
                    for (var file : files.filter(Files::isRegularFile).sorted().toList()) {
                        entry = new JarEntry(root.relativize(file).toString().replace(File.separatorChar, '/'));
                        entry.setTime(0);
                        jar.putNextEntry(entry);
                        Files.copy(file, jar);
                        jar.closeEntry();
                    }
                }
        }
    }
}
