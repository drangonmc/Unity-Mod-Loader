package qa.surface62;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.plugin.java.JavaPlugin;
public final class ReaderPlugin extends JavaPlugin implements Listener {
    public void onEnable(){getServer().getPluginManager().registerEvents(this,this);}
    @EventHandler public void read(BlockBreakEvent e){
        int x=e.getBlock().getX();
        int initial=e.getExpToDrop();
        if(x==9)e.setExpToDrop(0);
        if(x==11)e.setExpToDrop(3);
        getLogger().info("B62 plugin x="+x+" initial="+initial+" final="+e.getExpToDrop());
    }
}
