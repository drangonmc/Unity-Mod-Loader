package mc.unity.adapter.neoforge;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.capabilities.*;
public final class CapabilityChanges {
    private static final Map<ServerLevel,CapabilityListenerHolder> levels=Collections.synchronizedMap(new WeakHashMap<>());
    public static void listen(ServerLevel level,BlockPos pos,ICapabilityInvalidationListener listener) {
        if(!level.getServer().isSameThread()) throw new IllegalStateException("Capability access outside the server thread");
        levels.computeIfAbsent(level,k->new CapabilityListenerHolder()).addListener(pos,listener);
    }
    public static void chestChanged(net.minecraft.world.level.block.entity.ChestBlockEntity chest,
            net.minecraft.world.level.block.state.BlockState oldState, net.minecraft.world.level.block.state.BlockState state){
        if(chest.getLevel() instanceof ServerLevel level && oldState!=state){
            var type=net.minecraft.world.level.block.ChestBlock.TYPE;
            var facing=net.minecraft.world.level.block.ChestBlock.FACING;
            if(oldState.getValueOrElse(type,null)!=state.getValueOrElse(type,null) ||
               oldState.getValueOrElse(facing,null)!=state.getValueOrElse(facing,null))
                changed(level,chest.getBlockPos());
        }
    }
    public static void changed(LevelChunk chunk,BlockPos pos) {
        if(chunk.getLevel() instanceof ServerLevel level) changed(level,pos);
    }
    public static void changed(ServerLevel level,BlockPos pos) {
        mc.unity.adapter.forge.InventoryRoutes.changed(level,pos);
        var holder=levels.get(level);
        if(holder==null)return;
        if(level.getServer().isSameThread())holder.invalidatePos(pos);
        else {
            var key=pos.immutable();
            level.getServer().executeIfPossible(()->{if(levels.get(level)==holder)holder.invalidatePos(key);});
        }
    }
    public static void unloaded(LevelChunk chunk) {
        if(!(chunk.getLevel() instanceof ServerLevel level))return;
        mc.unity.adapter.forge.InventoryRoutes.unloadedChunk(level,chunk.getPos());
        var holder=levels.get(level);if(holder==null)return;
        var pos=chunk.getPos();
        if(level.getServer().isSameThread())holder.invalidateChunk(pos);
        else level.getServer().executeIfPossible(()->{if(levels.get(level)==holder)holder.invalidateChunk(pos);});
    }
    public static void clean(net.minecraft.server.MinecraftServer server) {
        for(var level:server.getAllLevels()){
            var holder=levels.get(level);
            if(holder!=null)holder.clean();
        }
    }
    public static void clear(){levels.clear();}
}
