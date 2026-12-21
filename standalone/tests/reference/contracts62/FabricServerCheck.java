package qa.fabricserver62;
import java.util.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.AABB;

public final class FabricServerCheck implements ModInitializer {
    private boolean pending;
    public void onInitialize(){
        ServerLifecycleEvents.SERVER_STARTED.register(s->{s.overworld().setChunkForced(0,0,true);pending=true;});
        ServerTickEvents.END_SERVER_TICK.register(s->{
            if(!pending || !s.overworld().isPositionEntityTicking(new BlockPos(8,160,8)) || !s.overworld().isPositionTickingWithEntitiesLoaded(ChunkPos.pack(0,0)))return;
            pending=false;try{verify(s);}catch(Exception failure){throw new AssertionError(failure);}
        });
    }
    private static int collect(ServerLevel level,BlockPos pos)throws Exception{
        var count=ExperienceOrb.class.getDeclaredField("count");count.setAccessible(true);int amount=0;
        for(var orb:level.getEntitiesOfClass(ExperienceOrb.class,new AABB(pos).inflate(3))){amount+=orb.getValue()*count.getInt(orb);orb.discard();}
        return amount;
    }
    static void verify(MinecraftServer server)throws Exception{
        var level=server.overworld();var p=new ServerPlayer(server,level,new GameProfile(new UUID(0,6282),"FabricXP"),ClientInformation.createDefault());
        p.getAbilities().mayBuild=true;p.setPos(8.5,160,7);var tool=new ItemStack(Items.DIAMOND_PICKAXE);
        tool.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH),1);
        p.setItemInHand(InteractionHand.MAIN_HAND,tool);var at=new BlockPos(8,160,8);
        for(String id:new String[]{"surfacefabric:conditional","surfacefabric:direct"}){
            level.setBlockAndUpdate(at,BuiltInRegistries.BLOCK.getValue(Identifier.parse(id)).defaultBlockState());p.gameMode.destroyBlock(at);
            int got=collect(level,at);if(got!=5)throw new AssertionError(id+" "+got);
        }
        level.setBlockAndUpdate(at,Blocks.SPAWNER.defaultBlockState());p.gameMode.destroyBlock(at);
        int spawner=collect(level,at);if(spawner<15 || spawner>43)throw new AssertionError("Silk vanilla spawner "+spawner);
        System.out.println("FABRIC62_NATIVE conditional=5 direct=5 spawner="+spawner);
    }
}
