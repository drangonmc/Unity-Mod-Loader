package mc.unity.adapter.neoforge;

import java.nio.file.*;
import java.util.*;
import mc.unity.adapter.Entry;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforgespi.language.*;

/** The built-in Java language uses the same container construction hook as discovered languages. */
public final class JavaLanguage implements IModLanguageLoader {
    private final Map<String,Entry> entries;
    private final ClassLoader loader;
    public JavaLanguage(Map<String,Entry> entries,ClassLoader loader){this.entries=Map.copyOf(entries);this.loader=loader;}
    public String name(){return "javafml";}
    public String version(){return "11.0.16";}
    public ModContainer loadMod(IModInfo info,ModFileScanData scan,ModuleLayer layer){
        return container(info);
    }
    public ModContainer container(IModInfo info) {
        var entry=Objects.requireNonNull(entries.get(info.getModId()));
        return new ModContainer(info){
            protected void constructMod(){
                for(String name:entry.classes())try{
                    var type=Class.forName(name,false,loader);
                    if(type.getClassLoader()!=loader || !Files.isSameFile(entry.file(),Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI())))
                        throw new IllegalStateException("Foreign entrypoint "+name);
                    var ctor=NeoAdapter.constructor(type);
                    var args=new ArrayList<Object>();
                    for(var arg:ctor.getParameterTypes()){
                        if(arg==net.neoforged.bus.api.IEventBus.class)args.add(getEventBus());
                        else if(arg==ModContainer.class)args.add(this);
                        else if(arg==net.neoforged.api.distmarker.Dist.class)args.add(net.neoforged.fml.loading.FMLEnvironment.getDist());
                        else throw new IllegalStateException("Unsupported constructor argument "+arg);
                    }
                    ctor.newInstance(args.toArray());
                }catch(java.lang.reflect.InvocationTargetException e){
                    var failure=e.getCause();
                    if(failure instanceof Error error)throw error;
                    if(failure instanceof RuntimeException error)throw error;
                    throw new IllegalStateException("Constructing "+name,failure);
                }catch(Exception e){throw new IllegalStateException("Constructing "+name,e);}
            }
        };
    }
}
