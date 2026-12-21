package mc.unity.adapter.fabric;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import net.fabricmc.fabric.api.event.Event;

/** A Fabric invoker and the game hook observe the same registrations during one session. */
public abstract class LightEvent<T> extends Event<T> {
    private static final Set<LightEvent<?>> events=Collections.newSetFromMap(new WeakHashMap<>());
    private final Class<T> callbackType;
    private final Function<List<T>,T> compose;
    private Event<T> ordered;
    private boolean attached;
    protected LightEvent(Class<T> type,Function<List<T>,T> compose){
        this.callbackType=type;
        this.compose=compose;
        reset();
        synchronized(events){events.add(this);}
    }
    private synchronized void reset(){
        ordered=net.fabricmc.fabric.api.event.EventFactory.createArrayBacked(callbackType,array->compose.apply(Arrays.asList(array)));
        // The adapter retains one dispatcher per session. The Fabric event supplies upstream phase ordering.
        invoker=compose.apply(new AbstractList<T>(){
            public int size(){return 1;}
            public T get(int index){if(index!=0)throw new IndexOutOfBoundsException(index);return ordered.invoker();}
        });
        attached=false;
    }
    public final void register(T cb){register(Event.DEFAULT_PHASE,cb);}
    public final synchronized void register(net.minecraft.resources.Identifier phase,T cb){
        ordered.register(phase,Objects.requireNonNull(cb));
        if(!attached){attach(invoker);attached=true;}
    }
    public final synchronized void addPhaseOrdering(net.minecraft.resources.Identifier first, net.minecraft.resources.Identifier second){
        ordered.addPhaseOrdering(first,second);
    }
    protected abstract void attach(T cb);
    public static void clearAll(){
        synchronized(events){for(var event:events)event.reset();}
    }
}
