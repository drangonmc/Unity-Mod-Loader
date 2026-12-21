package net.minecraftforge.fml;
import mc.unity.runtime.Platforms;
import mc.unity.adapter.fabric.LoaderView;
import net.minecraftforge.forgespi.language.*;
import net.minecraftforge.forgespi.locating.IModFile;
import org.apache.maven.artifact.versioning.*;
import java.util.*;
import java.nio.file.Path;

public final class ModList {
    private static final Map<String,Map<String,Object>> configs=new LinkedHashMap<>();
    private static final Map<String,String> issueTrackers = new HashMap<>();
    public static synchronized Optional<String> issueTracker(String id){return Optional.ofNullable(issueTrackers.get(id));}
    private static List<ModFileScanData> scanData;
    public static synchronized List<ModFileScanData> getAllScanData(){
        if(scanData==null)scanData=files.values().stream().map(file->mc.unity.adapter.forge.ScanMetadata.read(file.path,file)).toList();
        return scanData;
    }
    private static final Map<String,Info> infos=new LinkedHashMap<>();
    private static final Map<Path,FileInfo> files=new LinkedHashMap<>();
    private static final Map<String,ModContainer> containers=new LinkedHashMap<>();
    private record Info(String getModId,String getDisplayName,String getDescription,ArtifactVersion getVersion,FileInfo getOwningFile) implements IModInfo{
        public String getNamespace(){return getModId;}
    }
    private static final class FileInfo implements IModFileInfo,IModFile {
        private final Path path;private final List<IModInfo> mods=new ArrayList<>();
        private String license;
        private final Map<String,Integer> positions=new HashMap<>();
        FileInfo(Path path,String id){
            this.path=path;
            var doc=documents.get(id);
            if(doc!=null && doc.getRaw("mods") instanceof List<?> entries){
                for(var entry:entries)if(entry instanceof com.electronwill.nightconfig.core.UnmodifiableConfig table)
                    positions.put(table.get("modId"),positions.size());
            }
        }
        void add(Info info){
            int order=positions.getOrDefault(info.getModId(),Integer.MAX_VALUE);
            int at=mods.size();
            while(at>0 && positions.getOrDefault(mods.get(at-1).getModId(),Integer.MAX_VALUE)>order)at--;
            mods.add(at,info);
        }
        public String getLicense(){return license;}
        public List<IModInfo> getMods(){return List.copyOf(mods);}
        public IModFile getFile(){return this;}
        public IModFileInfo getModFileInfo(){return this;}
        public Path getFilePath(){return path;}
        public Path findResource(String... segments){
            var mod=LoaderView.INSTANCE.getModContainer(mods.getFirst().getModId()).orElseThrow();
            var root=mod.getRootPaths().getFirst();var at=root;
            for(var part:segments)at=at.resolve(part);
            at=at.normalize();if(!at.startsWith(root))throw new IllegalArgumentException("Resource outside mod file");
            return at;
        }
    }
    public static synchronized void register(String id,String title,String description,String version,Path path,ModContainer container,String license,String issueTracker){
        if(issueTracker!=null)issueTrackers.put(id,issueTracker);
        var file=files.computeIfAbsent(path.toAbsolutePath().normalize(),filePath->new FileInfo(filePath,id));
        file.license=license;
        var info=new Info(id,title,description,new DefaultArtifactVersion(version),file);
        infos.put(id,info);file.add(info);containers.put(id,container);
    }
    public static synchronized void config(String id,Map<String,Object> data){configs.put(id,data);}
    private static final Map<String,com.electronwill.nightconfig.core.UnmodifiableConfig> documents=new HashMap<>();
    public static synchronized void document(String id, com.electronwill.nightconfig.core.UnmodifiableConfig doc){documents.put(id,doc);}
    public static synchronized <T> Optional<T> fileConfig(String id,String... parts){var doc=documents.get(id);return doc==null?Optional.empty():doc.getOptional(List.of(parts));}
    public static synchronized <T> Optional<T> configValue(String id,String... parts){
        Object node=configs.get(id);
        for(String part:parts){
            if(node instanceof Map<?,?> map)node=map.get(part);
            else if(node instanceof com.electronwill.nightconfig.core.UnmodifiableConfig config)node=config.get(List.of(part));
            else return Optional.empty();
        }
        @SuppressWarnings("unchecked") T result=(T)node;
        return Optional.ofNullable(result);
    }
    private static final Map<Object, ModContainer> instances = new IdentityHashMap<>();
    public static synchronized void bindInstance(Object instance, ModContainer container) { instances.put(instance,container); }
    public static synchronized Optional<ModContainer> getModContainerByObject(Object instance) { return Optional.ofNullable(instances.get(instance)); }
    public static synchronized void clear(){documents.clear();scanData=null;instances.clear();issueTrackers.clear();configs.clear();infos.clear();files.clear();containers.clear();}
    static synchronized IModInfo info(String id){return Objects.requireNonNull(infos.get(id),"Unknown mod "+id);}
    public static List<IModInfo> getMods(){return List.copyOf(infos.values());}
    public static List<IModFileInfo> getModFiles(){return List.copyOf(files.values());}
    public static <T> java.util.stream.Stream<T> applyForEachModContainer(java.util.function.Function<ModContainer,T> action){
        return containers.values().stream().map(action);
    }
    public static IModFileInfo getModFileById(String id){var info=infos.get(id);return info==null?null:info.getOwningFile();}
    public static Optional<? extends ModContainer> getModContainerById(String id){return Optional.ofNullable(containers.get(id));}
    public static boolean isLoaded(String id){return Platforms.present(id);}
}
