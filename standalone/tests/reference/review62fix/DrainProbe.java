package mc.unity.plugins;

import java.lang.reflect.Proxy;
import java.util.concurrent.*;
import org.bukkit.plugin.Plugin;

public final class DrainProbe {
    public static void main(String[] args) throws Exception {
        var owner=(Plugin)Proxy.newProxyInstance(DrainProbe.class.getClassLoader(),new Class<?>[]{Plugin.class},(self,m,a)->switch(m.getName()){
            case "isEnabled" -> true;
            case "getName","toString" -> "DrainProbe";
            case "hashCode" -> System.identityHashCode(self);
            case "equals" -> self==a[0];
            default -> null;
        });
        var started=new CountDownLatch(1);var completed=new CompletableFuture<Boolean>();
        var tasks=new PluginTasks();
        tasks.call("runTaskAsynchronously",new Object[]{owner,(Runnable)()->{
            started.countDown();
            try {Thread.sleep(350);completed.complete(true);}
            catch (InterruptedException ex) {Thread.currentThread().interrupt();completed.complete(false);}
        }});
        tasks.tick();
        if (!started.await(5,TimeUnit.SECONDS)) throw new AssertionError("Task did not start");
        var queued=(Future<?>)tasks.call("callSyncMethod",new Object[]{owner,(Callable<Integer>)()->5});
        tasks.close();
        if(!completed.join() || !queued.isCancelled()) throw new AssertionError("Unfinished task or queued future");
        System.out.println("DRAIN62 running=completed pending=cancelled");
    }
}
