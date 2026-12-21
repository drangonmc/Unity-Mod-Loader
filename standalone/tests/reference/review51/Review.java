package qa.unity51;
import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.*;
import net.minecraft.stats.Stats;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.storage.*;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
@Mod("unity51review")
public class Review {
    public static net.minecraft.core.BlockPos source;
    public static boolean observed;
    public static void directions(net.minecraft.core.BlockPos pos,net.minecraft.core.Direction skipped,List<net.minecraft.core.BlockPos> targets){
        if(!pos.equals(source))return;
        check(skipped==net.minecraft.core.Direction.WEST,"lost orientation seed");
        var expected=Arrays.stream(net.minecraft.world.level.redstone.NeighborUpdater.UPDATE_ORDER)
            .filter(d->d!=net.minecraft.core.Direction.WEST && d!=net.minecraft.core.Direction.UP).map(pos::relative).toList();
        check(targets.equals(expected),"wrong debug directions "+targets);
        observed=true;
    }
    private boolean checking;
    private int adjust;
    private int picked,tosses;
    private static void check(boolean value,String detail){if(!value)throw new AssertionError(detail);}
    static final class Parent extends Pig {
        final Piece part;
        Parent(Level w){super(EntityTypes.PIG,w);part=new Piece(this);}
        public boolean isMultipartEntity(){return true;}
        public PartEntity<?>[] getParts(){return new PartEntity<?>[]{part};}
    }
    static final class Piece extends PartEntity<Parent>{
        Piece(Parent p){super(p);}
        protected void defineSynchedData(SynchedEntityData.Builder b){}
        protected void readAdditionalSaveData(ValueInput i){}
        protected void addAdditionalSaveData(ValueOutput o){}
        public boolean hurtServer(ServerLevel w,DamageSource s,float damage){return false;}
    }
    public Review(){
        var bus=NeoForge.EVENT_BUS;
        bus.addListener(net.neoforged.neoforge.event.level.BlockEvent.NeighborNotifyEvent.class,e->{if(e.getPos().equals(source))e.getNotifiedSides().remove(net.minecraft.core.Direction.UP);});
        bus.addListener(ItemEntityPickupEvent.Pre.class,e->{if(checking && adjust!=0)e.getItemEntity().getItem().grow(adjust);});
        bus.addListener(ItemEntityPickupEvent.Post.class,e->{if(checking){check(e.getOriginalStack().getCount()==10&&e.getCurrentStack().getCount()==6,"partial event quantities");picked++;}});
        bus.addListener(ItemTossEvent.class,e->{if(checking){tosses++;e.setCanceled(true);}});
        bus.addListener(MobEffectEvent.Remove.class,e->{if(checking && e.getEntity() instanceof Parent)e.setCanceled(true);});
        bus.addListener(RegisterCommandsEvent.class,e->e.getDispatcher().register(Commands.literal("unity51review").requires(s->s.getEntity()==null).executes(ctx->{
            var player=ctx.getSource().getServer().getPlayerList().getPlayers().getFirst();
            try{verify(player);}catch(ReflectiveOperationException ex){throw new IllegalStateException(ex);}
            System.out.println("U51 REVIEW pickup=4 remaining=6 post=1 dropStats=0 effectsRetained=true partDurability=1 dragonPartsIsolated=true");return 1;
        })));
    }
    private void verify(ServerPlayer p)throws ReflectiveOperationException{
        var world=p.level();var inv=p.getInventory();var saved=new ArrayList<ItemStack>();int selected=inv.getSelectedSlot();
        for(int i=0;i<36;i++){saved.add(inv.getItem(i).copy());inv.setItem(i,new ItemStack(Items.STONE,64));}
        var parent=new Parent(world);parent.setPos(p.position());parent.part.setPos(p.position().add(3,0,0));
        checking=true;picked=tosses=0;
        try{
            source=p.blockPosition().above(3);observed=false;
            try{world.updateNeighborsAtExceptFromFacing(source,net.minecraft.world.level.block.Blocks.STONE,net.minecraft.core.Direction.WEST,null);check(observed,"no filtered task");}
            finally{source=null;}
            inv.setSelectedSlot(0);inv.setItem(0,new ItemStack(Items.FLINT,60));int stat=p.getStats().getValue(Stats.ITEM_PICKED_UP,Items.FLINT);
            var item=new ItemEntity(world,p.getX(),p.getY(),p.getZ(),new ItemStack(Items.FLINT,10));
            item.playerTouch(p);check(picked==1 && item.getItem().getCount()==6 && inv.getItem(0).getCount()==64 && p.getStats().getValue(Stats.ITEM_PICKED_UP,Items.FLINT)==stat+4,"partial pickup");
            for(int delta:new int[]{-4,2}){
                adjust=delta;var full=new ItemEntity(world,p.getX(),p.getY(),p.getZ(),new ItemStack(Items.FLINT,10));
                full.playerTouch(p);check(picked==1 && full.getItem().getCount()==10+delta && p.getStats().getValue(Stats.ITEM_PICKED_UP,Items.FLINT)==stat+4,"Pre stack edit counted as pickup");
            }
            adjust=0;
            int itemStat=p.getStats().getValue(Stats.ITEM_DROPPED,Items.FLINT),all=p.getStats().getValue(Stats.CUSTOM,Stats.DROP);
            p.drop(false);check(tosses==1 && p.getStats().getValue(Stats.ITEM_DROPPED,Items.FLINT)==itemStat && p.getStats().getValue(Stats.CUSTOM,Stats.DROP)==all,"vetoed toss statistics");
            check(world.addFreshEntity(parent),"custom mob spawn");
            for(var dragonPart:world.dragonParts())check(dragonPart.getId()!=parent.part.getId(),"custom part in dragon-only API");
            EntityTypeTest<Entity,Piece> type=EntityTypeTest.forClass(Piece.class);var bounds=parent.part.getBoundingBox();
            check(world.getEntityOrPart(parent.part.getId())==parent.part && world.getEntities((Entity)null,bounds,t->true).contains(parent.part)
                && world.getEntities(type,bounds,t->true).contains(parent.part),"part lookup");
            parent.addEffect(new MobEffectInstance(MobEffects.SPEED,200));
            check(!parent.removeAllEffects() && parent.hasEffect(MobEffects.SPEED),"all effects vetoed");
            var sword=new ItemStack(Items.IRON_SWORD);inv.setItem(0,sword);
            var hit=Player.class.getDeclaredMethod("itemAttackInteraction",Entity.class,ItemStack.class,DamageSource.class,boolean.class);
            hit.setAccessible(true);hit.invoke(p,parent.part,sword,p.damageSources().playerAttack(p),true);
            check(sword.getDamageValue()==1,"part weapon durability "+sword.getDamageValue());
        }finally{
            checking=false;adjust=0;parent.discard();for(int i=0;i<36;i++)inv.setItem(i,saved.get(i));inv.setSelectedSlot(selected);p.inventoryMenu.broadcastChanges();
        }
        check(world.getEntityOrPart(parent.part.getId())==null,"removed part retained");
    }
}
