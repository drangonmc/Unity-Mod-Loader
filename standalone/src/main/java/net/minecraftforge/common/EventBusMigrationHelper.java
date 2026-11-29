package net.minecraftforge.common;
import java.lang.invoke.MethodHandles;
import java.util.Collection;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.eventbus.api.listener.EventListener;
public final class EventBusMigrationHelper {
    public static final EventBusMigrationHelper INSTANCE=new EventBusMigrationHelper(BusGroup.DEFAULT);
    private final BusGroup group;
    public EventBusMigrationHelper(BusGroup group){this.group=group;}
    public String name(){return group.name();}
    public Collection<EventListener> register(Class<?> type){return register(lookup(type),type);}
    public Collection<EventListener> register(Object object){return register(lookup(object.getClass()),object);}
    public Collection<EventListener> register(MethodHandles.Lookup lookup,Class<?> type){return group.register(lookup,type);}
    public Collection<EventListener> register(MethodHandles.Lookup lookup,Object object){return group.register(lookup,object);}
    public void unregister(Collection<EventListener> listeners){group.unregister(listeners);}
    private static MethodHandles.Lookup lookup(Class<?> type){
        try{return MethodHandles.privateLookupIn(type,MethodHandles.lookup());}catch(IllegalAccessException e){throw new IllegalArgumentException(type.getName(),e);}
    }
}
