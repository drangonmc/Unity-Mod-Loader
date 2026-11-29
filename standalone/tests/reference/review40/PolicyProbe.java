package qa.unity34;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import com.sk89q.worldedit.*;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.world.block.*;
import com.bekvon.bukkit.residence.Residence;
import com.bekvon.bukkit.residence.protection.FlagPermissions.FlagState;

final class PolicyProbe {
    private static com.sk89q.worldedit.entity.Player remembered;
    private static void write(World world,com.sk89q.worldedit.entity.Player actor,int x,Material before,Material after,boolean allow)throws Exception{
        var block=world.getBlockAt(x,80,11);
        block.setType(before);
        var builder=WorldEdit.getInstance().newEditSessionBuilder().world(BukkitAdapter.adapt(world));
        if(actor!=null)builder.actor(actor);
        try(var session=builder.build()){
            session.setBlock(BlockVector3.at(x,80,11),BlockTypes.get(after.getKey().toString()).getDefaultState());
        }
        if(block.getType()!=(allow?after:before))throw new AssertionError("WorldEdit target "+x+" expected allow="+allow+" got "+block.getType());
        Bukkit.getLogger().info("U40 REGION actor="+(actor==null?"system":actor.getUniqueId())+" x="+x+" before="+before+" requested="+after+" stored="+block.getType());
    }
    private static void failureProbe(Player actor,World world)throws Exception{
        // Simulate a failing region lookup, with the real provider still enabled. Never changes a production object.
        var type=Class.forName("mc.unity.plugins.Host",false,Bukkit.getServer().getClass().getClassLoader());
        var current=type.getDeclaredField("current");current.setAccessible(true);
        var regions=type.getDeclaredField("machineRegions");regions.setAccessible(true);
        Object adapter=regions.get(current.get(null));
        var check=adapter.getClass().getDeclaredMethod("allowsEdit",UUID.class,Location.class,boolean.class);check.setAccessible(true);
        var at=new Location(world,22,80,11){
            @Override public org.bukkit.block.Block getBlock(){throw new IllegalStateException("U40 injected region read failure");}
        };
        for(int i=0;i<2;i++)if(!Boolean.FALSE.equals(check.invoke(adapter,actor.getUniqueId(),at,true)))throw new AssertionError("Region failure was allowed");
    }
    static void check(JavaPlugin probe,World world,String mode)throws Exception{
        var a=Bukkit.getPlayerExact("VolumeA");var b=Objects.requireNonNull(Bukkit.getPlayerExact("VolumeB"));
        if(mode.equals("economy")){
            var provider=Bukkit.getServicesManager().getRegistration(net.milkbowl.vault.economy.Economy.class);
            var economy=Objects.requireNonNull(provider).getProvider();double before=economy.getBalance(b);
            if(!economy.depositPlayer(b,3.25).transactionSuccess() || Math.abs(economy.getBalance(b)-before-3.25)>0.00001)throw new AssertionError("Vault deposit");
            if(!economy.withdrawPlayer(b,3.25).transactionSuccess() || Math.abs(economy.getBalance(b)-before)>0.00001)throw new AssertionError("Vault withdrawal");
            probe.getLogger().info("U40 ECONOMY "+economy.getName()+" deposit and withdrawal");return;
        }
        if(mode.equals("hide") || mode.equals("show")){
            if(mode.equals("hide"))a.hidePlayer(probe,b);else a.showPlayer(probe,b);
            if(a.canSee(b)!=mode.equals("show"))throw new AssertionError("visibility");return;
        }
        if(mode.equals("remember")){remembered=BukkitAdapter.adapt(a);return;}
        if(mode.equals("offline")){
            if(a!=null || remembered==null)throw new AssertionError("Owner still online");
            write(world,remembered,22,Material.STONE,Material.GOLD_BLOCK,false);return;
        }
        var res=Residence.getInstance().getResidenceManager();
        var first=new Location(world,14,79,10);var last=new Location(world,19,83,12);
        if(res.getByLoc(first)==null && !res.addResidence(b,"Unity40",first,last,true))throw new IllegalStateException("Could not create Residence claim");
        var perm=res.getByLoc(first).getPermissions();
        for(String flag:List.of("build","place","destroy")){
            perm.setFlag(flag,FlagState.FALSE);perm.setPlayerFlag(b.getUniqueId(),flag,FlagState.TRUE);
        }
        var aa=BukkitAdapter.adapt(a);var bb=BukkitAdapter.adapt(b);
        // x=10 WorldGuard only; x=14 overlap; x=18 Residence only; x=22 unclaimed.
        write(world,aa,18,Material.AIR,Material.GOLD_BLOCK,false);
        write(world,aa,18,Material.DIAMOND_BLOCK,Material.AIR,false);
        write(world,bb,18,Material.AIR,Material.GOLD_BLOCK,true);
        write(world,bb,14,Material.STONE,Material.GOLD_BLOCK,false);
        failureProbe(a,world);
        write(world,aa,22,Material.STONE,Material.GOLD_BLOCK,true);
        write(world,null,18,Material.STONE,Material.GOLD_BLOCK,false);
        write(world,null,22,Material.STONE,Material.GOLD_BLOCK,true);
        if(mode.equals("disable")){
            Bukkit.getPluginManager().disablePlugin(Bukkit.getPluginManager().getPlugin("WorldGuard"));
            write(world,aa,10,Material.STONE,Material.GOLD_BLOCK,true);
            write(world,aa,18,Material.STONE,Material.GOLD_BLOCK,false);
        }
    }
}
