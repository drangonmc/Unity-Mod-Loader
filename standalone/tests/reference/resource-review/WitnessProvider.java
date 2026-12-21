package witness.language;

import java.util.*;
import net.neoforged.fml.*;
import net.neoforged.neoforgespi.*;
import net.neoforged.neoforgespi.language.*;
import net.neoforged.neoforgespi.locating.IModFile;

public class WitnessProvider implements IModLanguageLoader {
    public static final class Duplicate extends WitnessProvider {}
    public String name(){return "witness-language";}
    public String version(){return "2.3";}
    public ModContainer loadMod(IModInfo info, ModFileScanData scan, ModuleLayer layer) {
        var module=layer.findModule(info.getOwningFile().getFile().getId()).orElseThrow();
        var type=Class.forName(module,"witness.target.Start");
        if(type==null || !type.getModule().isNamed() || type.getClassLoader()!=getClass().getClassLoader() ||
                !scan.getClasses().stream().anyMatch(c->c.clazz().getClassName().equals(type.getName())))throw new AssertionError("layer or scan");
        return new ModContainer(info){
            private final net.neoforged.bus.api.IEventBus bus=net.neoforged.bus.api.BusBuilder.builder().markerType(net.neoforged.fml.event.IModBusEvent.class).allowPerPhasePost().build();
            { bus.addListener(net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent.class,e->System.out.println("LANG BUS "+info.getModId())); }
            public net.neoforged.bus.api.IEventBus getEventBus(){return bus;}
            protected void constructMod(){
                try{type.getMethod("launch",String.class).invoke(null,info.getModId());}
                catch(ReflectiveOperationException ex){throw new IllegalStateException(ex);}
            }
        };
    }
    public void validate(IModFile file,Collection<ModContainer> mods,IIssueReporting reporter) {
        if(mods.size()!=2)reporter.addIssue(ModLoadingIssue.error("missing sibling").withAffectedModFile(file));
        System.out.println("LANG VALIDATE "+file.getId()+" "+mods.size());
    }
}
