package net.neoforged.fml;
import java.util.*;
import net.neoforged.neoforgespi.language.IModInfo;
public final class ModList {
    private static final ModList INSTANCE = new ModList();
    private static final Map<java.nio.file.Path,net.neoforged.neoforgespi.language.ModFileScanData> scans=new LinkedHashMap<>();
    private static List<net.neoforged.neoforgespi.language.ModFileScanData> allScans;
    private static volatile Map<String, ModContainer> containers = Map.of();
    public static ModList get() { return INSTANCE; }
    public static synchronized void bind(Map<String, ModContainer> mods) {
        var next = new LinkedHashMap<>(mods);
        next.putIfAbsent("minecraft", new ModContainer("minecraft", new mc.unity.adapter.neoforge.NeoBus("minecraft"), "Minecraft", ""));
        containers = Collections.unmodifiableMap(next);
        scans.clear();allScans=null;
    }
    public static synchronized void clear(){
        containers=Map.of();scans.clear();allScans=null;
        net.neoforged.neoforgespi.locating.ForgeFeature.unityReset();
    }
    public void forEachModInOrder(java.util.function.Consumer<ModContainer> visitor){containers.values().forEach(visitor);}
    public List<ModContainer> getSortedMods(){return List.copyOf(containers.values());}
    public List<net.neoforged.neoforgespi.language.IModFileInfo> getModFiles(){
        return List.copyOf(net.neoforged.fml.loading.LoadingModList.get().getModFiles());
    }
    public List<net.neoforged.neoforgespi.language.ModFileScanData> getAllScanData(){
        synchronized(ModList.class){
            if(allScans==null)allScans=getModFiles().stream().map(info->scan(info)).toList();
            return allScans;
        }
    }
    public static synchronized net.neoforged.neoforgespi.language.ModFileScanData scan(net.neoforged.neoforgespi.language.IModFileInfo info){
        var file=info.getFile().getFilePath();
        return scans.computeIfAbsent(file,path->{
            var data=new net.neoforged.neoforgespi.language.ModFileScanData(); data.addModFileInfo(info);
            try(var jar=new java.util.jar.JarFile(path.toFile(),true,java.util.jar.JarFile.OPEN_READ,Runtime.version())){
                for(var it=jar.versionedStream().iterator();it.hasNext();){
                    var member=it.next();if(!member.getName().endsWith(".class")||member.getName().endsWith("module-info.class"))continue;
                    var visitor=new net.neoforged.fml.loading.modscan.ModClassVisitor();
                    try(var input=jar.getInputStream(member)){
                        new org.objectweb.asm.ClassReader(input).accept(visitor,org.objectweb.asm.ClassReader.SKIP_CODE|org.objectweb.asm.ClassReader.SKIP_DEBUG|org.objectweb.asm.ClassReader.SKIP_FRAMES);
                    }
                    visitor.buildData(data.getClasses(),data.getAnnotations());
                }
            }catch(java.io.IOException e){throw new java.io.UncheckedIOException("Reading scan metadata from "+path,e);}
            return data;
        });
    }
    public Optional<ModContainer> getModContainerById(String id) {
        return Optional.ofNullable(containers.get(id));
    }
    public List<IModInfo> getMods() {
        return containers.values().stream().map(ModContainer::getModInfo).toList();
    }
    public net.neoforged.neoforgespi.language.IModFileInfo getModFileById(String id) {
        return net.neoforged.fml.loading.LoadingModList.get().getModFileById(id);
    }
    public int size() { return containers.size(); }
    public boolean isLoaded(String id) { return mc.unity.runtime.Platforms.present(id); }
}
