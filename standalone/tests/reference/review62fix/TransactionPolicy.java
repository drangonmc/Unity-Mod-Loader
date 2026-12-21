package qa.review62;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class TransactionPolicy extends JavaPlugin implements Listener {
    @Override public void onEnable() { getServer().getPluginManager().registerEvents(this,this); }
    private org.bukkit.entity.Player witness;
    @EventHandler public void damaged(org.bukkit.event.entity.EntityDamageEvent e) {
        if (witness == null || e.getCause() != org.bukkit.event.entity.EntityDamageEvent.DamageCause.CUSTOM) return;
        if (witness.getOpenInventory().getType() != org.bukkit.event.inventory.InventoryType.CHEST)
            throw new AssertionError("Horse menu view");
        if (!e.getDamageSource().getDamageType().getKey().toString().equals("minecraft:generic"))
            throw new AssertionError("Direct damage type fallback");
        getLogger().info("REVIEW_DIRECT_DAMAGE_AND_HORSE");
    }
    @EventHandler public void place(BlockPlaceEvent event) {
        if (event.getBlock().getY() == 210) {
            witness=event.getPlayer();
            witness.sendRichMessage("<red>review-markup</red>");
            witness.sendMessage(net.kyori.adventure.text.Component.text("review-component",net.kyori.adventure.text.format.NamedTextColor.BLUE));
            event.setCancelled(true); getLogger().info("REVIEW_PLACEMENT_VETO");
        }
    }
}
