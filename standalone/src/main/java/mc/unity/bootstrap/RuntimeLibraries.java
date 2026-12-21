package mc.unity.bootstrap;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.jar.JarFile;

/** A distribution keeps its replaceable dependency jars next to the bootstrap jar. */
public final class RuntimeLibraries {
    private static final String INDEX = "META-INF/unity/runtime.sha256";
    private static final String RESOURCE_PREFIX = "META-INF/unity/";

    private static String sha256(Path file) throws IOException {
        try {return VanillaBundle.hash(file);}
        catch (Exception ex){throw new IOException("Cannot verify "+file.getFileName(),ex);}
    }
    private static Path location() {
        try { return Path.of(RuntimeLibraries.class.getProtectionDomain().getCodeSource().getLocation().toURI()); }
        catch (Exception e) { throw new IllegalStateException("Unity runtime location", e); }
    }
    private static Map<String,Path> check() throws IOException {
        var engine=location();
        if(!Files.isRegularFile(engine))return Map.of();
        Map<String,Path> files=new LinkedHashMap<>();
        try(var jar=new JarFile(engine.toFile(),true)){
            var index=jar.getJarEntry(INDEX);
            if(index==null)return Map.of();
            var base=engine.getParent();
            try(var lines=new BufferedReader(new InputStreamReader(jar.getInputStream(index),StandardCharsets.UTF_8))){
                for(String line:lines.lines().toList()){
                    String[] fields=line.split("  ",2);
                    if(fields.length!=2 || !fields[0].matches("[a-f0-9]{64}") ||
                       !fields[1].matches("libraries/[-A-Za-z0-9._+/]+[.]jar"))
                        throw new IOException("Invalid Unity runtime index");
                    var file=base.resolve(fields[1]).normalize();
                    if(!file.startsWith(base.resolve("libraries")) || !file.toRealPath().startsWith(base.toRealPath()) ||
                       !sha256(file).equals(fields[0]) || files.put(fields[1],file)!=null)
                        throw new IOException("Unity library mismatch: "+fields[1]);
                }
            }
        }
        return Map.copyOf(files);
    }
    private static volatile Map<String,Path> verified;
    public static synchronized void verify() throws IOException {
        if(verified==null)verified=check();
    }
    public static InputStream resource(String name) throws IOException {
        verify();
        if(name.startsWith("/"))name=name.substring(1);
        if(name.startsWith(RESOURCE_PREFIX)){
            var path=verified.get("libraries/"+name.substring(RESOURCE_PREFIX.length()));
            if(path!=null)return Files.newInputStream(path);
        }
        return RuntimeLibraries.class.getClassLoader().getResourceAsStream(name);
    }
    static void install(Path destination) throws IOException {
        verify();
        for(var entry:verified.entrySet()){
            var target=destination.resolve(entry.getKey());
            if(Files.isRegularFile(target) && Files.isSameFile(target,entry.getValue()))continue;
            Files.createDirectories(target.getParent());
            if(!target.getParent().toRealPath().startsWith(destination.toRealPath()))
                throw new IOException("Library path leaves installation root");
            var tmp=Files.createTempFile(target.getParent(),".unity-", ".part");
            try{
                Files.copy(entry.getValue(),tmp,StandardCopyOption.REPLACE_EXISTING);
                if(!sha256(tmp).equals(sha256(entry.getValue())))
                    throw new IOException("Incomplete Unity library copy");
                StagedFiles.replace(tmp,target);
            } finally { Files.deleteIfExists(tmp); }
        }
    }
}
