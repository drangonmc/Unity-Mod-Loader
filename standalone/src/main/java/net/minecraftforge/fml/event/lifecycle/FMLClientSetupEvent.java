package net.minecraftforge.fml.event.lifecycle;
import java.util.*;
import java.util.concurrent.*;
import mc.unity.adapter.forge.CommandBus;
import net.minecraftforge.eventbus.api.bus.*;
public final class FMLClientSetupEvent {
    private static final Map<BusGroup, CommandBus<FMLClientSetupEvent>> buses = new LinkedHashMap<>();
    public static EventBus<FMLClientSetupEvent> getBus(BusGroup group) {
        return buses.computeIfAbsent(group, k -> new CommandBus<>());
    }
    private final java.util.concurrent.Executor queue;
    public FMLClientSetupEvent(){this(Runnable::run);}
    private FMLClientSetupEvent(java.util.concurrent.Executor queue){this.queue=queue;}
    public static void fire(BusGroup group,java.util.concurrent.Executor queue) {
        var bus=buses.get(group);
        if(bus!=null)bus.dispatch(new FMLClientSetupEvent(queue));
    }
    public CompletableFuture<Void> enqueueWork(Runnable work){return CompletableFuture.runAsync(work,queue);}
    public static void clear() {
        buses.values().forEach(CommandBus::clear);
        buses.clear();
    }
}
