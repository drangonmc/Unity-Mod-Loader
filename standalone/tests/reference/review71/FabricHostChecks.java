package mc.unity.plugins;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.lang.reflect.Proxy;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.jar.*;
import java.util.logging.Logger;
import org.bukkit.plugin.Plugin;

public final class FabricHostChecks {
    private static int checks;
    private static void check(boolean value,String label) {
        if (!value) throw new AssertionError(label);
        checks++;
    }
    private static Plugin owner(AtomicBoolean enabled) {
        return (Plugin) Proxy.newProxyInstance(new ClassLoader(Plugin.class.getClassLoader()){},new Class<?>[]{Plugin.class},
            (proxy,method,args)->switch(method.getName()){
                case "isEnabled"->enabled.get();
                case "getName","toString"->"Checks";
                case "getLogger"->Logger.getLogger("Checks");
                case "hashCode"->System.identityHashCode(proxy);
                case "equals"->proxy==args[0];
                default->throw new UnsupportedOperationException(method.toString());
            });
    }

    private static void scheduler()throws Exception{
        AtomicBoolean enabled=new AtomicBoolean(true);
        Plugin plugin=owner(enabled);
        try(var tasks=new PluginTasks()){
            var startup=new CompletableFuture<Boolean>();
            tasks.call("runTaskAsynchronously",new Object[]{plugin,(Runnable)()->startup.complete(
                Thread.currentThread().getContextClassLoader()==plugin.getClass().getClassLoader())});
            check(startup.get(5,TimeUnit.SECONDS),"async startup join without a heartbeat");
            var queued=(Future<?>)tasks.call("callSyncMethod",new Object[]{plugin,(Callable<String>)()->"should never run"});
            enabled.set(false);
            tasks.tick();
            check(queued.isCancelled(),"disabled callSyncMethod");
            try{queued.get(1,TimeUnit.SECONDS);throw new AssertionError("future executed");}
            catch(CancellationException ok){check(queued.isDone(),"cancelled future wakes waiters");}
            enabled.set(true);
            var normal=(Future<?>)tasks.call("callSyncMethod",new Object[]{plugin,(Callable<Integer>)()->19});
            tasks.tick();
            check(normal.get(1,TimeUnit.SECONDS).equals(19),"ordinary sync method");
            var shutdown=(Future<?>)tasks.call("callSyncMethod",new Object[]{plugin,(Callable<Integer>)()->29});
            tasks.call("cancelTasks",new Object[]{plugin});
            check(shutdown.isCancelled(),"explicit plugin cancellation");
        }
        try(var tasks=new AsyncTasks()){
            var first=new CompletableFuture<Boolean>();
            var count=new AtomicInteger();
            var job=tasks.runAtFixedRate(plugin,r->{
                count.incrementAndGet();enabled.set(false);
                first.complete(Thread.currentThread().getContextClassLoader()==plugin.getClass().getClassLoader());
            },1,3,TimeUnit.MILLISECONDS);
            check(first.get(4,TimeUnit.SECONDS),"Paper async TCCL");
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);
            while(job.getExecutionState()!=ScheduledTask.ExecutionState.CANCELLED && System.nanoTime()<deadline)
                Thread.sleep(2);
            check(job.getExecutionState()==ScheduledTask.ExecutionState.CANCELLED && count.get()==1,"inactive repeating task");
        }
    }
    private static void jar(Path dir,String name,String dependencies,boolean dual)throws Exception{
        try(var out=new JarOutputStream(Files.newOutputStream(dir.resolve(name+".jar")))){
            out.putNextEntry(new JarEntry("plugin.yml"));
            out.write(("name: "+name+"\nversion: '1'\nmain: test."+name+"\n"+dependencies).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            out.closeEntry();
            if(dual){
                out.putNextEntry(new JarEntry("paper-plugin.yml"));
                out.write(("name: "+name+"\nversion: '1'\nmain: test.Other\nloader: test.Unsupported\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
    }
    public static void main(String[] args)throws Exception{
        scheduler();
        Path dir=Files.createTempDirectory(Path.of(args[0]),"descriptors-");
        jar(dir,"Child","softdepend: [Middle]\n",true);
        jar(dir,"Middle","softdepend: [Base]\n",false);
        jar(dir,"Base","",false);
        var sorted=PluginFile.ordered(dir);
        check(sorted.stream().map(PluginFile::name).toList().equals(List.of("Base","Middle","Child")),"soft dependency order");
        var child=sorted.getLast();
        check(!child.paper() && child.description().getMain().equals("test.Child"),"dual descriptor fallback");
        try(var loader=new PluginFile.Loader(child,null)){check(loader.getResource("plugin.yml")!=null,"loader archive");}
        System.out.println("HOST_CHECKS "+checks);
    }
}
