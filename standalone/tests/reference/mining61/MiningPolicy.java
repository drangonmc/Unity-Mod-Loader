package qa.mining61;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class MiningPolicy extends JavaPlugin implements Listener {
    @Override public void onEnable(){getServer().getPluginManager().registerEvents(this,this);}
    @EventHandler public void onBreak(BlockBreakEvent event){
        if(event.getBlock().getX()==20 && event.getBlock().getY()==180 && event.getBlock().getZ()==10){
            event.setCancelled(true);
            getLogger().info("MINING61_BUKKIT denied the secondary block in "+event.getBlock().getWorld().getKey());
        }
    }
}
