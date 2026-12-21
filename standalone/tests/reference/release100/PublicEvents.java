package qa.release100;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.event.vehicle.*;
import org.bukkit.event.weather.*;
import org.bukkit.plugin.java.JavaPlugin;

/** Public Bukkit calls only. The same bytecode is loaded on the reference and on Unity. */
public final class PublicEvents implements Listener {
    private final JavaPlugin plugin;
    private boolean armed;
    private final List<String> steps=new ArrayList<>();
    public PublicEvents(JavaPlugin plugin){this.plugin=plugin;}
    public void arm(){steps.clear();armed=true;}
    public void report(){
        armed=false;
        plugin.getLogger().info("PUBLIC100 "+String.join(",",steps));
    }
    @EventHandler(priority=EventPriority.LOWEST)
    public void early(ItemSpawnEvent e){
        if(!armed || e.getEntity().getItemStack().getType()!=Material.EMERALD)return;
        steps.add("spawn");
        e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void skip(ItemSpawnEvent e){
        if(armed && e.getEntity().getItemStack().getType()==Material.EMERALD)steps.add("unexpected");
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void late(ItemSpawnEvent e){
        if(armed && e.getEntity().getItemStack().getType()==Material.EMERALD)steps.add("monitor="+e.isCancelled());
    }
    @EventHandler public void merged(ItemMergeEvent e){
        if(!armed || e.getEntity().getItemStack().getType()!=Material.FEATHER)return;
        if(!steps.contains("merge"))steps.add("merge");
        e.setCancelled(true);
    }
    @EventHandler public void regen(EntityRegainHealthEvent e){
        if(!armed || e.getEntityType()!=org.bukkit.entity.EntityType.COW)return;
        steps.add("heal="+(int)e.getAmount());
        e.setAmount(2);
    }
    @EventHandler public void hopper(InventoryPickupItemEvent e){
        if(armed && e.getItem().getItemStack().getType()==Material.FLINT){
            if(!steps.contains("hopper"))steps.add("hopper");
            e.setCancelled(true);
        }
    }
    @EventHandler public void mount(EntityMountEvent e){
        if(armed && e.getEntityType()==org.bukkit.entity.EntityType.PIG){
            if(!steps.contains("mount"))steps.add("mount");e.setCancelled(true);
        }
    }
    @EventHandler public void splash(PotionSplashEvent e){
        if(!armed)return;
        for(var victim:e.getAffectedEntities())if(victim.getType()==org.bukkit.entity.EntityType.COW){
            if(e.getPotion().getEffects().isEmpty() || e.getIntensity(victim)<=0)throw new AssertionError("empty splash");
            steps.add("splash");
            e.setIntensity(victim,0);
        }
    }
    @EventHandler public void lingering(LingeringPotionSplashEvent e){
        if(!armed)return;
        steps.add("linger");
        e.getAreaEffectCloud().setWaitTime(0);
        e.getAreaEffectCloud().setDuration(16);
    }
    @EventHandler public void cloud(AreaEffectCloudApplyEvent e){
        if(!armed)return;
        if(e.getAffectedEntities().removeIf(v->v.getType()==org.bukkit.entity.EntityType.COW) && !steps.contains("cloud"))steps.add("cloud");
    }
    @EventHandler public void plate(EntityInteractEvent e){
        if(!armed || e.getBlock().getType()!=Material.STONE_PRESSURE_PLATE || e.getEntityType()!=org.bukkit.entity.EntityType.COW)return;
        if(!steps.contains("plate"))steps.add("plate");
        e.setCancelled(true);
    }
    @EventHandler public void vehicle(VehicleDamageEvent e){
        if(!armed)return;
        steps.add("damage="+(int)e.getDamage());
        if(e.getDamage()<=1)e.setCancelled(true);else e.setDamage(8);
    }
    @EventHandler public void destroy(VehicleDestroyEvent e){
        if(armed){steps.add("destroy");e.setCancelled(true);}
    }
    @EventHandler public void experience(ExpBottleEvent e){
        if(!armed)return;
        steps.add("bottle");
        e.setExperience(37);e.setShowEffect(false);
    }
    @EventHandler public void potion(EntityPotionEffectEvent e){
        if(!armed || e.getEntityType()!=org.bukkit.entity.EntityType.COW ||
           !e.getModifiedType().getKey().getKey().equals("speed"))return;
        steps.add("speed="+e.getAction()+"/"+e.getCause());
        if(e.getAction()==EntityPotionEffectEvent.Action.CHANGED || e.getAction()==EntityPotionEffectEvent.Action.REMOVED)
            e.setCancelled(true);
    }
    @EventHandler public void prime(ExplosionPrimeEvent e){
        if(!armed)return;
        steps.add("prime="+(int)e.getRadius()+"/"+e.getFire());
        e.setCancelled(true);
    }
    public void state(){
        var world=Bukkit.getWorlds().getFirst();
        var cows=world.getEntitiesByClass(org.bukkit.entity.Cow.class);
        int amplifier=cows.stream().flatMap(cow->cow.getActivePotionEffects().stream())
            .filter(p->p.getType().getKey().getKey().equals("speed"))
            .mapToInt(p->p.getAmplifier()).max().orElse(-1);
        plugin.getLogger().info("STATE100 amp="+amplifier+" glass="+(world.getBlockAt(13,201,13).getType()==Material.GLASS));
    }
    @EventHandler public void fade(BlockFadeEvent e){
        if(armed && e.getBlock().getType()==Material.ICE){
            if(!steps.contains("fade"))steps.add("fade");
            e.setCancelled(true);
        }
    }
    @EventHandler public void rain(WeatherChangeEvent e){
        if(armed && e.toWeatherState()){if(!steps.contains("rain"))steps.add("rain");e.setCancelled(true);}
    }
    @EventHandler public void decay(LeavesDecayEvent e){
        if(armed && e.getBlock().getType()==Material.OAK_LEAVES){
            if(!steps.contains("leaves"))steps.add("leaves");
            e.setCancelled(true);
        }
    }
}