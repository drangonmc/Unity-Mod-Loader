package qa.review62;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.hanging.*;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.plugin.java.JavaPlugin;
public final class WorldPolicy extends JavaPlugin implements Listener {
    @Override public void onEnable() { getServer().getPluginManager().registerEvents(this,this); }
    private final java.util.Set<Class<?>> reported = new java.util.HashSet<>();
    private void deny(Cancellable e) {
        e.setCancelled(true);
        if (reported.add(e.getClass())) getLogger().info("WORLD_DENY "+e.getClass().getSimpleName());
    }
    @EventHandler public void ignite(BlockIgniteEvent e) { if (e.getCause()!=BlockIgniteEvent.IgniteCause.SPREAD) deny(e); }
    @EventHandler public void spread(BlockSpreadEvent e) { deny(e); }
    @EventHandler public void tame(org.bukkit.event.entity.EntityDamageEvent e) {
        if (e.getEntity() instanceof org.bukkit.entity.Tameable animal) {
            if (e.getEntity() instanceof org.bukkit.entity.Horse && animal.isTamed()) getLogger().info("WORLD_HORSE_TAMED");
            if (e.getEntity() instanceof org.bukkit.entity.Wolf && !animal.isTamed()) getLogger().info("WORLD_WOLF_WILD");
        }
    }
    @EventHandler public void burn(BlockBurnEvent e) { deny(e); }
    @EventHandler public void piston(BlockPistonRetractEvent e) { deny(e); }
    @EventHandler public void place(HangingPlaceEvent e) { deny(e); }
    @EventHandler public void remove(HangingBreakEvent e) { deny(e); }
    @EventHandler public void carry(EntityChangeBlockEvent e) { deny(e); }
    @EventHandler public void drop(PlayerDropItemEvent e) { deny(e); }
}
