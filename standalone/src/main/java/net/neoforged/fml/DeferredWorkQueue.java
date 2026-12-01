package net.neoforged.fml;
import java.util.Objects;
import java.util.concurrent.*;
import java.util.function.Supplier;

public class DeferredWorkQueue {
    private final ConcurrentLinkedQueue<Runnable> tasks=new ConcurrentLinkedQueue<>();
    public DeferredWorkQueue(String name){Objects.requireNonNull(name);}
    public CompletableFuture<Void> enqueueWork(ModContainer owner,Runnable action){
        return enqueueWork(owner,()->{action.run();return null;});
    }
    public <T> CompletableFuture<T> enqueueWork(ModContainer owner,Supplier<T> action) {
        return CompletableFuture.supplyAsync(action,work->tasks.add(()->{
            var previous=ModLoadingContext.enter(owner);
            try{work.run();}finally{ModLoadingContext.enter(previous);}
        }));
    }
    public void runTasks(){Runnable next;while((next=tasks.poll())!=null)next.run();}
}
