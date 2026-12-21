package mc.unity.adapter.fabric;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import net.fabricmc.fabric.api.event.Event;

/** A Fabric invoker and the game hook observe the same registrations during one session. */
public abstract class LightEvent<T> extends Event<T> {
    private static final Set<LightEvent<?>> events=Collections.newSetFromMap(new WeakHashMap<>());
    private final List<T> listeners=new CopyOnWriteArrayList<>();
    protected LightEvent(Function<List<T>,T> compose){
        invoker=compose.apply(Collections.unmodifiableList(listeners));
        synchronized(events){events.add(this);}
    }
    public final void register(T cb){attach(Objects.requireNonNull(cb));listeners.add(cb);}
    protected abstract void attach(T cb);
    public static void clearAll(){synchronized(events){for(var event:events)event.listeners.clear();}}
}
