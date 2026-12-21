package qa.contracts62;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.*;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
public final class FabricChecks {
    static void run(ServerLevel level,ServerPlayer player)throws Exception{
        boolean plugin=Boolean.getBoolean("unity.qa.reader");
        var picks=new ArrayList<Integer>();
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.DIAMOND_PICKAXE));
        for(int x=8;x<=11;x++){
            var at=new BlockPos(x,160,8);
            var block=BuiltInRegistries.BLOCK.getValue(Identifier.parse("surfacefabric:"+(x>=10?"direct":"conditional")));
            var state=block.defaultBlockState();level.setBlockAndUpdate(at,state);
            player.gameMode.destroyBlock(at);
            int xp=SurfaceContract.collect(level,at);picks.add(xp);
            var api=Class.forName("qa.surfacefabric.FabricOre");
            System.out.println("XP62 block="+block.getClass().getName()+" x="+x+" callbacks="+api.getField("invoked").getInt(null)
                +" true="+api.getField("flagTrue").getInt(null)+" xp="+xp+" managed="+Class.forName("net.minecraft.world.level.block.UnityBlockExperience").getMethod("managed",BlockState.class).invoke(null,state));
            SurfaceContract.require(level.getBlockState(at).isAir() && xp==(plugin&&x==9?0:plugin&&x==11?3:5),"Fabric player "+x+" xp "+xp);
        }
        var at=new BlockPos(8,160,8);var state=BuiltInRegistries.BLOCK.getValue(Identifier.parse("surfacefabric:conditional")).defaultBlockState();
        Block.dropResources(state,level,at);int plain=SurfaceContract.collect(level,at);
        Block.dropResources(state,(net.minecraft.world.level.LevelAccessor)level,at,null);int tile=SurfaceContract.collect(level,at);
        Block.dropResources(state,level,at,null,player,player.getMainHandItem());int entity=SurfaceContract.collect(level,at);
        SurfaceContract.require(plain==5 && tile==5 && entity==5,"dropResources "+plain+"/"+tile+"/"+entity);
        System.out.println("U62_FABRIC drops="+picks+" overloads="+plain+"/"+tile+"/"+entity);
    }
}
