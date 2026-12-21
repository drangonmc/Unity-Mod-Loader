package net.neoforged.fml;
import net.neoforged.bus.api.IEventBus;
public class ModContainer {
    protected final String modId;
    protected final String namespace;
    private final IEventBus bus;
    protected final net.neoforged.neoforgespi.language.IModInfo modInfo;
    protected final java.util.Map<Class<?>,java.util.function.Supplier<?>> extensionPoints = new java.util.concurrent.ConcurrentHashMap<>();
    public ModContainer(String id, IEventBus bus) {this(id,bus,id,"");}
    public ModContainer(String id, IEventBus bus,String title,String summary) {this(id,bus,title,summary,id.equals("minecraft")?"26.2":"0");}
    public ModContainer(String id,IEventBus bus,String title,String summary,String version) {
        modInfo=new net.neoforged.neoforgespi.language.IModInfo(){
            private final org.apache.maven.artifact.versioning.ArtifactVersion value=new org.apache.maven.artifact.versioning.DefaultArtifactVersion(version);
            public org.apache.maven.artifact.versioning.ArtifactVersion getVersion(){return value;}
            public String getModId(){return id;}
            public String getDisplayName(){return title;}
            public String getDescription(){return summary;}
        };
        this.modId = id;
        this.namespace=id;
        this.bus = bus;
    }
    public ModContainer(net.neoforged.neoforgespi.language.IModInfo info) {
        modInfo=java.util.Objects.requireNonNull(info);
        modId=info.getModId();
        namespace=info.getNamespace();
        bus=new mc.unity.adapter.neoforge.NeoBus(modId);
    }
    protected void constructMod() {}
    public final void unityConstructMod() { constructMod(); }
    public String getModId() {
        return modId;
    }
    public net.neoforged.neoforgespi.language.IModInfo getModInfo() {return modInfo;}
    public <T extends IExtensionPoint> void registerExtensionPoint(Class<T> key,T value) { registerExtensionPoint(key,(java.util.function.Supplier<T>)()->value); }
    public <T extends IExtensionPoint> void registerExtensionPoint(Class<T> key,java.util.function.Supplier<T> value) {
        if(extensionPoints.putIfAbsent(key,value)!=null) throw new IllegalArgumentException("Duplicate extension "+key);
    }
    public <T extends IExtensionPoint> java.util.Optional<T> getCustomExtension(Class<T> key) {
        var supplier=extensionPoints.get(key); return supplier==null ? java.util.Optional.empty() : java.util.Optional.of(key.cast(supplier.get()));
    }
    public String getNamespace() { return namespace; }
    public void registerConfig(net.neoforged.fml.config.ModConfig.Type type, net.neoforged.fml.config.IConfigSpec spec, String filename) {
        net.neoforged.fml.config.ModConfigs.register(this,type,spec,filename);
    }
    public void registerConfig(net.neoforged.fml.config.ModConfig.Type type, net.neoforged.fml.config.IConfigSpec spec) {
        registerConfig(type,spec,modId+"-"+type.extension()+".toml");
    }
    public final <T extends net.neoforged.bus.api.Event & net.neoforged.fml.event.IModBusEvent> void acceptEvent(T event) { unityPost(event); }
    public final <T extends net.neoforged.bus.api.Event & net.neoforged.fml.event.IModBusEvent> void acceptEvent(net.neoforged.bus.api.EventPriority priority,T event) {
        var target=getEventBus();if(target!=null)target.post(priority,event);
    }
    public final void unityPost(net.neoforged.bus.api.Event event) {
        var target=getEventBus();if(target!=null)target.post(event);
    }
    public IEventBus getEventBus() {
        return bus;
    }
}
