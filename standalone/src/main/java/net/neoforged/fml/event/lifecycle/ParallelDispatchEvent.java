package net.neoforged.fml.event.lifecycle;
import java.util.concurrent.*;
import java.util.function.Supplier;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.IModBusEvent;
public abstract class ParallelDispatchEvent extends ModLifecycleEvent {
    private final Executor queue;
    public ParallelDispatchEvent(ModContainer container,net.neoforged.fml.DeferredWorkQueue queue){
        this(container,(Executor)task->queue.enqueueWork(container,task));
    }
    protected ParallelDispatchEvent(ModContainer container, Executor queue) {
        super(container);
        this.queue = queue;
    }
    public CompletableFuture<Void> enqueueWork(Runnable work) {
        return CompletableFuture.runAsync(work, queue);
    }
    public <T> CompletableFuture<T> enqueueWork(Supplier<T> work) {
        return CompletableFuture.supplyAsync(work, queue);
    }
}
