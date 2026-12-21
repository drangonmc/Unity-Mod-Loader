package qa.previous62;

import java.util.*;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.AABB;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod("previous62")
public final class Previous {
    private MinecraftServer server;
    public Previous(){
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class,e->{server=e.getServer();server.overworld().setChunkForced(0,0,true);});
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class,e->{
            if(server==null || !server.overworld().isPositionEntityTicking(new BlockPos(8,160,8)) ||
                !server.overworld().isPositionTickingWithEntitiesLoaded(ChunkPos.pack(0,0))) return;
            var active=server;server=null;
            try{observe(active);}catch(Exception failure){throw new AssertionError(failure);}
        });
    }
    private void observe(MinecraftServer server)throws Exception{
        var level=server.overworld();var p=new ServerPlayer(server,level,new GameProfile(new UUID(0,6272),"Observer"),ClientInformation.createDefault());
        p.getAbilities().mayBuild=true;p.setPos(8.5,160,6);p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.DIAMOND_PICKAXE));
        var count=ExperienceOrb.class.getDeclaredField("count");count.setAccessible(true);
        List<Integer> xp=new ArrayList<>();
        for(int x=8;x<=11;x++){
            var pos=new BlockPos(x,160,8);
            var id=Identifier.parse("surfacefabric:"+(x>=10?"direct":"conditional"));
            level.setBlockAndUpdate(pos,BuiltInRegistries.BLOCK.getValue(id).defaultBlockState());p.gameMode.destroyBlock(pos);
            if(!level.getBlockState(pos).isAir())throw new AssertionError("blocked by unrelated listener");
            int total=0;for(var orb:level.getEntitiesOfClass(ExperienceOrb.class,new AABB(pos).inflate(3))){total+=count.getInt(orb)*orb.getValue();orb.discard();}
            xp.add(total);
        }
        System.out.println("B62_PREVIOUS "+xp);
    }
}
