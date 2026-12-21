package mc.unity.adapter.neoforge;
import java.util.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.entity.BlockEntity;
public final class StorageTiles {
    public interface Lifecycle {default void onLoad() {} default void onChunkUnloaded() {}}
    public interface Pending {Set<BlockEntity> unityPendingTiles();}
    public static void added(BlockEntity tile) {
        var pending=((Pending)tile.getLevel()).unityPendingTiles();
        synchronized(pending){pending.add(tile);}
    }
    public static void loaded(LevelChunk chunk) {
        CapabilityChanges.unloaded(chunk);
        var pending=((Pending)chunk.getLevel()).unityPendingTiles();
        synchronized(pending){pending.addAll(chunk.getBlockEntities().values());}
    }
    public static void unloaded(LevelChunk chunk) {
        for(var tile:List.copyOf(chunk.getBlockEntities().values())) ((Lifecycle)tile).onChunkUnloaded();
    }
    public static void tick(Level level) {
        var pending=((Pending)level).unityPendingTiles();
        List<BlockEntity> snapshot;
        synchronized(pending){
            if(pending.isEmpty())return;
            snapshot=List.copyOf(pending);pending.clear();
        }
        for(var tile:snapshot) if(!tile.isRemoved() && level.getBlockEntity(tile.getBlockPos())==tile)((Lifecycle)tile).onLoad();
    }
}
