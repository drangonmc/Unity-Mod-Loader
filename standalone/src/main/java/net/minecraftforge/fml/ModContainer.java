package net.minecraftforge.fml;
import java.util.Objects;
import net.minecraftforge.eventbus.api.bus.BusGroup;

public abstract class ModContainer {
    private final BusGroup group;
    private final java.util.EnumMap<net.minecraftforge.fml.config.ModConfig.Type,net.minecraftforge.fml.config.ModConfig> configs=new java.util.EnumMap<>(net.minecraftforge.fml.config.ModConfig.Type.class);
    public void addConfig(net.minecraftforge.fml.config.ModConfig config){configs.put(config.getType(),config);}
    private final java.util.Map<Class<?>,java.util.function.Supplier<?>> extensions=new java.util.concurrent.ConcurrentHashMap<>();
    public <T extends Record> void registerExtensionPoint(Class<? extends IExtensionPoint<T>> type,java.util.function.Supplier<T> extension){
        extensions.put(Objects.requireNonNull(type),Objects.requireNonNull(extension));
    }
    @SuppressWarnings("unchecked")
    public <T extends Record> java.util.Optional<T> getCustomExtension(Class<? extends IExtensionPoint<T>> type){
        var supplier=extensions.get(type);
        return supplier==null?java.util.Optional.empty():java.util.Optional.ofNullable((T)supplier.get());
    }
    public net.minecraftforge.forgespi.language.IModInfo getModInfo(){return ModList.info(getModId());}
    protected ModContainer(BusGroup group){this.group=Objects.requireNonNull(group);}
    public final String getModId(){return group.name();}
    public BusGroup getModBusGroup(){return group;}
}
