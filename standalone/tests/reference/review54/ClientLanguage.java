package qa.language54;
import java.util.*;
import net.neoforged.fml.*;
import net.neoforged.neoforgespi.language.*;
import net.neoforged.bus.api.*;
import net.neoforged.fml.event.IModBusEvent;

public final class ClientLanguage implements IModLanguageLoader {
    public String name(){return "client-events-witness";}
    public String version(){return "1.0";}
    public ModContainer loadMod(IModInfo info,ModFileScanData scan,ModuleLayer layer){
        if(info.getModId().equals("dataonly"))return new ModContainer(info){
            public IEventBus getEventBus(){return null;}
            protected void constructMod(){System.out.println("U54 NULL BUS constructed");}
        };
        return new ModContainer(info){
            final IEventBus bus=BusBuilder.builder().markerType(IModBusEvent.class).allowPerPhasePost().build();
            public IEventBus getEventBus(){return bus;}
            protected void constructMod(){
                try {Class.forName(layer.findModule(info.getOwningFile().getFile().getId()).orElseThrow(),"qa.target54.CommonChecks")
                    .getMethod("start",IEventBus.class).invoke(null,bus);}
                catch(ReflectiveOperationException error){throw new IllegalStateException(error);}
                if(net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()){
                    try {
                        Class<?> type=Class.forName(layer.findModule(info.getOwningFile().getFile().getId()).orElseThrow(),"qa.target54.ClientMod");
                        type.getMethod("start",IEventBus.class).invoke(null,bus);
                    }catch(ReflectiveOperationException ex){throw new IllegalStateException(ex);}
                }
            }
        };
    }
}
