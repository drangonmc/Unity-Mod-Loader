package net.minecraftforge.registries;
import java.util.*;
import java.util.function.*;
import net.minecraft.core.Registry;
import net.minecraft.resources.*;
import net.minecraftforge.eventbus.api.bus.*;
import net.minecraftforge.eventbus.api.event.MutableEvent;
import mc.unity.adapter.forge.CommandBus;
public final class RegisterEvent extends MutableEvent {
    private static final Map<BusGroup,CommandBus<RegisterEvent>> buses=new IdentityHashMap<>();
    private final Registry<?> registry;
    RegisterEvent(Registry<?> reg){registry=reg;}
    public static synchronized EventBus<RegisterEvent> getBus(BusGroup group){return buses.computeIfAbsent(group,k->new CommandBus<>());}
    public ResourceKey<? extends Registry<?>> getRegistryKey(){return registry.key();}
    @SuppressWarnings("unchecked") public <T> Registry<T> getVanillaRegistry(){return (Registry<T>)registry;}
    public <T>IForgeRegistry<T> getForgeRegistry(){return ForgeRegistries.view(this.<T>getVanillaRegistry());}
    public interface RegisterHelper<T> {
        void register(Identifier id,T value);
        default void register(ResourceKey<T> key,T value){register(key.identifier(),value);}
    }
    public <T> void register(ResourceKey<? extends Registry<T>> key,Identifier id,Supplier<T> value){if(key.equals(registry.key()))bind(id,value.get());}
    public <T> void register(ResourceKey<? extends Registry<T>> key,Consumer<RegisterHelper<T>> consumer){if(key.equals(registry.key()))consumer.accept(this::bind);}
    private <T> void bind(Identifier id,T value){
        Registry.register(this.<T>getVanillaRegistry(),id,value);
        mc.unity.runtime.Platforms.registeredForgeBlock(registry,id);
    }
    public static void fire(net.minecraftforge.fml.ModLoadingContext ctx,Registry<?> registry){
        var bus=buses.get(ctx.getActiveContainer().getModBusGroup());if(bus==null||bus.empty())return;
        int size=registry.size();var old=net.minecraftforge.fml.ModLoadingContext.enter(ctx);
        try{bus.dispatch(new RegisterEvent(registry));}finally{net.minecraftforge.fml.ModLoadingContext.enter(old);}
        if(size!=registry.size())mc.unity.core.Content.include(ctx.getActiveNamespace());
    }
    public static synchronized void clear(){buses.clear();}
}
