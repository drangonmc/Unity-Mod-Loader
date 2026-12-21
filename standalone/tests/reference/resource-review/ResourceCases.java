package qa.resources;

import java.lang.ref.WeakReference;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.*;

public final class ResourceCases {
    static class OptionalA {}
    static class OptionalB {}
    public static volatile Object observed;
    public static volatile Thread worker;
    private static volatile WeakReference<Object> weak;
    private static volatile WeakReference<Object> finished;
    private static volatile int ticks;

    public static void combined(boolean installed, boolean side) {
        if (installed) {
            Object value = side ? new OptionalA() : new OptionalB();
            observed = value;
            observed = org.bukkit.Material.values();
        }
        new Timer("resource-witness-timer").scheduleAtFixedRate(new TimerTask() {
            public void run() { ticks++; }
        },0,20);
    }
    public static void untouched(boolean installed, boolean side) {
        if (installed) { Object value = side ? new OptionalA() : new OptionalB(); observed=value; }
    }
    public static final class WideThread extends Thread {
        public WideThread(boolean side) { super(null, ()->{}, side?"wide-a":"wide-b", 1L<<18); }
    }
    public static final class DerivedTimer extends Timer {
        public DerivedTimer(boolean side) { super(side?"derived-a":"derived-b",false); }
    }
    public static final class DerivedPool extends ThreadPoolExecutor {
        public DerivedPool(boolean side) { super(1,1,side?1L:3L,TimeUnit.DAYS,new LinkedBlockingQueue<>()); }
    }
    public static void prepare(boolean side) throws Exception {
        new WideThread(side).start();
        new DerivedTimer(side).schedule(new TimerTask(){public void run(){}},TimeUnit.DAYS.toMillis(1));
        new DerivedPool(side).execute(()->{});
        var pool=Executors.newSingleThreadExecutor();
        var started=new CountDownLatch(1);
        pool.execute(()->{worker=Thread.currentThread(); started.countDown();try {new CountDownLatch(1).await();}catch(InterruptedException done){Thread.currentThread().interrupt();}});
        if(!started.await(5,TimeUnit.SECONDS)) throw new AssertionError("worker did not start");
        weak=new WeakReference<>(pool);
        var unused=Executors.newFixedThreadPool(2);
        unused.shutdown();
        if(!unused.awaitTermination(3,TimeUnit.SECONDS))throw new AssertionError("test pool did not terminate");
        finished=new WeakReference<>(unused);
        Executors.newScheduledThreadPool(1).schedule(()->{},1,TimeUnit.DAYS);
        Executors.newSingleThreadScheduledExecutor().schedule(()->{},1,TimeUnit.DAYS);
        Executors.newVirtualThreadPerTaskExecutor().execute(()->{});
    }
    public static boolean poolRetained() {return weak.get()!=null;}
    public static boolean terminatedPruned(){return finished.get()==null;}
    public static int ticks() {return ticks;}
}
