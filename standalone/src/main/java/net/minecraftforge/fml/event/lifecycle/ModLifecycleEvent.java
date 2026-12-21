package net.minecraftforge.fml.event.lifecycle;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.event.IModBusEvent;

public abstract class ModLifecycleEvent implements IModBusEvent {
    private final ModContainer container;
    protected ModLifecycleEvent(ModContainer container){this.container=container;}
    final ModContainer getContainer(){return container;}
    public final java.util.stream.Stream<net.minecraftforge.fml.InterModComms.IMCMessage> getIMCStream(){return net.minecraftforge.fml.InterModComms.getMessages(container.getModId());}
    public final java.util.stream.Stream<net.minecraftforge.fml.InterModComms.IMCMessage> getIMCStream(java.util.function.Predicate<String> methods){return net.minecraftforge.fml.InterModComms.getMessages(container.getModId(),methods);}
    public final String description(){String name=getClass().getName();return name.substring(name.lastIndexOf('.')+1);}
}
