package mc.unity.plugins;
import io.papermc.paper.threadedregions.scheduler.*;
import org.bukkit.plugin.Plugin;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.logging.Level;

final class AsyncTasks implements AsyncScheduler,AutoCloseable {
    private final ScheduledThreadPoolExecutor pool=new ScheduledThreadPoolExecutor(Math.max(4,Runtime.getRuntime().availableProcessors()),Thread.ofPlatform().daemon().name("Unity async timer-",0).factory());
    private final Set<Job> jobs=ConcurrentHashMap.newKeySet();
    AsyncTasks(){pool.setRemoveOnCancelPolicy(true);pool.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);}
    private final class Job implements ScheduledTask,Runnable {
        final Plugin plugin;final Consumer<ScheduledTask> action;final boolean repeating;
        volatile ExecutionState state=ExecutionState.IDLE;volatile Future<?> future;
        Job(Plugin plugin,Consumer<ScheduledTask> action,boolean repeating){this.plugin=plugin;this.action=action;this.repeating=repeating;}
        public Plugin getOwningPlugin(){return plugin;} public boolean isRepeatingTask(){return repeating;}
        public ExecutionState getExecutionState(){return state;}
        public synchronized CancelledState cancel(){
            switch(state){
                case FINISHED:return CancelledState.ALREADY_EXECUTED;
                case CANCELLED:return CancelledState.CANCELLED_ALREADY;
                case CANCELLED_RUNNING:return CancelledState.NEXT_RUNS_CANCELLED_ALREADY;
                case RUNNING:if(!repeating)return CancelledState.RUNNING;
                    state=ExecutionState.CANCELLED_RUNNING;break;
                default:state=ExecutionState.CANCELLED;
            }
            if(future!=null)future.cancel(false);jobs.remove(this);return state==ExecutionState.CANCELLED_RUNNING?CancelledState.NEXT_RUNS_CANCELLED:CancelledState.CANCELLED_BY_CALLER;
        }
        public void run(){
            synchronized(this){
                if(state!=ExecutionState.IDLE)return;
                if(!plugin.isEnabled()){cancel();return;}
                state=ExecutionState.RUNNING;
            }
            var thread=Thread.currentThread();
            var previous=thread.getContextClassLoader();
            try{
                thread.setContextClassLoader(plugin.getClass().getClassLoader());
                action.accept(this);
            }
            catch(VirtualMachineError|ThreadDeath fatal){throw fatal;}
            catch(Throwable failure){plugin.getLogger().log(Level.SEVERE,"Async plugin task failed",failure);}
            finally{
                thread.setContextClassLoader(previous);
                synchronized(this){
                    if(repeating && !plugin.isEnabled())cancel();
                    if(state==ExecutionState.CANCELLED_RUNNING)state=ExecutionState.CANCELLED;
                    else state=repeating?ExecutionState.IDLE:ExecutionState.FINISHED;
                    if(state!=ExecutionState.IDLE)jobs.remove(this);
                }
            }
        }
    }
    private ScheduledTask enqueue(Plugin plugin,Consumer<ScheduledTask> action,long delay,long period,TimeUnit unit){
        if(!plugin.isEnabled() || pool.isShutdown())throw new IllegalStateException("Inactive plugin scheduler");
        if(delay<0 || period<0)throw new IllegalArgumentException("Invalid delay or period");
        var job=new Job(plugin,Objects.requireNonNull(action),period>0);
        synchronized(job){jobs.add(job);try{
                if(!plugin.isEnabled())throw new IllegalStateException("Inactive plugin scheduler");
                job.future=period==0?pool.schedule(job,delay,unit):pool.scheduleAtFixedRate(job,delay,period,unit);}
            catch(RuntimeException failure){jobs.remove(job);throw failure;}}
        return job;
    }
    public ScheduledTask runNow(Plugin p,Consumer<ScheduledTask> a){return enqueue(p,a,0,0,TimeUnit.NANOSECONDS);}
    public ScheduledTask runDelayed(Plugin p,Consumer<ScheduledTask> a,long delay,TimeUnit unit){return enqueue(p,a,delay,0,unit);}
    public ScheduledTask runAtFixedRate(Plugin p,Consumer<ScheduledTask> a,long delay,long period,TimeUnit unit){if(period<=0)throw new IllegalArgumentException("period");return enqueue(p,a,delay,period,unit);}
    public void cancelTasks(Plugin p){for(var job:jobs)if(job.plugin==p)job.cancel();}
    public void close(){
        for(var job:jobs)job.cancel();
        pool.shutdown();
        try {
            if(!pool.awaitTermination(30,TimeUnit.SECONDS)) {
                pool.shutdownNow();
                if(!pool.awaitTermination(5,TimeUnit.SECONDS))Host.LOG.warning("Paper async tasks still running after shutdown");
            }
        } catch(InterruptedException e){pool.shutdownNow();Thread.currentThread().interrupt();}
    }
}
