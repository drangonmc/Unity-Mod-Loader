package net.minecraftforge.fml;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;
public final class DeferredWorkQueue {
    private final ArrayDeque<Task<?>> pending=new ArrayDeque<>();
    private record Task<T>(ModContainer owner,Supplier<T> supplier,CompletableFuture<T> future){
        void run(){
            var context=mc.unity.runtime.Platforms.forgeContext(owner.getModId());
            var old=ModLoadingContext.enter(context);
            try {future.complete(supplier.get());}
            catch(RuntimeException|Error ex){future.completeExceptionally(ex);throw ex;}
            finally{ModLoadingContext.enter(old);}
        }
    }
    public synchronized <T> CompletableFuture<T> enqueueWork(ModContainer owner,Supplier<T> work){
        var result=new CompletableFuture<T>();pending.add(new Task<>(Objects.requireNonNull(owner),Objects.requireNonNull(work),result));return result;
    }
    public CompletableFuture<Void> enqueueWork(ModContainer owner,Runnable work){return enqueueWork(owner,()->{work.run();return null;});}
    public void runTasks(){while(true){Task<?> task;synchronized(this){task=pending.poll();}if(task==null)return;task.run();}}
    synchronized void clear(){for(var task:pending)task.future.cancel(false);pending.clear();}
}
