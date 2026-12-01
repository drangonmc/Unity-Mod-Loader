package qa.unity46;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.InterModComms;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.InterModEnqueueEvent;
@Mod("unity46sender")
public final class Producer {
    public Producer(IEventBus bus){
        bus.addListener(InterModEnqueueEvent.class,e->{
            if(!InterModComms.sendTo("unity46checks","first",()->"A"))throw new AssertionError("missing recipient");
            e.enqueueWork(()->InterModComms.sendTo("unity46checks","second",()->"B"));
        });
    }
}

