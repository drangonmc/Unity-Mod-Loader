package qa.resources;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.*;

public class Detached {
    public static WeakReference<Timer> timerRef;
    public static WeakReference<ExecutorService> poolRef;
    public static volatile Thread worker;
    public static void start() throws Exception {
        var timer=new Timer("forgotten-resource-timer");
        timer.scheduleAtFixedRate(new TimerTask(){public void run(){}},0,25);
        timerRef=new WeakReference<>(timer);
        var pool=Executors.newSingleThreadExecutor();
        var started=new CountDownLatch(1);
        pool.execute(()->{worker=Thread.currentThread();started.countDown();try{new CountDownLatch(1).await();}catch(InterruptedException done){Thread.currentThread().interrupt();}});
        if(!started.await(4,TimeUnit.SECONDS))throw new AssertionError("worker never started");
        poolRef=new WeakReference<>(pool);
    }
}
