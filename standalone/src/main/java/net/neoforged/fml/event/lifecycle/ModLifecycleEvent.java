package net.neoforged.fml.event.lifecycle;

import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.neoforged.fml.InterModComms;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.IModBusEvent;

public abstract class ModLifecycleEvent extends net.neoforged.bus.api.Event implements IModBusEvent {
    private final ModContainer container;
    public ModLifecycleEvent(ModContainer container){this.container=Objects.requireNonNull(container);}
    public ModContainer getContainer(){return container;}
    public Stream<InterModComms.IMCMessage> getIMCStream(){return InterModComms.getMessages(container.getModId());}
    public Stream<InterModComms.IMCMessage> getIMCStream(Predicate<String> methods){return InterModComms.getMessages(container.getModId(),methods);}
}
