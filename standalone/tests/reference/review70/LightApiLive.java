package qa.review70;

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
                getLogger().info("LIGHT70 cache miss create side replace remove PASS");
            } else {
                int count=Integer.parseInt(args[0]);
                check(all.size()==count && local.size()==count,"live players "+all.size()+"/"+local.size()+" expected "+count);
                if(count==2){
                    var center=new BlockPos(10,201,10);
                    check(PlayerLookup.around(level,center,3).size()==2,"integer inclusive radius");
                    check(PlayerLookup.around(level,new Vec3(10,201,10),2.99).size()==1,"vector exclusive outside");
                    check(PlayerLookup.tracking(level,center).size()==2,"tracking chunk");
                }
                getLogger().info("LIGHT70 live="+count+" PASS");
            }
        } catch(RuntimeException|Error ex) {
            getLogger().log(java.util.logging.Level.SEVERE,"Light check failed",ex);
        }
        return true;
    }
}
