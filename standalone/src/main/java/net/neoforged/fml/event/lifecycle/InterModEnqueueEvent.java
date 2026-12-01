package net.neoforged.fml.event.lifecycle;
import java.util.concurrent.Executor;
import net.neoforged.fml.ModContainer;
public final class InterModEnqueueEvent extends ParallelDispatchEvent {
    public InterModEnqueueEvent(net.neoforged.fml.ModContainer container,net.neoforged.fml.DeferredWorkQueue queue){super(container,queue);}
    public InterModEnqueueEvent(ModContainer container, Executor queue) { super(container, queue); }
}
