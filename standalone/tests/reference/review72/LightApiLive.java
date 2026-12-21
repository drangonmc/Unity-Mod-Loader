package qa.review72;

import java.util.Collection;
import mc.unity.adapter.forge.GameEvents;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiCache;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiLookup;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.bukkit.command.*;
import org.bukkit.plugin.java.JavaPlugin;

/** The light module is checked in a separate world because the 108-mod pack runs the full Fabric API. */
public final class LightApiLive extends JavaPlugin {
    private Collection<ServerPlayer> all, local;
    private final Api72 api=new Api72();
    @Override public void onEnable(){
        api.install();
        getServer().getPluginManager().registerEvents(new org.bukkit.event.Listener(){
            @org.bukkit.event.EventHandler public void before(org.bukkit.event.player.AsyncPlayerPreLoginEvent event){
                if(event.getHostname().isBlank())throw new AssertionError("missing handshake hostname");
                event.getPlayerProfile().setProperty(new com.destroystokyo.paper.profile.ProfileProperty("qa-check","ok"));
            }
        },this);
    }
    private BlockApiCache<BlockEntity,Direction> cache;
    private final BlockPos pos = new BlockPos(7,201,7);

    private static void check(boolean value,String label){
        if(!value)throw new AssertionError(label);
    }
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        try {
            var level=GameEvents.server().overworld();
            if(args[0].equals("init")){
                check(!mc.unity.adapter.fabric.LoaderView.upstream(),"Expected light Fabric API");
                all=PlayerLookup.all(level.getServer());
                local=PlayerLookup.level(level);
                check(all.isEmpty() && local.isEmpty(),"Unexpected players");
                var lookup=BlockApiLookup.get(Identifier.parse("test:storage"),BlockEntity.class,Direction.class);
                lookup.registerForBlocks((w,p,state,tile,face)->face==Direction.UP ? tile : null,Blocks.BARREL,Blocks.CHEST);
                cache=BlockApiCache.create(lookup,level,pos);
                check(cache.find(Direction.UP)==null,"first miss");
                level.setBlockAndUpdate(pos,Blocks.BARREL.defaultBlockState());
                var barrel=cache.find(Direction.UP);
                check(barrel!=null && barrel==level.getBlockEntity(pos) && cache.find(Direction.DOWN)==null,"first hit and side");
                level.setBlockAndUpdate(pos,Blocks.CHEST.defaultBlockState());
                var chest=cache.find(Direction.UP);
                check(chest!=null && chest!=barrel && chest==level.getBlockEntity(pos),"replacement");
                level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
                check(cache.find(Direction.UP)==null && cache.getBlockEntity()==null,"removal");
                var left=Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.TYPE,
                    net.minecraft.world.level.block.state.properties.ChestType.LEFT);
                var right=left.setValue(net.minecraft.world.level.block.ChestBlock.TYPE,
                    net.minecraft.world.level.block.state.properties.ChestType.RIGHT);
                var second=pos.relative(net.minecraft.world.level.block.ChestBlock.getConnectedDirection(left));
                level.setBlock(pos,left,2|16);
                level.setBlock(second,right,2|16);
                var item=net.neoforged.neoforge.capabilities.Capabilities.Item.BLOCK;
                for(var at:java.util.List.of(pos,second)){
                    var inventory=item.getCapability(level,at,null,null,Direction.UP);
                    check(inventory!=null && inventory.size()==54,"double chest width");
                }
                var facade=org.bukkit.Bukkit.getWorlds().getFirst().getBlockAt(pos.getX(),pos.getY(),pos.getZ());
                check(!java.lang.reflect.Proxy.isProxyClass(facade.getClass()) && facade.getType()==org.bukkit.Material.CHEST,
                    "live block facade");
                level.setBlockAndUpdate(second,Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
                getLogger().info("LIGHT71 cache miss create side replace remove PASS double=54 facade=true");
            } else {
                int count=Integer.parseInt(args[0]);
                check(all.size()==count && local.size()==count,"live players "+all.size()+"/"+local.size()+" expected "+count);
                for(var p:all)check(p.getGameProfile().properties().get("qa-check").stream()
                        .anyMatch(prop->prop.value().equals("ok")),"pre-login profile and hostname");
                if(count==2){
                    api.run(level,level.getServer().getPlayerList().getPlayerByName("VolumeA"));
                    var center=new BlockPos(10,201,10);
                    check(PlayerLookup.around(level,center,3).size()==2,"integer inclusive radius");
                    check(PlayerLookup.around(level,new Vec3(10,201,10),2.99).size()==1,"vector exclusive outside");
                    check(PlayerLookup.tracking(level,center).size()==2,"tracking chunk");
                }
                if(count==0)api.finish();
                getLogger().info("LIGHT71 live="+count+" PASS");
            }
        } catch(RuntimeException|Error ex) {
            getLogger().log(java.util.logging.Level.SEVERE,"Light check failed",ex);
        }
        return true;
    }
}
