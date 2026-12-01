package net.minecraftforge.fml;
import java.util.Objects;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.fml.config.*;
public class ModLoadingContext {
    private static final ThreadLocal<ModLoadingContext> active = new ThreadLocal<>();
    private final BusGroup group;
    private final ModContainer container;
    protected ModLoadingContext(BusGroup group) {
        this.group=Objects.requireNonNull(group);
        this.container=new net.minecraftforge.fml.javafmlmod.FMLModContainer(group);
    }
    public <T extends Record> void registerExtensionPoint(Class<? extends IExtensionPoint<T>> type,java.util.function.Supplier<T> extension){
        container.registerExtensionPoint(type,extension);
    }
    public void registerDisplayTest(java.util.function.Supplier<IExtensionPoint.DisplayTest> test){registerExtensionPoint(IExtensionPoint.DisplayTest.class,test);}
    public ModContainer getContainer(){return container;}
    public ModContainer getActiveContainer(){return container;}
    public static ModLoadingContext get() {
        return Objects.requireNonNull(active.get(), "No active Forge mod constructor");
    }
    public static ModLoadingContext enter(ModLoadingContext next) {
        var previous = active.get();
        if (next == null)
            active.remove();
        else
            active.set(next);
        return previous;
    }
    public String getActiveNamespace() { return group.name(); }
    public void registerConfig(ModConfig.Type type, IConfigSpec<?> spec) {
        registerConfig(type, spec, group.name() + "-" + type.extension() + ".toml");
    }
    public void registerConfig(ModConfig.Type type, IConfigSpec<?> spec, String filename) {
        container.addConfig(new ModConfig(type, spec, container, filename));
    }
}
