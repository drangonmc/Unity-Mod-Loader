package qa.review64;

import java.util.Locale;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageModifier;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;

public final class Behavior extends JavaPlugin implements Listener {
    private String damage="read",move="deny";
    private int moves;
    private Player login;
    private int respawns;
    @EventHandler public void respawn(PlayerRespawnEvent e){if(e.getPlayer().getName().equals("VolumeA")){respawns++;getLogger().info("U64_RESPAWN "+respawns);}}
    public void onEnable(){getServer().getPluginManager().registerEvents(this,this);}
    @EventHandler public void login(PlayerLoginEvent event){
        if(event.getPlayer().getName().equals("VolumeA"))login=event.getPlayer();
    }
    public boolean onCommand(CommandSender s,Command c,String label,String[] args){
        if(args.length==2 && args[0].equals("damage"))damage=args[1];
        if(args.length==2 && args[0].equals("move")){move=args[1];moves=0;}
        if(args.length==1 && args[0].equals("handle")){
            if(respawns<1 || login==null || login!=getServer().getPlayerExact("VolumeA") || login.isDead() || login.getHealth()<=0)
                throw new AssertionError("stale player handle");
            getLogger().info("U64_HANDLE_OK health="+login.getHealth());return true;
        }
        getLogger().info("U64_MODE damage="+damage+" move="+move);
        return true;
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void hit(EntityDamageEvent e){
        if(!(e.getEntity() instanceof Player p) || !p.getName().equals("VolumeA") || damage.equals("off"))return;
        if(damage.equals("cancel"))e.setCancelled(true);
        if(damage.equals("armor"))e.setDamage(DamageModifier.ARMOR,-1);
        if(damage.equals("absorb"))e.setDamage(DamageModifier.ABSORPTION,-1);
        if(damage.equals("base"))e.setDamage(4.0);
        if(damage.equals("unblock") && e.isApplicable(DamageModifier.BLOCKING))e.setDamage(DamageModifier.BLOCKING,0);
        var line=new StringBuilder("U64_HIT mode="+damage);
        for(var m:DamageModifier.values())if(e.isApplicable(m))line.append(" ").append(m.name()).append("=").append(e.getDamage(m));
        getLogger().info(line+" final="+e.getFinalDamage()+" cancelled="+e.isCancelled());
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void move(InventoryMoveItemEvent e){
        var src=e.getSource().getLocation();var dst=e.getDestination().getLocation();
        if(src==null || dst==null || src.getBlockX()<6 || src.getBlockX()>20 || src.getBlockY()<199 || src.getBlockY()>204)return;
        boolean push=e.getSource().equals(e.getInitiator());
        boolean denied=move.equals("deny") || move.equals(push?"denypush":"denypull") || move.equals("one") && moves>0;
        if(denied)e.setCancelled(true);
        else if(move.equals("convert"))e.setItem(new org.bukkit.inventory.ItemStack(Material.DIAMOND));
        if(moves++<2)getLogger().info("U64_MOVE "+move+" "+(push?"push":"pull")+" "+src.getBlockX()+","+src.getBlockY()+" -> "+dst.getBlockX()+","+dst.getBlockY()+" cancelled="+denied);
    }
}
