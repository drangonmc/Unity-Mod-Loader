package mc.unity.adapter.worldedit;

import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.WorldEditException;
import com.sk89q.worldedit.event.extent.EditSessionEvent;
import com.sk89q.worldedit.extent.AbstractDelegateExtent;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.util.Location;
import com.sk89q.worldedit.util.eventbus.Subscribe;
import com.sk89q.worldedit.world.block.BlockStateHolder;
import java.util.UUID;
import mc.unity.plugins.RegionWritePolicy;
import com.sk89q.worldedit.bukkit.BukkitAdapter;

public final class RegionEdits implements AutoCloseable {
    private final RegionWritePolicy allowed;
    private RegionEdits(RegionWritePolicy allowed){this.allowed=allowed;}
    public static AutoCloseable install(RegionWritePolicy allowed){
        var listener=new RegionEdits(allowed);
        WorldEdit.getInstance().getEventBus().register(listener);
        return listener;
    }
    @Override public void close(){ WorldEdit.getInstance().getEventBus().unregister(this); }
    @Subscribe public void editing(EditSessionEvent event) {
        if (event.getStage() != EditSession.Stage.BEFORE_CHANGE || event.getWorld() == null) return;
        var world = event.getWorld();
        var actor = event.getActor();
        UUID subject=actor instanceof com.sk89q.worldedit.entity.Player ? actor.getUniqueId() : null;
        var destination=BukkitAdapter.adapt(world);
        event.setExtent(new AbstractDelegateExtent(event.getExtent()) {
            @Override public com.sk89q.worldedit.entity.Entity createEntity(Location at,com.sk89q.worldedit.entity.BaseEntity entity){
                if(!allowed.allows(subject,new org.bukkit.Location(destination,at.getX(),at.getY(),at.getZ()),true))return null;
                return super.createEntity(at,entity);
            }
            @Override public boolean setBiome(BlockVector3 pos,com.sk89q.worldedit.world.biome.BiomeType biome){
                // Vanilla stores one biome for each four-by-four-by-four cell.
                int baseX=pos.x()&~3,baseY=pos.y()&~3,baseZ=pos.z()&~3;
                for(int x=baseX;x<baseX+4;x++)for(int y=baseY;y<baseY+4;y++)for(int z=baseZ;z<baseZ+4;z++)
                    if(!allowed.allows(subject,new org.bukkit.Location(destination,x,y,z),true))return false;
                return super.setBiome(pos,biome);
            }
            @Override public <T extends BlockStateHolder<T>> boolean setBlock(BlockVector3 pos, T value)
                throws WorldEditException {
                if (!allowed.allows(subject,new org.bukkit.Location(destination,pos.x(),pos.y(),pos.z()),!value.getBlockType().getMaterial().isAir()))return false;
                return super.setBlock(pos, value);
            }
        });
    }
}
