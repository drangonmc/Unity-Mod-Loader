package net.minecraftforge.fml.event.lifecycle;
import java.util.*;
import mc.unity.adapter.forge.CommandBus;
import net.minecraftforge.fml.*;
import net.minecraftforge.eventbus.api.bus.*;
import net.minecraftforge.eventbus.api.event.characteristic.SelfDestructing;

public final class FMLConstructModEvent extends ParallelDispatchEvent implements SelfDestructing {
    private static final Map<BusGroup,CommandBus<FMLConstructModEvent>> buses=new IdentityHashMap<>();
    public FMLConstructModEvent(ModContainer container,ModLoadingStage stage){super(container,stage);}
    public static synchronized EventBus<FMLConstructModEvent> getBus(BusGroup group){return buses.computeIfAbsent(group,k->new CommandBus<>());}
    public static void fire(List<? extends ModLoadingContext> mods){
        var queue=new WorkQueue();
        var active=new ArrayList<FMLConstructModEvent>();
        try{
            for(var context:mods){
                var container=context.getActiveContainer();
                var bus=buses.get(container.getModBusGroup());
                if(bus==null || bus.empty())continue;
                var event=new FMLConstructModEvent(container,ModLoadingStage.CONSTRUCT);
                active.add(event);
                event.bind(context,queue);
                scoped(context,()->bus.dispatch(event));
            }
            queue.drain();
        }catch(RuntimeException|Error failure){
            queue.abort(failure);throw failure;
        }finally{active.forEach(e->e.bind(null,null));clear();}
    }
    private static void scoped(ModLoadingContext context,Runnable action){
        var previous=ModLoadingContext.enter(context);
        try{action.run();}finally{ModLoadingContext.enter(previous);}
    }
    public static synchronized void clear(){buses.values().forEach(CommandBus::clear);buses.clear();}
}
