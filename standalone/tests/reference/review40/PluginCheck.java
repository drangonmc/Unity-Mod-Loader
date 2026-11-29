package qa.unity34;
import java.util.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.*;
import org.bukkit.plugin.java.JavaPlugin;
public class PluginCheck extends JavaPlugin implements org.bukkit.event.Listener {
    private String mode="";
    @Override public void onEnable(){getServer().getPluginManager().registerEvents(this,this);}
    @org.bukkit.event.EventHandler public void portal(org.bukkit.event.player.PlayerPortalEvent event){
        if(mode.isEmpty() || event.getCause()!=org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.END_PORTAL)return;
        if(mode.equals("cancel"))event.setCancelled(true);
        if(mode.equals("forbid"))event.setCanCreatePortal(false);
        if(mode.equals("redirect"))event.setTo(new Location(event.getFrom().getWorld(),28.5,80,8.5));
        if(mode.equals("return")){
            event.setTo(new Location(event.getFrom().getWorld(),120.5,75,8.5));event.setCanCreatePortal(true);
        }
        getLogger().info("U34 PORTAL "+mode);
    }
    private static <T extends Enum<T>> int ordinal(T t){return t.ordinal();}
    private static boolean legacy(Material m){return switch(m){case LEGACY_STONE -> true; default -> false;};}
    @Override public boolean onCommand(CommandSender sender,Command cmd,String label,String[] args){
        try{
            if(args.length==1 && Set.of("policy","disable","remember","offline","economy","hide","show").contains(args[0])){
                PolicyProbe.check(this,Bukkit.getWorlds().getFirst(),args[0]);getLogger().info("U40 POLICY "+args[0]+" passed");return true;
            }
            if(args.length==1){
                mode=args[0];Bukkit.getPlayerExact("VolumeA").setPortalCooldown(0);
                getLogger().info("U34 PORTAL MODE "+mode);return true;
            }
            if(!Bukkit.getVersion().contains("0.4.0-Beta"))throw new AssertionError("Reported build "+Bukkit.getVersion());
            var mod=Arrays.stream(Material.values()).filter(m->!m.getKey().getNamespace().equals("minecraft")).findFirst().orElseThrow();
            if(mod.ordinal()!=ordinal(mod)||Material.values()[ordinal(mod)]!=mod || Material.class.getEnumConstants()[mod.ordinal()]!=mod || legacy(mod) || !legacy(Material.LEGACY_STONE))throw new AssertionError("Material ordinal");
            for(String name:List.of("qa.unity40.KtSwitch","qa.unity40.EcjSwitch")){
                var method=Class.forName(name).getMethod("code",Material.class);
                if(!method.invoke(null,Material.LEGACY_STONE).equals(1) || !method.invoke(null,Material.STONE).equals(2) || !method.invoke(null,mod).equals(3))throw new AssertionError(name);
            }
            var potion=(PotionMeta)new ItemStack(Material.POTION).getItemMeta();
            try{potion.setBasePotionData(null);throw new AssertionError("Accepted null PotionData");}catch(IllegalArgumentException expected){}
            var hive=Material.BEEHIVE.createBlockData();if(!hive.equals(hive.clone())||hive.hashCode()!=hive.clone().hashCode())throw new AssertionError("Beehive equality");
            var stack=new ItemStack(Material.STONE);var meta=stack.getItemMeta();var model=meta.getCustomModelDataComponent();
            model.setStrings(List.of("marker"));meta.setCustomModelDataComponent(model);
            if(meta.hasCustomModelData() || !meta.hasCustomModelDataComponent())throw new AssertionError("Custom model data");
            var profile=Bukkit.createProfile(UUID.randomUUID(),"TextureTest");
            var url=java.net.URI.create("https://textures.minecraft.net/texture/1234").toURL();
            profile.getTextures().setSkin(url);
            if(!url.toString().equals(profile.getTextures().getSkin().toString()))throw new AssertionError("Profile skin");
            var a=Bukkit.getPlayerExact("VolumeA");var b=Bukkit.getPlayerExact("VolumeB");
            a.hideEntity(this,b);if(a.canSee(b))throw new AssertionError("hide");a.showEntity(this,b);if(!a.canSee(b))throw new AssertionError("show");
            a.hidePlayer(this,b);if(a.canSee(b))throw new AssertionError("hidePlayer");a.showPlayer(this,b);
            b.setVisibleByDefault(false);if(a.canSee(b))throw new AssertionError("Stale show override");
            a.showPlayer(this,b);if(!a.canSee(b))throw new AssertionError("Explicit show");b.setVisibleByDefault(true);
            a.showPlayer(this,b);
            getLogger().info("U40 switches Kotlin ECJ javac + visibility passed");
            getLogger().info("U34 BUKKIT PASS "+mod.getKey());return true;
        }catch(Throwable failure){getLogger().log(java.util.logging.Level.SEVERE,"U34 check failed",failure);throw new IllegalStateException(failure);}
    }
}
