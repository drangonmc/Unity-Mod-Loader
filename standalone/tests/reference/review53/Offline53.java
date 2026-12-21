package qa.unity53;
import java.nio.file.*;
import java.lang.reflect.Field;
import java.util.*;
import mc.unity.adapter.common.NestedArchives;
import net.neoforged.fml.ModList;
import net.neoforged.fml.ModContainer;
import mc.unity.adapter.neoforge.NeoBus;

/** Reset and rebind in the same JVM; resolve the graph whose first, bundle-less solve has no solution. */
public final class Offline53 {
    public static void main(String[] args)throws Exception{
        var container=new ModContainer("test53",new NeoBus("test53"),"Test","");
        ModList.bind(Map.of("test53",container));
        var list=ModList.get();
        if(list.getModContainerById("test53").isEmpty())throw new AssertionError();
        list.getAllScanData();
        ModList.clear();
        for(String name:List.of("containers","scans","allScans")){
            Field field=ModList.class.getDeclaredField(name);field.setAccessible(true);Object value=field.get(null);
            if(value!=null&&(!(value instanceof Map<?,?> m)||!m.isEmpty()))throw new AssertionError("retained "+name);
        }
        ModList.bind(Map.of("second",new ModContainer("second",new NeoBus("second"),"Second","")));
        if(list.isLoaded("test53")||list.getModContainerById("second").isEmpty())throw new AssertionError("stale session");ModList.clear();
        System.out.println("PASS NeoForge ModList clears all three roots and rebinds");
        try(var graph=NestedArchives.resolve(Path.of(args[0]),true)){
            if(!graph.officialFabricApi())throw new AssertionError("No compatible baseline after failed initial solve");
            var files=graph.files();int full=0;
            for(var file:files)try(var jar=new java.util.jar.JarFile(file.toFile())){
                var meta=NestedArchives.json(jar,"fabric.mod.json");if(meta==null)continue;
                if(meta.get("id").getAsString().equals("fabric-api-base")){
                    if(!meta.get("version").getAsString().startsWith("2."))throw new AssertionError("Incompatible candidate selected");
                    full++;
                }
            }
            if(full!=1)throw new AssertionError("Multiple baseline providers");
        }
        System.out.println("PASS nested child constraint selects matching bundled module");
    }
}
