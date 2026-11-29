package net.fabricmc.fabric.api.networking.v1;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.phys.Vec3;
public final class PlayerLookup {
    private PlayerLookup(){}
    public static Collection<ServerPlayer> all(MinecraftServer server){return List.copyOf(server.getPlayerList().getPlayers());}
    public static Collection<ServerPlayer> level(ServerLevel level){return List.copyOf(level.players());}
    public static Collection<ServerPlayer> tracking(ServerLevel level,ChunkPos pos){return List.copyOf(level.getChunkSource().chunkMap.getPlayers(pos,false));}
    public static Collection<ServerPlayer> tracking(Entity entity){return mc.unity.runtime.EntityPresentation.tracking(entity);}
    public static Collection<ServerPlayer> tracking(BlockEntity tile){return tile.getLevel() instanceof ServerLevel l?tracking(l,new ChunkPos(tile.getBlockPos().getX()>>4,tile.getBlockPos().getZ()>>4)):List.of();}
    public static Collection<ServerPlayer> tracking(ServerLevel level,BlockPos pos){return tracking(level,new ChunkPos(pos.getX()>>4,pos.getZ()>>4));}
    public static Collection<ServerPlayer> around(ServerLevel level,Vec3 pos,double radius){return level.players().stream().filter(p->p.distanceToSqr(pos)<=radius*radius).toList();}
    public static Collection<ServerPlayer> around(ServerLevel level,Vec3i pos,double radius){return around(level,Vec3.atCenterOf(pos),radius);}
}
