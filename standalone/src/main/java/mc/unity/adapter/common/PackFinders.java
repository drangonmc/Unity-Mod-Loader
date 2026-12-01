package mc.unity.adapter.common;
import java.util.*;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.*;
import mc.unity.runtime.Platforms;

public final class PackFinders {
    public interface Target {void addPackFinder(RepositorySource source);}
    public static void attach(PackRepository repository,PackType type,boolean trusted){
        ((Target)(Object)repository).addPackFinder(new RepositorySource(){
            private volatile List<RepositorySource> delegates;
            private synchronized List<RepositorySource> initialize(){
                if(delegates!=null)return delegates;
                if(!Platforms.available())return List.of();
                var entries=new ArrayList<RepositorySource>();
                var forge=net.minecraftforge.event.AddPackFindersEvent.BUS;
                if(forge.hasListeners())forge.post(new net.minecraftforge.event.AddPackFindersEvent(type,entries::add));
                Platforms.modEvent(new net.neoforged.neoforge.event.AddPackFindersEvent(type,entries::add,trusted));
                return delegates=List.copyOf(entries);
            }
            public void loadPacks(java.util.function.Consumer<Pack> output){
                var sources=delegates;if(sources==null)sources=initialize();
                for(var source:sources)source.loadPacks(output);
            }
        });
    }
}
