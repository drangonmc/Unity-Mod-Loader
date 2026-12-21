package qa.review62;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.decoration.*;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.*;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod("worldpolicyprobe")
public final class WorldProbe {
    private boolean pending;
    public WorldProbe() {
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class,e->{e.getServer().overworld().setChunkForced(0,0,true);pending=true;});
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class,e->{
            var level=e.getServer().overworld();
            if(!pending || !level.isPositionEntityTicking(new BlockPos(8,200,8)))return;
            pending=false;
            try { check(level); } catch(ReflectiveOperationException problem){throw new IllegalStateException(problem);}
        });
    }
    private static void require(boolean value,String what) {if(!value)throw new AssertionError(what);}
    private static UseOnContext context(ServerPlayer p,BlockPos pos,Direction face) {
        return new UseOnContext(p,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(pos),face,pos,false));
    }
    private static void check(ServerLevel w) throws ReflectiveOperationException {
        var p=new ServerPlayer(w.getServer(),w,new GameProfile(new UUID(0,943),"WorldWitness"),ClientInformation.createDefault());
        p.getAbilities().mayBuild=true;p.setPos(6,205,6);
        var horse=EntityTypes.HORSE.create(w,EntitySpawnReason.COMMAND);
        horse.setTamed(true);horse.hurtServer(w,w.damageSources().generic(),1F);
        var wolf=EntityTypes.WOLF.create(w,EntitySpawnReason.COMMAND);
        wolf.hurtServer(w,w.damageSources().generic(),1F);
        var at=new BlockPos(6,204,6);
        w.setBlockAndUpdate(at,Blocks.STONE.defaultBlockState());
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.FLINT_AND_STEEL));
        p.getMainHandItem().useOn(context(p,at,Direction.UP));
        require(w.getBlockState(at.above()).isAir(),"ignition");
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.ITEM_FRAME,2));
        p.getMainHandItem().useOn(context(p,at,Direction.EAST));
        require(p.getMainHandItem().getCount()==2 && w.getEntitiesOfClass(ItemFrame.class,new AABB(at).inflate(2)).isEmpty(),"frame placement");
        var frame=new ItemFrame(w,at.east(),Direction.EAST);w.addFreshEntity(frame);
        frame.hurtServer(w,w.damageSources().playerAttack(p),1);
        frame.move(MoverType.SELF,new Vec3(.5,0,0));
        require(!frame.isRemoved(),"protected frame removed");
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.APPLE,3));
        var one=p.getInventory().removeItem(p.getInventory().getSelectedSlot(),1);
        require(p.drop(one,false,true)==null && p.getMainHandItem().getCount()==3,"player drop");
        for(int i=0;i<36;i++)p.getInventory().setItem(i,new ItemStack(Items.STONE,64));
        var chest=new net.minecraft.world.SimpleContainer(27);
        var menu=net.minecraft.world.inventory.ChestMenu.threeRows(44,p.getInventory(),chest);
        p.containerMenu=menu;
        menu.setCarried(new ItemStack(Items.APPLE,5));
        for(var input:java.util.List.of(net.minecraft.world.inventory.ContainerInput.PICKUP,net.minecraft.world.inventory.ContainerInput.QUICK_MOVE)) for(int button:new int[]{0,1}){
            menu.clicked(-999,button,input,p);
            require(menu.getCarried().is(Items.APPLE) && menu.getCarried().getCount()==5,"canceled cursor "+button);
        }
        menu.setCarried(ItemStack.EMPTY);
        chest.setItem(0,new ItemStack(Items.EMERALD,7));
        for(int button:new int[]{0,1}){
            menu.clicked(0,button,net.minecraft.world.inventory.ContainerInput.THROW,p);
            require(chest.getItem(0).is(Items.EMERALD) && chest.getItem(0).getCount()==7,"canceled slot "+button);
        }
        for(int i=0;i<36;i++)require(p.getInventory().getItem(i).is(Items.STONE) && p.getInventory().getItem(i).getCount()==64,"full inventory changed");
        p.containerMenu=p.inventoryMenu;
        System.out.println("U63_REFUNDS cursor=5 sourceSlot=7 fullSlots=36");
        var policy=Class.forName("mc.unity.runtime.ProtectionHooks");
        var refundKey=policy.getField("REFUNDS").get(null);
        var attachments=Class.forName("mc.unity.core.Attachments");
        var owner=Class.forName("mc.unity.core.Attachments$Owner");
        var key=Class.forName("mc.unity.core.Attachments$Key");
        var find=attachments.getMethod("find",owner,key);
        attachments.getMethod("set",owner,key,Object.class).invoke(null,p,refundKey,java.util.List.of(new ItemStack(Items.DIAMOND,3)));
        p.setHealth(0);
        policy.getMethod("returnPending",ServerPlayer.class).invoke(null,p);
        require(find.invoke(null,p,refundKey)!=null,"dead player consumed pending return");
        policy.getMethod("deathRefunds",ServerPlayer.class,boolean.class).invoke(null,p,true);
        require(find.invoke(null,p,refundKey)!=null,"keepInventory lost return");
        policy.getMethod("deathRefunds",ServerPlayer.class,boolean.class).invoke(null,p,false);
        require(find.invoke(null,p,refundKey)==null,"death copied pending return");
        int dropped=w.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,p.getBoundingBox().inflate(4)).stream()
            .map(net.minecraft.world.entity.item.ItemEntity::getItem).filter(stack->stack.is(Items.DIAMOND)).mapToInt(ItemStack::getCount).sum();
        require(dropped==3,"lost pending death drops "+dropped);
        p.setHealth(20);
        System.out.println("U64_REFUNDS deadHeld=true keepHeld=true dropped=3");
        var piston=at.north(2);var extended=Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING,Direction.NORTH).setValue(PistonBaseBlock.EXTENDED,true);
        w.setBlock(piston,extended,2);extended.triggerEvent(w,piston,1,Direction.NORTH.get3DDataValue());
        require(w.getBlockState(piston).getValue(PistonBaseBlock.EXTENDED),"piston retract");
        var ground=at.offset(4,2,4);
        for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++) w.setBlock(ground.offset(x,-1,z),Blocks.STONE.defaultBlockState(),2);
        var mob=EntityTypes.ENDERMAN.create(w,EntitySpawnReason.COMMAND);mob.setPos(ground.getX()+.5,ground.getY(),ground.getZ()+.5);
        mob.setCarriedBlock(Blocks.DIRT.defaultBlockState());
        var ctor=Class.forName(EnderMan.class.getName()+"$EndermanLeaveBlockGoal").getDeclaredConstructor(EnderMan.class);
        ctor.setAccessible(true);var task=(Goal)ctor.newInstance(mob);
        for(int i=0;i<20;i++)task.tick();
        require(mob.getCarriedBlock()!=null,"enderman placed block");
        var fire=at.offset(0,7,0);
        w.getGameRules().set(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER,-1,w.getServer());
        w.setBlockAndUpdate(fire.below(),Blocks.NETHERRACK.defaultBlockState());
        w.setBlockAndUpdate(fire.east(),Blocks.OAK_LEAVES.defaultBlockState());
        w.setBlockAndUpdate(fire,Blocks.FIRE.defaultBlockState());
        for(int seed=0;seed<120;seed++)w.getBlockState(fire).tick(w,fire,RandomSource.create(seed));
        require(w.getBlockState(fire.east()).is(Blocks.OAK_LEAVES),"fire consumed protected leaves");
        System.out.println("WORLD62 protected=true");
    }
}
