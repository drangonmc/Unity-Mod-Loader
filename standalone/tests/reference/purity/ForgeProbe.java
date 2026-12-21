package qa.unity53.forge;
import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.core.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.*;
import net.minecraftforge.fml.event.lifecycle.*;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.level.BlockEvent;
@Mod("unity53forge")
public class ForgeProbe {
    int messages,farmland,portals;
    boolean measuring,veto;
    static boolean observeOnly; static int attempts;
    public ForgeProbe(){
        var context=ModLoadingContext.get();var bus=context.getContainer().getModBusGroup();
        InterModEnqueueEvent.getBus(bus).addListener(e->{
            if(!InterModComms.sendTo("unity53forge","roundtrip",()->"direct"))throw new AssertionError("IMC target");
            e.enqueueWork(()->InterModComms.sendTo("unity53forge","roundtrip",()->"queued"));
        });
        InterModProcessEvent.getBus(bus).addListener(e->{
            var list=e.getIMCStream("roundtrip"::equals).map(m->m.messageSupplier().get()).toList();
            if(!list.equals(List.of("direct","queued")))throw new AssertionError("IMC "+list);messages=list.size();
        });
        BlockEvent.BlockToolModificationEvent.BUS.addListener((java.util.function.Predicate<BlockEvent.BlockToolModificationEvent>)e->{
            if(!measuring)return false;
            attempts++;
            if(e.getFinalState()!=e.getState())throw new AssertionError("original Forge state not visible");
            if(observeOnly)return false;
            if(veto)return true;
            e.setFinalState(Blocks.GOLD_BLOCK.defaultBlockState());return false;
        });
        BlockEvent.FarmlandTrampleEvent.BUS.addListener((java.util.function.Predicate<BlockEvent.FarmlandTrampleEvent>)e->{
            if(measuring){farmland++;return veto;}return false;
        });
        BlockEvent.PortalSpawnEvent.BUS.addListener((java.util.function.Predicate<BlockEvent.PortalSpawnEvent>)e->{
            if(measuring){portals++;return veto;}return false;
        });
        RegisterCommandsEvent.BUS.addListener(e->e.getDispatcher().register(Commands.literal("unity53forge").requires(s->s.getEntity()==null).executes(c->{
            try {
                var method=net.minecraft.world.item.AxeItem.class.getDeclaredMethod("evaluateNewBlockState",net.minecraft.world.level.Level.class,net.minecraft.core.BlockPos.class,net.minecraft.world.entity.player.Player.class,net.minecraft.world.level.block.state.BlockState.class);
                if(method.getReturnType()!=java.util.Optional.class || !java.lang.reflect.Modifier.isPrivate(method.getModifiers()))throw new AssertionError("changed vanilla axe descriptor");
            }catch(NoSuchMethodException failure){throw new AssertionError(failure);}
            if(messages!=2)throw new AssertionError("Missing Forge messages");
            var world=c.getSource().getLevel();var player=world.getServer().getPlayerList().getPlayerByName("VolumeA");
            var pos=player.blockPosition().above(4);var old=world.getBlockState(pos);var hand=player.getMainHandItem().copy();
            try{
                measuring=true;
                for(var item:List.of(Items.IRON_AXE,Items.IRON_SHOVEL,Items.IRON_HOE)){
                    var base=item==Items.IRON_AXE?Blocks.OAK_LOG:Blocks.GRASS_BLOCK;
                    world.setBlockAndUpdate(pos,base.defaultBlockState());world.removeBlock(pos.above(),false);
                    player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(item));
                    var ctx=new UseOnContext(player,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false));
                    var originalHits=attempts;
                    if(item==Items.IRON_HOE){
                        observeOnly=true;
                        item.useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(pos),Direction.DOWN,pos,false)));
                        observeOnly=false;
                        if(!world.getBlockState(pos).is(base))throw new AssertionError("bottom till");
                    }
                    if(item==Items.IRON_AXE){
                        world.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
                        item.useOn(ctx);
                        if(attempts<=originalHits || !world.getBlockState(pos).is(Blocks.GOLD_BLOCK))throw new AssertionError("custom action on stone");
                        world.setBlockAndUpdate(pos,base.defaultBlockState());
                    }
                    veto=true;item.useOn(ctx);if(!world.getBlockState(pos).is(base))throw new AssertionError("veto "+item);
                    veto=false;item.useOn(ctx);if(!world.getBlockState(pos).is(Blocks.GOLD_BLOCK))throw new AssertionError("modify "+item);
                }
                
                var crop=Blocks.FARMLAND.defaultBlockState();world.setBlockAndUpdate(pos,crop);veto=true;
                // A player provides the vanilla trample predicate independently of the mob griefing rule.
                boolean shield=player.getAbilities().invulnerable;
                try{
                    player.getAbilities().invulnerable=true;Blocks.FARMLAND.fallOn(world,crop,pos,player,8);
                    if(!world.getBlockState(pos).is(Blocks.FARMLAND))throw new AssertionError("field veto");
                    veto=false;Blocks.FARMLAND.fallOn(world,crop,pos,player,8);
                    if(!world.getBlockState(pos).is(Blocks.DIRT)||farmland<2)throw new AssertionError("field allow");
                }finally{player.getAbilities().invulnerable=shield;}
                var corner=pos.above(4);var changed=new LinkedHashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
                try{
                    for(int dx=0;dx<4;dx++)for(int dy=0;dy<5;dy++){
                        var q=corner.offset(dx,dy,0);changed.put(q,world.getBlockState(q));world.setBlock(q,(dx==0||dx==3||dy==0||dy==4?Blocks.OBSIDIAN:Blocks.AIR).defaultBlockState(),2);
                    }
                    var inside=corner.offset(1,1,0);veto=true;world.setBlockAndUpdate(inside,Blocks.FIRE.defaultBlockState());
                    if(world.getBlockState(inside).is(Blocks.NETHER_PORTAL))throw new AssertionError("portal veto");
                    world.removeBlock(inside,false);veto=false;world.setBlockAndUpdate(inside,Blocks.FIRE.defaultBlockState());
                    if(!world.getBlockState(inside).is(Blocks.NETHER_PORTAL)||portals<2)throw new AssertionError("portal allow");
                }finally{changed.forEach((q,prior)->world.setBlock(q,prior,2));}
            }finally{measuring=false;player.setItemInHand(InteractionHand.MAIN_HAND,hand);world.setBlockAndUpdate(pos,old);}
            System.out.println("U53 FORGE imc=2 axe/shovel/hoe cancelled and modified; farmland and portal veto/allow");return 1;
        })));
    }
}
