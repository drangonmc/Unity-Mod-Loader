package qa.review62;
import java.lang.invoke.MethodHandles;
import java.util.*;
import net.minecraftforge.eventbus.api.bus.*;
import net.minecraftforge.eventbus.api.event.MutableEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;

public final class BusProbe {
    public static final class ProbeEvent extends MutableEvent {
        public static final CancellableEventBus<ProbeEvent> BUS=CancellableEventBus.create(ProbeEvent.class);
    }
    private final List<String> trace=new ArrayList<>();
    @SubscribeEvent(priority=8) public void start(ProbeEvent event){trace.add("observe");}
    @SubscribeEvent(priority=4) public boolean cancel(ProbeEvent event){trace.add("veto");return true;}
    @SubscribeEvent(priority=Byte.MIN_VALUE) public void record(ProbeEvent event,boolean cancelled){trace.add("monitor="+cancelled);}
    public static void main(String[] args){
        var owner=new BusProbe();var handlers=BusGroup.DEFAULT.register(MethodHandles.lookup(),owner);
        if (!ProbeEvent.BUS.post(new ProbeEvent()) || !owner.trace.equals(List.of("observe","veto","monitor=true")))
            throw new AssertionError(owner.trace);
        BusGroup.DEFAULT.unregister(handlers);
        if (ProbeEvent.BUS.post(new ProbeEvent()) || owner.trace.size()!=3) throw new AssertionError("unregister");
        System.out.println("BUS62 observe,veto,monitor=true unregistered=true");
    }
}
