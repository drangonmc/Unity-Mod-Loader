package qa.unity41;
import java.util.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import com.sk89q.worldedit.*;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.world.block.*;
import com.sk89q.worldedit.world.biome.BiomeTypes;
import com.sk89q.worldedit.world.entity.EntityTypes;
import com.sk89q.worldedit.entity.BaseEntity;
import com.simpleclaims.paper.SimpleClaimsPlugin;
import me.ryanhamshire.GriefPrevention.GriefPrevention;

public final class ClaimsCheck extends JavaPlugin {
    public boolean onCommand(CommandSender sender,Command cmd,String name,String[] args){
        try{
            Player a=Objects.requireNonNull(Bukkit.getPlayerExact("VolumeA")),b=Objects.requireNonNull(Bukkit.getPlayerExact("VolumeB"));
            var world=a.getWorld();var gp=GriefPrevention.instance;var store=gp.dataStore;var jc=SimpleClaimsPlugin.getInstance().getClaimManager();
            var first=new Location(world,163,80,67);var second=new Location(world,194,80,67);
            if(args[0].equals("seed")){
                if(store.getClaimAt(first,false,null)==null && !store.createClaim(world,161,177,50,100,65,78,b.getUniqueId(),null,null,null).succeeded)throw new IllegalStateException("GP claim creation");
                if(jc.getClaimAt(second)==null && jc.createClaim("Unity41",b.getUniqueId(),world.getName(),193,65,208,79)==null)throw new IllegalStateException("JustClaim creation");
            }
            if(store.getClaimAt(first,false,null)==null || jc.getClaimAt(second)==null)throw new IllegalStateException("Missing saved claim");
            var stack=org.bukkit.inventory.ItemType.DIAMOND_PICKAXE.createItemStack(meta->meta.setDisplayName("Unity41"));
            if(stack.getAmount()!=1 || !stack.getItemMeta().getDisplayName().equals("Unity41"))throw new AssertionError("Typed factory");
            var counted=org.bukkit.inventory.ItemType.DIAMOND_PICKAXE.createItemStack(2,meta->meta.setLore(List.of("kept")));
            if(counted.getAmount()!=2 || !counted.getItemMeta().getLore().equals(List.of("kept")))throw new AssertionError("Counted metadata");
            try{org.bukkit.block.BlockType.OAK_LOG.createBlockData("[axis=invalid]");throw new AssertionError("Invalid block state accepted");}
            catch(IllegalArgumentException expected){}
            a.hidePlayer(b);if(a.canSee(b))throw new AssertionError("Legacy hide");a.showPlayer(b);if(!a.canSee(b))throw new AssertionError("Legacy show");
            var nativeWorld=((mc.unity.plugins.NativeWorldView)world).unityLevel();
            for(int x:new int[]{164,196,216}){
                var at=new Location(world,x,80,68);
                for(var player:List.of(a,b)){
                    boolean allow=x==216 || player==b;
                    at.getBlock().setType(Material.STONE);
                    var base=BukkitAdapter.adapt(world);var pos=BlockVector3.at(x,80,68);
                    boolean biome;com.sk89q.worldedit.entity.Entity entity;
                    var game=net.minecraft.core.registries.Registries.BIOME;
                    var biomeKey=nativeWorld.getNoiseBiome(x>>2,20,17).unwrapKey().orElseThrow().identifier().toString();
                    var desired=biomeKey.equals("minecraft:desert")?BiomeTypes.FOREST:BiomeTypes.DESERT;
                    try(var edit=WorldEdit.getInstance().newEditSessionBuilder().world(base).actor(BukkitAdapter.adapt(player)).build()){
                        edit.setBlock(pos,BlockTypes.GOLD_BLOCK.getDefaultState());
                        biome=edit.setBiome(pos,desired);
                        entity=edit.createEntity(new com.sk89q.worldedit.util.Location(base,x+.5,81,68.5),new BaseEntity(EntityTypes.ARMOR_STAND));
                    }
                    if((at.getBlock().getType()==Material.GOLD_BLOCK)!=allow || (entity!=null)!=allow)throw new AssertionError("Write mismatch "+player.getName()+" "+x+" entity="+entity+" biome="+biome);
                    var actual=nativeWorld.getNoiseBiome(x>>2,20,17).unwrapKey().orElseThrow().identifier().toString();
                    if(!actual.equals(allow?desired.id():biomeKey))throw new AssertionError("Biome mismatch "+player.getName()+" "+x+" "+actual);
                    if(entity!=null)entity.remove();
                    for(String operation:List.of("MINE","INSERT","EXTRACT")){
                        var profile=new net.minecraft.server.players.NameAndId(player.getUniqueId(),player.getName());
                        if(mc.unity.runtime.ServerHooks.pluginHost().machineAccess(nativeWorld,new net.minecraft.core.BlockPos(x,80,68),profile,operation)!=allow)throw new AssertionError(operation+" "+player.getName()+" "+x);
                    }
                    getLogger().info("U41 CLAIM "+x+" "+player.getName()+" permitted="+allow+" block+biome+entity+machine");
                }
            }
            getLogger().info("U41 CLAIMS PASS");return true;
        }catch(Exception|AssertionError e){getLogger().log(java.util.logging.Level.SEVERE,"U41 claim check failed",e);throw new IllegalStateException(e);}
    }
}
