package qa.unity45.bukkit;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.plugin.java.JavaPlugin;
public final class BukkitChecks extends JavaPlugin {
    private final CountDownLatch started=new CountDownLatch(4);
    private final AtomicInteger completed=new AtomicInteger();
    public void onEnable(){
        for(int i=0;i<4;i++)getServer().getAsyncScheduler().runNow(this,task->{
            started.countDown();
            try{if(started.await(10,TimeUnit.SECONDS))completed.incrementAndGet();}
            catch(InterruptedException ex){Thread.currentThread().interrupt();}
        });
    }
    @Override public boolean onCommand(CommandSender sender,Command cmd,String label,String[] args){
        var plains=Registry.BIOME.get(NamespacedKey.minecraft("plains"));var ocean=Registry.BIOME.get(NamespacedKey.minecraft("ocean"));
        var water=Registry.FLUID.get(NamespacedKey.minecraft("water"));var lava=Registry.FLUID.get(NamespacedKey.minecraft("lava"));
        if(water.ordinal()==lava.ordinal() || plains.ordinal()==ocean.ordinal() || Integer.signum(water.compareTo(lava))!=Integer.signum(water.ordinal()-lava.ordinal())
            || Integer.signum(plains.compareTo(ocean))!=Integer.signum(plains.ordinal()-ocean.ordinal()) || completed.get()!=4)throw new AssertionError("OldEnum or scheduler");
        getLogger().info("U45 BUKKIT registry ordering and four concurrent async tasks verified");return true;
    }
}
