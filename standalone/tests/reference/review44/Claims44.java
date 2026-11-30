package qa.unity44.region;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import com.bekvon.bukkit.residence.Residence;
import com.bekvon.bukkit.residence.protection.FlagPermissions.FlagState;
import cn.lunadeer.dominion.api.DominionAPI;
import cn.lunadeer.dominion.api.dtos.*;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.providers.DominionProvider;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.world.block.BlockTypes;
import net.minecraft.server.players.NameAndId;
import net.minecraft.core.BlockPos;

public final class Claims44 extends JavaPlugin {
    private static final int RES=328, DOM=376, PUBLIC=412, Y=84, Z=96;
    public boolean onCommand(CommandSender sender,Command cmd,String label,String[] args){
        try{
            var a=Objects.requireNonNull(Bukkit.getPlayerExact("VolumeA"));
            var b=Objects.requireNonNull(Bukkit.getPlayerExact("VolumeB"));
            var world=a.getWorld();var api=DominionAPI.getInstance();var manager=Residence.getInstance().getResidenceManager();
            var loc=new Location(world,DOM,Y,Z);
            if (args[0].equals("pipe")) {
                var level = ((mc.unity.plugins.NativeWorldView)world).unityLevel();
                var pos = new BlockPos(Integer.parseInt(args[1]),82,101);
                var be = Objects.requireNonNull(level.getBlockEntity(pos));
                var nbt = be.saveWithFullMetadata(level.registryAccess());
                var pipe = net.minecraft.nbt.TagParser.parseCompoundFully(nbt.getStringOr("pipe_data",""));
                if (!pipe.getCompoundOrEmpty("pipes").contains("com.dannyandson.tinypipes.components.full.ItemPipe"))
                    throw new AssertionError("Missing authored pipe contents at "+pos);
                var owner = nbt.getCompoundOrEmpty("unity:attachments").getCompoundOrEmpty("unity:machine_owner");
                var expected = pos.getX() == 442 ? a : b;
                if (!owner.getStringOr("id","").equals(expected.getUniqueId().toString())) throw new AssertionError("Pipe owner "+owner);
                var data = new com.google.gson.JsonObject();
                data.add("pipe",net.minecraft.nbt.NbtOps.INSTANCE.convertTo(com.mojang.serialization.JsonOps.INSTANCE,pipe));
                data.add("owner",net.minecraft.nbt.NbtOps.INSTANCE.convertTo(com.mojang.serialization.JsonOps.INSTANCE,owner));
                getLogger().info("U44 PIPE DATA "+data);
                return true;
            }
            if(args[0].equals("recipes")){
                var level=((mc.unity.plugins.NativeWorldView)world).unityLevel();var mat=net.minecraft.core.registries.BuiltInRegistries.ITEM;
                var manager44=level.getServer().getRecipeManager();boolean micro=mc.unity.runtime.Platforms.present("tinyredstone");
                for(String key:List.of("energy_pipe","fluid_filter_pipe","fluid_pipe","item_filter_pipe","item_pipe","redstone_pipe")){
                    var id=net.minecraft.resources.Identifier.parse("tinypipes:tiny/"+key);
                    if(manager44.byKey(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE,id)).isPresent()!=micro)throw new AssertionError("Tiny recipe state "+id);
                }
                boolean rs=mc.unity.runtime.Platforms.present("refinedstorage");
                var rsId=net.minecraft.resources.Identifier.parse("tinypipes:full/rs_cable");
                if(manager44.byKey(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE,rsId)).isPresent()!=rs)throw new AssertionError("RS cable");
                var loot=level.getServer().reloadableRegistries().lookup().lookupOrThrow(net.minecraft.core.registries.Registries.LOOT_TABLE);
                boolean debug=loot.get(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,net.minecraft.resources.Identifier.parse("tinypipes:blocks/debug_energy_cell"))).isPresent();
                if(debug!=mat.containsKey(net.minecraft.resources.Identifier.parse("tinypipes:debug_energy_cell")))throw new AssertionError("Debug loot state");
                var drone=BukkitAdapter.adapt(org.bukkit.Registry.ENTITY_TYPE.get(org.bukkit.NamespacedKey.fromString("logisticsdrones:stone_drone")));
                if(drone==null || !drone.id().equals("logisticsdrones:stone_drone"))throw new AssertionError("Missing WorldEdit entity");
                getLogger().info("U44 RECIPES VERIFIED tiny="+micro+" rs="+rs+" debug="+debug);return true;
            }
            if(args[0].equals("seed")){
                var from=new Location(world,RES-5,Y-5,Z-5);var to=new Location(world,RES+5,Y+6,Z+6);
                if(manager.getByLoc(from)==null && !manager.addResidence(a,"Unity44Res",from,to,true))throw new IllegalStateException("Residence claim creation");
                var res=Objects.requireNonNull(manager.getByLoc(from));
                for(String flag:List.of("build","destroy","container")){res.getPermissions().setFlag(flag,FlagState.FALSE);res.getPermissions().setPlayerFlag(a.getUniqueId(),flag,FlagState.TRUE);}
                if(api.getDominion(loc)!=null){getLogger().info("U44 claims seeded");return true;}
                var box=new CuboidDTO(new Location(world,DOM-7,Y-7,Z-7),new Location(world,DOM+7,Y+7,Z+7));
                DominionProvider.getInstance().createDominion(sender,"Unity44Dom",b.getUniqueId(),world,box,null,true)
                    .whenComplete((d,error)->{if(error!=null)getLogger().log(java.util.logging.Level.SEVERE,"U44 creation failed",error);
                        else if(d==null)getLogger().severe("U44 creation returned null");else getLogger().info("U44 claims seeded");});
                return true;
            }
            if(api.getDominion(loc)==null || !api.getDominion(loc).getOwner().equals(b.getUniqueId()) || manager.getByLoc(new Location(world,RES,Y,Z))==null)
                throw new IllegalStateException("Saved claim or owner missing");
            var nw=((mc.unity.plugins.NativeWorldView)world).unityLevel();
            for(int x:new int[]{RES,DOM,PUBLIC})for(Player actor:List.of(a,b)){
                var at=new Location(world,x,Y,Z);var pos=BlockVector3.at(x,Y,Z);
                var allow=x==PUBLIC || x==RES && actor==a || x==DOM && actor==b;
                var nativePos=new BlockPos(x,Y,Z);at.getBlock().setType(Material.STONE);
                var profile=new NameAndId(actor.getUniqueId(),actor.getName());
                for(String action:List.of("MINE","INSERT","EXTRACT")){
                    boolean verdict=mc.unity.runtime.ServerHooks.pluginHost().machineAccess(nw,nativePos,profile,action);
                    if(verdict!=allow)throw new AssertionError("machine "+x+" "+actor.getName()+" "+action+" "+verdict);
                }
                var target=BukkitAdapter.adapt(world);
                try(var edit=WorldEdit.getInstance().newEditSessionBuilder().world(target).actor(BukkitAdapter.adapt(actor)).build()){
                    edit.setBlock(pos,BlockTypes.GOLD_BLOCK.getDefaultState());
                }
                if((at.getBlock().getType()==Material.GOLD_BLOCK)!=allow)throw new AssertionError("WorldEdit "+x+" "+actor.getName()+" "+at.getBlock().getType());
                if(x==DOM)for(var flag:List.of(Flags.PLACE,Flags.BREAK_BLOCK,Flags.CONTAINER))
                    if(api.checkPrivilegeFlagSilence(at,flag,actor)!=allow)throw new AssertionError("Dominion API mismatch "+flag);
                getLogger().info("U44 CLAIM "+x+" "+actor.getName()+" allowed="+allow);
            }
            getLogger().info("U44 REGION VERIFIED");return true;
        }catch(Exception|AssertionError e){getLogger().log(java.util.logging.Level.SEVERE,"U44 region check failed",e);throw new IllegalStateException(e);}
    }
}
