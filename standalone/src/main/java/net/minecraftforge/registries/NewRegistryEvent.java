package net.minecraftforge.registries;
import java.util.*;
import java.util.function.*;
import mc.unity.adapter.forge.CommandBus;
import net.minecraftforge.eventbus.api.bus.EventBus;
import net.minecraftforge.eventbus.api.event.MutableEvent;
public final class NewRegistryEvent extends MutableEvent {
    public static final EventBus<NewRegistryEvent> BUS=new CommandBus<>();
    private final List<Runnable> pending=new ArrayList<>();
    public <T> Supplier<IForgeRegistry<T>> create(RegistryBuilder<T> builder){return create(builder,r->{});}
    public <T> Supplier<IForgeRegistry<T>> create(RegistryBuilder<T> builder,Consumer<IForgeRegistry<T>> callback){
        var future=new java.util.concurrent.atomic.AtomicReference<IForgeRegistry<T>>();
        pending.add(()->{var registry=builder.build();future.set(registry);callback.accept(registry);});
        return future::get;
    }
    public static void fire(){
        var bus=(CommandBus<NewRegistryEvent>)BUS;
        if(bus.empty())return;
        var event=new NewRegistryEvent();bus.dispatch(event);event.pending.forEach(Runnable::run);
    }
}
