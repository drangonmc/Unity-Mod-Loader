package net.minecraftforge.fml.event.lifecycle;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import net.minecraftforge.fml.*;

public abstract class ParallelDispatchEvent extends ModLifecycleEvent {
    static final class WorkQueue {
        private record Job(Runnable action,CompletableFuture<?> future){}
        private final ArrayDeque<Job> jobs=new ArrayDeque<>();
        private boolean open=true;
        synchronized void add(Runnable action,CompletableFuture<?> future){
            if(!open)throw new IllegalStateException("Setup phase has ended");
            jobs.addLast(new Job(action,future));
        }
        void drain(){
            for(;;){
                Job job;
                synchronized(this){job=jobs.pollFirst();if(job==null){open=false;return;}}
                job.action.run();
            }
        }
        void abort(Throwable failure){
            List<Job> abandoned;
            synchronized(this){open=false;abandoned=List.copyOf(jobs);jobs.clear();}
            abandoned.forEach(job->job.future.completeExceptionally(failure));
        }
    }
    private volatile WorkQueue queue;
    private ModLoadingContext owner;
    protected ParallelDispatchEvent(ModContainer container, ModLoadingStage stage){super(container);}
    final void bind(ModLoadingContext context,WorkQueue work){owner=context;queue=work;}
    public CompletableFuture<Void> enqueueWork(Runnable work){
        Objects.requireNonNull(work);
        return enqueueWork(()->{work.run();return null;});
    }
    public <T> CompletableFuture<T> enqueueWork(Supplier<T> work){
        Objects.requireNonNull(work);
        var workQueue=queue;
        if(workQueue==null)throw new IllegalStateException("No active setup queue");
        var future=new CompletableFuture<T>();
        var context=owner;
        workQueue.add(()->{
            var previous=ModLoadingContext.enter(context);
            try{future.complete(work.get());}
            catch(RuntimeException|Error failure){future.completeExceptionally(failure);throw failure;}
            finally{ModLoadingContext.enter(previous);}
        },future);
        return future;
    }
}
