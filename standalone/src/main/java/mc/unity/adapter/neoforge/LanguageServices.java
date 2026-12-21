package mc.unity.adapter.neoforge;

import java.io.IOException;
import java.util.*;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModLoadingIssue;
import net.neoforged.fml.ModLoadingException;
import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.neoforgespi.language.IModLanguageLoader;
import mc.unity.adapter.Entry;
import mc.unity.adapter.common.FmlDescriptor;

public final class LanguageServices {
    private LanguageServices() {}
    public static void load(Map<String,FmlDescriptor.Language> requests,List<Entry> ordered,
            Map<String,ModContainer> containers, Map<String,IModLanguageLoader> providers, ModuleLayer layer, ClassLoader loader) throws IOException {
        if(requests.isEmpty())return;
        var services=new TreeMap<String,IModLanguageLoader>();
        var defined=new HashSet<Class<?>>();
        try {
            for(var discovery:List.of(ServiceLoader.load(layer,IModLanguageLoader.class),ServiceLoader.load(IModLanguageLoader.class,loader))){
                for(var it=discovery.stream().iterator();it.hasNext();){
                    var ref=it.next();var type=ref.type();
                    if(type.getClassLoader()!=loader || !defined.add(type))continue;
                    var provider=ref.get();
                    var name=Objects.requireNonNull(provider.name(),"Language name");
                    if(name.isBlank() || name.equals("javafml") || services.putIfAbsent(name,provider)!=null)
                        throw new IOException("Duplicate or reserved FML language "+name+" from "+type.getName());
                }
            }
        }catch(ServiceConfigurationError failure){throw new IOException("Discovering NeoForge language providers",failure);}
        // Resolve every language before invoking providers, including lookup of sibling file metadata.
        for(var entry:ordered){
            var request=requests.get(entry.id());if(request==null)continue;
            var provider=services.get(request.name());
            if(provider==null)throw new IOException(entry.file().getFileName()+" requires missing FML language "+request.name());
            if(request.range()!=null&&!FmlDescriptor.inRange(provider.version(),request.range()))
                throw new IOException(entry.file().getFileName()+" requires "+request.name()+" "+request.range()+", found "+provider.version());
            providers.put(entry.id(),provider);
        }
        record Group(IModLanguageLoader provider,net.neoforged.neoforgespi.locating.IModFile file,List<ModContainer> mods){}
        var groups=new LinkedHashMap<java.nio.file.Path,Group>();
        for(var entry:ordered){
            var provider=providers.get(entry.id());
            if(provider==null)continue;
            var file=LoadingModList.get().getModFileById(entry.id());
            var info=file.getMods().stream().filter(m->m.getModId().equals(entry.id())).findFirst().orElseThrow();
            var group=groups.computeIfAbsent(entry.file(),ignored->new Group(provider,file.getFile(),new ArrayList<>()));
            var built=provider.loadMod(info,group.file().getScanResult(),layer);
            if(built==null || !entry.id().equals(built.getModId()))throw new IOException("Invalid container from "+provider.name()+" for "+entry.id());
            containers.put(entry.id(),built);group.mods().add(built);
            var bus=built.getEventBus();
            if(bus!=null && !(bus instanceof NeoBus)){
                var relay=new NeoBus(entry.id());
                relay.addListener(net.neoforged.neoforge.registries.RegisterEvent.class,bus::post);
                relay.addListener(net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent.class,bus::post);
                relay.addListener(net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent.class,bus::post);
                relay.addListener(net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent.class,bus::post);
                if(net.neoforged.fml.loading.FMLEnvironment.getDist().isClient())
                    relay.addListener(net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent.class,bus::post);
            }
        }
        var errors=new ArrayList<ModLoadingIssue>();
        for(var group:groups.values())group.provider().validate(group.file(),List.copyOf(group.mods()),issue->{
            if(issue.severity()==ModLoadingIssue.Severity.ERROR)errors.add(issue);
            else com.mojang.logging.LogUtils.getLogger().warn("Language validation: {}",issue);
        });
        if(!errors.isEmpty())throw new ModLoadingException(errors);
    }
}
