package mc.unity.core;
import com.mojang.serialization.Codec;
import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.neoforged.neoforge.common.world.AuxiliaryLightManager;

public final class AuxiliaryLights {
    private static volatile boolean active;
    public static final Attachments.Key<Map<String,Integer>> VALUES=new Attachments.Key<>(){
        public Identifier id(){return Identifier.parse("unity:auxiliary_light");}
        public Codec<Map<String,Integer>> codec(){return Codec.unboundedMap(Codec.STRING,Codec.intRange(1,15)).xmap(value->{if(!value.isEmpty())active=true;return Map.copyOf(value);},value->value);}
    };
    private static Map<String,Integer> values(ChunkAccess chunk){
        if(chunk instanceof ImposterProtoChunk wrapper)chunk=wrapper.getWrapped();
        // Both the codec and setLightAt publish immutable maps. Direct lookup also
        // handles upgrades from ProtoChunk without retaining a stale empty snapshot.
        var stored=Attachments.find((Attachments.Owner)chunk,VALUES);
        return stored==null ? Map.of() : stored;
    }
    public static void clear(){active=false;}
    public static AuxiliaryLightManager get(Level level,BlockPos pos){
        var chunk=level.getChunkAt(pos);
        return new AuxiliaryLightManager(){
            public int getLightAt(BlockPos at){return values(chunk).getOrDefault(Long.toString(at.asLong()),0);}
            public void setLightAt(BlockPos at,int value){
                if((at.getX()>>4)!=chunk.getPos().x() || (at.getZ()>>4)!=chunk.getPos().z())throw new IllegalArgumentException("Position outside light manager chunk");
                if(value<0 || value>15)throw new IllegalArgumentException("Light must be in 0..15");
                synchronized(chunk){
                    if(getLightAt(at)==value)return;
                    if(value>0)active=true;
                    var updated=new HashMap<>(values(chunk));String key=Long.toString(at.asLong());
                    if(value==0)updated.remove(key);else updated.put(key,value);
                    var next=Map.copyOf(updated);Attachments.set((Attachments.Owner)chunk,VALUES,next.isEmpty()?null:next);
                }
                level.getLightEngine().checkBlock(at);
            }
        };
    }
    public static int emission(int vanilla,LightChunkGetter source,long pos){
        if(!active || vanilla==15)return vanilla;
        var chunk=source.getChunkForLighting(BlockPos.getX(pos)>>4,BlockPos.getZ(pos)>>4);
        if(!(chunk instanceof ChunkAccess access))return vanilla;
        return Math.max(vanilla,values(access).getOrDefault(Long.toString(pos),0));
    }
    public static void scan(LightChunk chunk,BiConsumer<BlockPos,BlockState> visit){
        chunk.findBlockLightSources(visit);
        if(active && chunk instanceof ChunkAccess access)for(String key:values(access).keySet()){
            long packed;
            try { packed=Long.parseLong(key); }
            catch(NumberFormatException malformed){continue;}
            var pos=BlockPos.of(packed);
            if(access.isOutsideBuildHeight(pos))continue;
            if ((pos.getX() >> 4)!=access.getPos().x() || (pos.getZ() >> 4)!=access.getPos().z()) continue;
            var state=chunk.getBlockState(pos);
            if(state.getLightEmission()==0)visit.accept(pos,state);
        }
    }
}
