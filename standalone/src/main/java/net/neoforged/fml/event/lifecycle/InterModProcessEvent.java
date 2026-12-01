package net.neoforged.fml.event.lifecycle;
import java.util.concurrent.Executor;
import net.neoforged.fml.ModContainer;
public final class InterModProcessEvent extends ParallelDispatchEvent {
    public InterModProcessEvent(net.neoforged.fml.ModContainer container,net.neoforged.fml.DeferredWorkQueue queue){super(container,queue);}
    public InterModProcessEvent(ModContainer container, Executor queue) { super(container, queue); }
}
