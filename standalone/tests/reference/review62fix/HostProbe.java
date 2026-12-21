package qa.hostreview;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.plugin.java.JavaPlugin;

public final class HostProbe extends JavaPlugin implements Listener {
    @Override public void onLoad() {
        if (getName().equals("BrokenLoad")) throw new IllegalStateException("expected onLoad failure");
    }
    @Override public void onEnable() {
        if (getName().equals("BrokenEnable")) throw new IllegalStateException("expected onEnable failure");
        if (!getName().equals("ReviewControl")) throw new AssertionError("Invalid dependent enabled: " + getName());
        try (var data = getResource("pack.mcmeta")) {
            if (data == null || !new String(data.readAllBytes(), StandardCharsets.UTF_8).equals("own resource"))
                throw new AssertionError("Wrong resource owner");
        } catch (java.io.IOException ex) { throw new IllegalStateException(ex); }
        getServer().getPluginManager().registerEvents(this,this);
        getServer().getScheduler().runTaskAsynchronously(this, () -> {
            try {
                boolean primary = Bukkit.getScheduler().callSyncMethod(this,Bukkit::isPrimaryThread).get(10, TimeUnit.SECONDS);
                if (!primary) throw new AssertionError("not main thread");
                getLogger().info("REVIEW_SYNC_OK");
                Bukkit.getScheduler().getMainThreadExecutor(this).execute(() -> {
                    if (!Bukkit.isPrimaryThread()) throw new AssertionError("async executor");
                    getLogger().info("REVIEW_EXECUTOR_OK");
                });
            } catch (Exception ex) { throw new IllegalStateException(ex); }
        });
        getLogger().info("REVIEW_OWN_RESOURCE_OK");
    }
    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equals("say")) {
            getLogger().info("REVIEW_PLUGIN_SAY " + String.join(" ",args));
            if (java.util.Arrays.asList(args).contains("drain")) Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
                getLogger().info("REVIEW_DRAIN_STARTED");
                try { Thread.sleep(1100); getLogger().info("REVIEW_DRAIN_FINISHED"); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); getLogger().warning("REVIEW_DRAIN_INTERRUPTED"); }
            });
            return true;
        }
        return false;
    }
    @EventHandler public void console(org.bukkit.event.server.ServerCommandEvent event) {
        if(event.getCommand().equals("say veto-probe")) {
            event.setCancelled(true);
            getLogger().info("REVIEW_CONSOLE_VETO");
        } else if(event.getCommand().equals("review-rewrite")) event.setCommand("minecraft:say REVIEW_REWRITTEN");
    }
    @EventHandler public void flow(BlockFromToEvent event) {
        if (event.getBlock().getY()==200) { event.setCancelled(true); getLogger().info("REVIEW_BLOCKED_FLOW"); }
    }
    @EventHandler public void push(BlockPistonExtendEvent event) {
        if (event.getBlock().getY()==201) {
            event.setCancelled(true);
            getLogger().info("REVIEW_BLOCKED_PISTON moved="+event.getBlocks().size());
        }
    }
}
