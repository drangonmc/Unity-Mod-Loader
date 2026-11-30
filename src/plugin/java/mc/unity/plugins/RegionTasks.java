package mc.unity.plugins;

import io.papermc.paper.threadedregions.scheduler.*;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import java.util.*;
import java.util.function.Consumer;

/** A Unity world is owned by the server tick thread. Region and global work share that thread. */
final class RegionTasks implements GlobalRegionScheduler, RegionScheduler {
    private final PlayerScheduler clock=new PlayerScheduler(()->true);
    private final Map<Plugin,Set<ScheduledTask>> owned=new IdentityHashMap<>();
    private synchronized ScheduledTask add(Plugin p,Consumer<ScheduledTask> callback,long delay,long period){
        var tasks=owned.computeIfAbsent(p,k->Collections.newSetFromMap(new IdentityHashMap<>()));
        tasks.removeIf(ScheduledTask::isCancelled);
        Consumer<ScheduledTask> work=task->{try{callback.accept(task);}finally{
            if(period==0 || task.isCancelled())synchronized(this){tasks.remove(task);if(tasks.isEmpty())owned.remove(p,tasks);}
        }};
        var task=period==0?clock.runDelayed(p,work,null,delay):clock.runAtFixedRate(p,work,null,delay,period);
        tasks.add(task);return task;
    }
    public void execute(Plugin p,Runnable action){run(p,t->action.run());}
    public ScheduledTask run(Plugin p,Consumer<ScheduledTask> action){return add(p,action,1,0);}
    public ScheduledTask runDelayed(Plugin p,Consumer<ScheduledTask> action,long delay){return add(p,action,delay,0);}
    public ScheduledTask runAtFixedRate(Plugin p,Consumer<ScheduledTask> action,long delay,long period){
        if(period<1)throw new IllegalArgumentException("period");return add(p,action,delay,period);
    }
    public synchronized void cancelTasks(Plugin p){var tasks=owned.remove(p);if(tasks!=null)tasks.forEach(ScheduledTask::cancel);}
    public void execute(Plugin p,World world,int x,int z,Runnable a){Objects.requireNonNull(world);execute(p,a);}
    public ScheduledTask run(Plugin p,World world,int x,int z,Consumer<ScheduledTask> a){Objects.requireNonNull(world);return run(p,a);}
    public ScheduledTask runDelayed(Plugin p,World world,int x,int z,Consumer<ScheduledTask> a,long d){Objects.requireNonNull(world);return runDelayed(p,a,d);}
    public ScheduledTask runAtFixedRate(Plugin p,World world,int x,int z,Consumer<ScheduledTask> a,long d,long t){Objects.requireNonNull(world);return runAtFixedRate(p,a,d,t);}
}
