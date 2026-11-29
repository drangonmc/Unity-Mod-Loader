package net.minecraftforge.fml.event.lifecycle;
import java.util.*;
import mc.unity.adapter.forge.CommandBus;
import net.minecraftforge.fml.*;
import net.minecraftforge.eventbus.api.bus.*;
import net.minecraftforge.eventbus.api.event.characteristic.SelfDestructing;

public final class FMLCommonSetupEvent extends ParallelDispatchEvent implements SelfDestructing {
    private static final Map<BusGroup,CommandBus<FMLCommonSetupEvent>> buses=new IdentityHashMap<>();
    public FMLCommonSetupEvent(ModContainer container,ModLoadingStage stage){super(container,stage);}
    public static synchronized EventBus<FMLCommonSetupEvent> getBus(BusGroup group){return buses.computeIfAbsent(group,k->new CommandBus<>());}
    public static void fire(List<? extends ModLoadingContext> mods){dispatch(mods,buses,ModLoadingStage.COMMON_SETUP,FMLCommonSetupEvent::new);}
    static <T extends ParallelDispatchEvent> void dispatch(List<? extends ModLoadingContext> mods,Map<BusGroup,CommandBus<T>> stageBuses,ModLoadingStage stage,
            java.util.function.BiFunction<ModContainer,ModLoadingStage,T> factory){
        var queue=new WorkQueue();
        var active=new ArrayList<T>();
        try{
            for(var context:mods){
                var container=context.getActiveContainer();
                var bus=stageBuses.get(container.getModBusGroup());
                if(bus==null || bus.empty())continue;
                var event=factory.apply(container,stage);
                active.add(event);
                event.bind(context,queue);
                scoped(context,()->bus.dispatch(event));
            }
            queue.drain();
        }catch(RuntimeException|Error failure){
            queue.abort(failure);throw failure;
        }finally{active.forEach(e->e.bind(null,null));stageBuses.values().forEach(CommandBus::clear);stageBuses.clear();}
    }
    private static void scoped(ModLoadingContext context,Runnable action){
        var previous=ModLoadingContext.enter(context);
        try{action.run();}finally{ModLoadingContext.enter(previous);}
    }
    public static synchronized void clear(){buses.values().forEach(CommandBus::clear);buses.clear();}
}
