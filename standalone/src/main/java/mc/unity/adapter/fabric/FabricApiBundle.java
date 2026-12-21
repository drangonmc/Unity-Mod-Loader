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
        static final Map<String,List<String>> parents=new HashMap<>();
        static final Map<String,String> owners=read();
        static final Set<String> moduleIds=Set.copyOf(owners.values());
        private static Map<String,String> read(){
            try(var input=FabricApiBundle.class.getResourceAsStream("/META-INF/unity/baseline/exports.tsv")){
                var result=new HashMap<String,String>();
                if(input==null)throw new IOException("Missing Fabric API export index");
                for(String line:new String(input.readAllBytes(),StandardCharsets.UTF_8).lines().toList()){
                    String[] parts=line.split("\t",-1);result.put(parts[0],parts[1]);
                    if(parts.length>2 && !parts[2].isEmpty())parents.put(parts[0],List.of(parts[2].split(",")));
                }
                return Map.copyOf(result);
            }catch(IOException e){throw new UncheckedIOException(e);}
        }
    }
    public static void materialize(Path target)throws IOException{
        try(var in=mc.unity.bootstrap.RuntimeLibraries.resource(ARCHIVE)){
            if(in==null)throw new IOException("Missing bundled Fabric API");
            Files.copy(in,target);
        }
    }
    /** A supplied standalone module takes precedence over auto-selecting the umbrella. */
    public static boolean needs(JarFile jar,Set<String> provided)throws IOException{
        return needs(jar,provided,new PlatformAbi(),DOMAIN::getResourceAsStream);
    }
    public static final class Inspection implements AutoCloseable {
        private final Map<String,JarFile> modules=new LinkedHashMap<>();
        private final PlatformAbi light=new PlatformAbi(this::read);
        public Inspection(Map<String,Path> active)throws IOException{
            try{
                for(var item:active.entrySet())if(Exports.moduleIds.contains(item.getKey()))
                    modules.put(item.getKey(),new JarFile(item.getValue().toFile(),true,JarFile.OPEN_READ,Runtime.version()));
            }catch(IOException|RuntimeException failure){try{close();}catch(IOException cleanup){failure.addSuppressed(cleanup);}throw failure;}
        }
        private InputStream read(String path){
            if(path.startsWith("net/fabricmc/fabric/") && path.endsWith(".class")){
                var owner=modules.get(Exports.owners.get(path.substring(0,path.length()-6)));
                try{
                    if(owner!=null){
                        var entry=owner.getJarEntry(path);
                        if(entry!=null)return owner.getInputStream(entry);
                    }else for(var module:modules.values()){
                        var entry=module.getJarEntry(path);if(entry!=null)return module.getInputStream(entry);
                    }
                }catch(IOException ex){throw new UncheckedIOException(ex);}
            }
            return DOMAIN.getResourceAsStream(path);
        }
        public boolean needs(JarFile jar)throws IOException{return FabricApiBundle.needs(jar,Set.of(),light,this::read);}
        public void close()throws IOException{
            IOException failure=null;
            for(var module:modules.values())try{module.close();}catch(IOException ex){if(failure==null)failure=ex;else failure.addSuppressed(ex);}
            modules.clear();if(failure!=null)throw failure;
        }
    }
    private static final class Versions {
        static final Map<String,String> bundled=read();
        private static Map<String,String> read(){
            var versions=new HashMap<String,String>();
            try(var input=DOMAIN.getResourceAsStream("META-INF/unity/fabric-api-modules.sha256");
                var lines=new BufferedReader(new InputStreamReader(Objects.requireNonNull(input),StandardCharsets.UTF_8));
                var archive=new ZipInputStream(Objects.requireNonNull(mc.unity.bootstrap.RuntimeLibraries.resource(ARCHIVE)))){
                lines.lines().forEach(line->{var columns=line.split(" ");versions.put(columns[1],columns[2]);});
                for(var entry=archive.getNextEntry();entry!=null;entry=archive.getNextEntry())if(entry.getName().equals("fabric.mod.json")){
                    var doc=JsonParser.parseString(new String(archive.readAllBytes(),StandardCharsets.UTF_8)).getAsJsonObject();
                    var version=doc.get("version").getAsString();
                    versions.put("fabric",version);versions.put(doc.get("id").getAsString(),version);
                    return Map.copyOf(versions);
                }
                throw new IOException("No Fabric API metadata in bundled archive");
            }catch(IOException e){throw new UncheckedIOException(e);}
        }
    }
    static boolean conflictsWithBundle(JsonObject doc)throws IOException{
        for(String rule:List.of("breaks","conflicts")){
            var declarations=doc.getAsJsonObject(rule);if(declarations==null)continue;
            for(var declaration:declarations.entrySet()){
                var actual=Versions.bundled.get(declaration.getKey());if(actual==null)continue;
                var ranges=declaration.getValue();
                for(var range:ranges.isJsonArray()?ranges.getAsJsonArray().asList():List.of(ranges)){
                    if(!range.isJsonPrimitive() || !range.getAsJsonPrimitive().isString())throw new IOException("Invalid "+rule+" range for "+declaration.getKey());
                    try{
                        if(net.fabricmc.loader.api.metadata.version.VersionPredicate.parse(range.getAsString()).test(net.fabricmc.loader.api.Version.parse(actual)))return true;
                    }catch(net.fabricmc.loader.api.VersionParsingException failure){throw new IOException("Invalid "+rule+" range for "+declaration.getKey()+": "+range,failure);}
                }
            }
        }
        return false;
    }
    private static boolean needs(JarFile jar,Set<String> provided,PlatformAbi light,java.util.function.Function<String,InputStream> resources)throws IOException{
        var meta=jar.getJarEntry("fabric.mod.json");if(meta==null)return false;
        boolean declared;
        try(var reader=new InputStreamReader(jar.getInputStream(meta),StandardCharsets.UTF_8)){
            var doc=JsonParser.parseReader(reader).getAsJsonObject();
            // Standalone modules also serve mods that link their public API without declaring it.
            // For an undeclared dependency require an actual missing public member in the official SDK.
            declared=List.of("depends","recommends","suggests").stream().map(doc::getAsJsonObject).filter(Objects::nonNull)
                .flatMap(deps->deps.keySet().stream()).anyMatch(id->id.equals("fabric") || id.equals("fabric-api") || Exports.moduleIds.contains(id));
            if (!declared && doc.has("jars")) {
                for(var child:doc.getAsJsonArray("jars")){
                    var entry=jar.getJarEntry(child.getAsJsonObject().get("file").getAsString());
                    if(entry==null)continue;
                    try(var nested=new ZipInputStream(jar.getInputStream(entry))){
                        for(ZipEntry e;(e=nested.getNextEntry())!=null;)if(e.getName().equals("fabric.mod.json")){
                            var nestedDoc=JsonParser.parseString(new String(nested.readNBytes(1024*1024),StandardCharsets.UTF_8)).getAsJsonObject();
                            declared=Exports.moduleIds.contains(nestedDoc.get("id").getAsString());break;
                        }
                    }
                    if(declared)break;
                }
            }
            if(!declared && conflictsWithBundle(doc))return false;
            if(doc.get("id").getAsString().startsWith("fabric-") && Exports.moduleIds.contains(doc.get("id").getAsString()))return false;
        }
        var checked=new HashSet<String>();var testedMembers=new HashSet<String>();
        PlatformAbi official=null;
        for(var it=jar.versionedStream().iterator();it.hasNext();){
            var entry=it.next();if(!entry.getName().endsWith(".class"))continue;
            try(var in=jar.getInputStream(entry)){
                var model=ClassFile.of().parse(in.readAllBytes());
                // Field/method declarations, signatures and annotations can name a Fabric type
                // without producing a CONSTANT_Class or CONSTANT_NameAndType entry.
                boolean[] headerDemand={false};
                if(declared)light.headers(model,reason->{
                    final String prefix="Unsupported platform type: ";
                    if(reason.startsWith(prefix)){
                        String module=Exports.owners.get(reason.substring(prefix.length()));
                        if(module!=null && !provided.contains(module))headerDemand[0]=true;
                    }
                    return true;
                });
                if(headerDemand[0])return true;
                for(var c:model.constantPool()){
                    if(declared && c instanceof ClassEntry cls && missing(cls.asInternalName(),provided,checked,light,resources))return true;
                    if(c instanceof MemberRefEntry ref){
                        var owner=ref.owner().asInternalName();var module=Exports.owners.get(owner);
                        if(module!=null && !provided.contains(module)){
                            var member=ref.name().stringValue();var signature=ref.type().stringValue();
                            if(testedMembers.add(owner+"."+member+signature) && !light.providesMember(owner,member,signature)){
                                if(official==null)official=survey();
                                if(official.providesMember(owner,member,signature))return true;
                            }
                        }
                    }
                    if(declared && c instanceof NameAndTypeEntry member){
                        var desc=member.type().stringValue();
                        for(int at=desc.indexOf("L"+PREFIX);at>=0;at=desc.indexOf("L"+PREFIX,at+1)){
                            int end=desc.indexOf(';',at);if(end>at && missing(desc.substring(at+1,end),provided,checked,light,resources))return true;
                        }
                    }
                }
            }
        }
        return false;
    }
    private static boolean missing(String name,Set<String> provided,Set<String> checked,PlatformAbi light,java.util.function.Function<String,InputStream> resources)throws IOException{
        if(!name.startsWith(PREFIX)||!checked.add(name))return false;
        var owner=Exports.owners.get(name);
        if(owner==null || provided.contains(owner))return false;
        try(var in=resources.apply(name+".class")){if(in==null)return true;}
        for(String parent:Exports.parents.getOrDefault(name,List.of()))if(!light.providesSupertype(name,parent))return true;
        return false;
    }
    private static final class Survey {
        private static java.lang.ref.SoftReference<Map<String,byte[]>> cache=new java.lang.ref.SoftReference<>(null);
        static synchronized Map<String,byte[]> classes(){
            var data=cache.get();
            if(data==null){data=read();cache=new java.lang.ref.SoftReference<>(data);}
            return data;
        }
        private static Map<String,byte[]> read(){
            var result=new HashMap<String,byte[]>();
            try(var zip=new ZipInputStream(mc.unity.bootstrap.RuntimeLibraries.resource(ARCHIVE))){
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
        var classes=Survey.classes();
        return new PlatformAbi(path->{
            var bytes=classes.get(path);
            return bytes==null?DOMAIN.getResourceAsStream(path):new ByteArrayInputStream(bytes);
        });
    }
    private FabricApiBundle(){}
}
