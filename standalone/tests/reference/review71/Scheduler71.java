package mc.unity.plugins;

import java.lang.reflect.Proxy;
import java.util.concurrent.*;
import org.bukkit.plugin.Plugin;

public final class Scheduler71 {
    public static void main(String[] args) throws Exception {
        var plugin=(Plugin)Proxy.newProxyInstance(Plugin.class.getClassLoader(),new Class<?>[]{Plugin.class},
            (proxy,m,a)->switch(m.getName()){
                case "isEnabled"->true;
                case "getName","toString"->"QueueTest";
                default->throw new AssertionError(m);
            });
        var tasks=new PluginTasks();
        try {
            var result=new CompletableFuture<String>();
            var caller=Thread.currentThread();
            tasks.call("runTaskAsynchronously",new Object[]{plugin,(Runnable)()->{
                if(Thread.currentThread()==caller)result.complete("inline");
                else result.complete("async");
            }});
            if(!result.get(3,TimeUnit.SECONDS).equals("async"))throw new AssertionError("startup task");
            var call=new Object[]{plugin,(Callable<Integer>)()->42};
            var execution=(Future<?>)tasks.call("callSyncMethod",call);
            if(execution.isDone())throw new AssertionError("sync ran before tick");
            tasks.tick();
            if(!execution.get(1,TimeUnit.SECONDS).equals(42))throw new AssertionError("sync value");
            var cancel=(Future<?>)tasks.call("callSyncMethod",call);
            tasks.call("cancelTasks",new Object[]{plugin});
            if(!cancel.isCancelled())throw new AssertionError("orphaned future");
            var closing=(Future<?>)tasks.call("callSyncMethod",call);
            tasks.close();
            if(!closing.isCancelled())throw new AssertionError("close");
            try{tasks.call("callSyncMethod",call);throw new AssertionError("closed");}
            catch(IllegalStateException expected){}
        }finally{tasks.close();}
        System.out.println("PASS startup-async sync-tick sync-value cancelled-future closed-future rejected-after-close");
    }
}
