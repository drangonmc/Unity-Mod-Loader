package mc.unity.adapter.fabric;

import com.google.gson.*;
import java.io.*;
import java.lang.classfile.ClassFile;
import java.lang.classfile.constantpool.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.util.zip.*;
import mc.unity.adapter.common.PlatformAbi;

/** Resolve public Fabric symbols against the same original 26.2 modules used in a game session. */
public final class FabricApiBundle {
    private static final String ARCHIVE="/META-INF/unity/baseline/fabric-api.jar";
    private static final String PREFIX="net/fabricmc/fabric/api/";
    private static final ClassLoader DOMAIN=FabricApiBundle.class.getClassLoader();
    private static final class Exports {
        static final Map<String,String> owners=read();
        private static Map<String,String> read(){
            try(var input=FabricApiBundle.class.getResourceAsStream("/META-INF/unity/baseline/exports.tsv")){
                var result=new HashMap<String,String>();
                if(input==null)throw new IOException("Missing Fabric API export index");
                for(String line:new String(input.readAllBytes(),StandardCharsets.UTF_8).lines().toList()){
                    String[] parts=line.split("\t",2);result.put(parts[0],parts[1]);
                }
                return Map.copyOf(result);
            }catch(IOException e){throw new UncheckedIOException(e);}
        }
    }
    public static void materialize(Path target)throws IOException{
        try(var in=FabricApiBundle.class.getResourceAsStream(ARCHIVE)){
            if(in==null)throw new IOException("Missing bundled Fabric API");
            Files.copy(in,target);
        }
    }
    /** A supplied standalone module takes precedence over auto-selecting the umbrella. */
    public static boolean needs(JarFile jar,Set<String> provided)throws IOException{
        var meta=jar.getJarEntry("fabric.mod.json");if(meta==null)return false;
        try(var reader=new InputStreamReader(jar.getInputStream(meta),StandardCharsets.UTF_8)){
            var doc=JsonParser.parseReader(reader).getAsJsonObject();
            var deps=doc.getAsJsonObject("depends");
            if(deps==null || deps.keySet().stream().noneMatch(id->id.equals("fabric-api") || Exports.owners.containsValue(id)))return false;
            if(doc.get("id").getAsString().startsWith("fabric-") && Exports.owners.containsValue(doc.get("id").getAsString()))return false;
        }
        var checked=new HashSet<String>();
        for(var it=jar.versionedStream().iterator();it.hasNext();){
            var entry=it.next();if(!entry.getName().endsWith(".class"))continue;
            try(var in=jar.getInputStream(entry)){
                var model=ClassFile.of().parse(in.readAllBytes());
                for(var c:model.constantPool()){
                    if(c instanceof ClassEntry cls && missing(cls.asInternalName(),provided,checked))return true;
                    if(c instanceof NameAndTypeEntry member){
                        var desc=member.type().stringValue();
                        for(int at=desc.indexOf("L"+PREFIX);at>=0;at=desc.indexOf("L"+PREFIX,at+1)){
                            int end=desc.indexOf(';',at);if(end>at && missing(desc.substring(at+1,end),provided,checked))return true;
                        }
                    }
                }
            }
        }
        return false;
    }
    private static boolean missing(String name,Set<String> provided,Set<String> checked){
        if(!name.startsWith(PREFIX)||!checked.add(name))return false;
        var owner=Exports.owners.get(name);
        return owner!=null && !provided.contains(owner) && DOMAIN.getResource(name+".class")==null;
    }
    private static final class Survey {
        static final Map<String,byte[]> classes=read();
        private static Map<String,byte[]> read(){
            var result=new HashMap<String,byte[]>();
            try(var zip=new ZipInputStream(FabricApiBundle.class.getResourceAsStream(ARCHIVE))){
                for(ZipEntry n;(n=zip.getNextEntry())!=null;)if(n.getName().startsWith("META-INF/jars/") && n.getName().endsWith(".jar")){
                    try(var nested=new ZipInputStream(new ByteArrayInputStream(zip.readAllBytes()))){
                        for(ZipEntry c;(c=nested.getNextEntry())!=null;)if(c.getName().startsWith("net/fabricmc/fabric/") && c.getName().endsWith(".class"))result.put(c.getName(),nested.readAllBytes());
                    }
                }
                return Map.copyOf(result);
            }catch(IOException failure){throw new UncheckedIOException(failure);}
        }
    }
    public static PlatformAbi survey(){
        return new PlatformAbi(path->{
            var bytes=Survey.classes.get(path);
            return bytes==null?DOMAIN.getResourceAsStream(path):new ByteArrayInputStream(bytes);
        });
    }
    private FabricApiBundle(){}
}
