package qa.review62;
import org.bukkit.event.*;
import org.bukkit.event.server.RemoteServerCommandEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.plugin.java.JavaPlugin;
public final class TransitPolicy extends JavaPlugin implements Listener {
    @Override public void onEnable(){getServer().getPluginManager().registerEvents(this,this);}
    @EventHandler public void pre(org.bukkit.event.player.AsyncPlayerPreLoginEvent e){
        getLogger().info("TRANSIT_PRELOGIN "+e.getName());
    }
    @EventHandler public void login(org.bukkit.event.player.PlayerLoginEvent e){
        getLogger().info("TRANSIT_LOGIN "+e.getPlayer().getName());
    }
    @EventHandler public void remote(RemoteServerCommandEvent e){
        if (!(e.getSender() instanceof org.bukkit.command.RemoteConsoleCommandSender))throw new AssertionError("remote sender type");
        if(e.getCommand().equals("say RCON_DENIED")){
            e.setCancelled(true);getLogger().info("TRANSIT_RCON_CANCELED");
        }else if(e.getCommand().equals("review-rcon"))e.setCommand("say RCON_ALLOWED");
    }
    @EventHandler public void changed(PlayerChangedWorldEvent e){
        getLogger().info("TRANSIT_WORLD "+e.getFrom().getKey()+" -> "+e.getPlayer().getWorld().getKey());
    }
}
