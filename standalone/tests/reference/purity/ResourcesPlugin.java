package qa.purity;

import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.*;

public final class ResourcesPlugin extends org.bukkit.plugin.java.JavaPlugin {
    private Timer timer;
    private ScheduledExecutorService factory;
    private ScheduledExecutorService direct;
    @Override public void onEnable() {
        timer=new Timer("unsigned-test-timer");
        timer.schedule(new TimerTask(){public void run(){}},TimeUnit.DAYS.toMillis(1));
        factory=Executors.newSingleThreadScheduledExecutor();
        direct=new ScheduledThreadPoolExecutor(1);
        for(var pool:new ScheduledExecutorService[]{factory,direct}) pool.schedule(()->{},1,TimeUnit.DAYS);
        getLogger().info("PURITY scheduled three independently owned resources");
    }
}
