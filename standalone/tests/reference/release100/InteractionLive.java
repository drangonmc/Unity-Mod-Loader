package qa.release100;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.*;
import net.minecraftforge.event.level.ChunkWatchEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.UseItemOnBlockEvent;

/** Only listeners and vanilla operations on the two-player test world. */
final class InteractionLive {
    private ServerPlayer actor;
    private boolean cancel;
    private final List<String> order=new ArrayList<>(),phases=new ArrayList<>();
    private int watched,neoWatched,sent,unwatched,neoUnwatched;
    private int forgeDetonate,neoDetonate,starts,nock,loose;
    private static void check(boolean ok,String detail){if(!ok)throw new AssertionError(detail);}
    void install(){
        var bus=NeoForge.EVENT_BUS;
        ChunkWatchEvent.Watch.BUS.addListener(e->watched++);
        ChunkWatchEvent.UnWatch.BUS.addListener(e->unwatched++);
        bus.addListener(net.neoforged.neoforge.event.level.ChunkWatchEvent.Watch.class,e->neoWatched++);
        bus.addListener(net.neoforged.neoforge.event.level.ChunkWatchEvent.UnWatch.class,e->neoUnwatched++);
        bus.addListener(net.neoforged.neoforge.event.level.ChunkWatchEvent.Sent.class,e->sent++);
        PlayerXpEvent.XpChange.BUS.addListener((Predicate<PlayerXpEvent.XpChange>)e->{
            if(e.getEntity()!=actor)return false;
            order.add("xpF");e.setAmount(e.getAmount()+1);return cancel;
        });
        bus.addListener(EventPriority.NORMAL,true,net.neoforged.neoforge.event.entity.player.PlayerXpEvent.XpChange.class,e->{
            if(e.getEntity()!=actor)return;
            order.add(e.isCanceled()?"xpV":"xpN");e.setAmount(e.getAmount()*2);
        });
        PlayerXpEvent.LevelChange.BUS.addListener((Predicate<PlayerXpEvent.LevelChange>)e->{
            if(e.getEntity()!=actor)return false;
            order.add("levelF");e.setLevels(e.getLevels()+1);return false;
        });
        bus.addListener(net.neoforged.neoforge.event.entity.player.PlayerXpEvent.LevelChange.class,e->{
            if(e.getEntity()!=actor)return;
            order.add("levelN");if(cancel)e.setCanceled(true);
        });
        LivingEntityUseItemEvent.Start.BUS.addListener((Predicate<LivingEntityUseItemEvent.Start>)e->{
            if(e.getEntity()!=actor)return false;
            order.add("startF");e.setDuration(8);return cancel;
        });
        bus.addListener(EventPriority.NORMAL,true,net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Start.class,e->{
            if(e.getEntity()!=actor)return;
            check(e.getHand()==InteractionHand.MAIN_HAND && e.getDuration()==8,"start hand and duration");
            order.add(e.isCanceled()?"startV":"startN");e.setDuration(4);
        });
        LivingEntityUseItemEvent.Tick.BUS.addListener((Predicate<LivingEntityUseItemEvent.Tick>)e->{
            if(e.getEntity()!=actor)return false;
            order.add("tickF");e.setDuration(2);return false;
        });
        bus.addListener(net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Tick.class,e->{
            if(e.getEntity()==actor){order.add("tickN");e.setDuration(1);}
        });
        LivingEntityUseItemEvent.Stop.BUS.addListener((Predicate<LivingEntityUseItemEvent.Stop>)e->{
            if(e.getEntity()!=actor)return false;
            order.add("stopF");return true;
        });
        bus.addListener(EventPriority.NORMAL,true,net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Stop.class,e->{
            if(e.getEntity()==actor && e.isCanceled())order.add("stopV");
        });
        LivingEntityUseItemEvent.Finish.BUS.addListener(e->{
            if(e.getEntity()==actor){
                check(e.getItem().is(Items.MILK_BUCKET) && e.getResultStack().is(Items.BUCKET),"milk remainder");
                order.add("finishF");e.setResultStack(new ItemStack(Items.GLASS_BOTTLE));
            }
        });
        bus.addListener(net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Finish.class,e->{
            if(e.getEntity()==actor && e.getResultStack().is(Items.GLASS_BOTTLE))order.add("finishN");
        });
        ArrowNockEvent.BUS.addListener(e->{if(e.getEntity()==actor)nock++;});
        bus.addListener(net.neoforged.neoforge.event.entity.player.ArrowNockEvent.class,e->{
            if(e.getEntity()==actor){nock++;e.setAction(InteractionResult.FAIL);}
        });
        ArrowLooseEvent.BUS.addListener((Predicate<ArrowLooseEvent>)e->{
            if(e.getEntity()==actor)loose++;return false;
        });
        bus.addListener(net.neoforged.neoforge.event.entity.player.ArrowLooseEvent.class,e->{
            if(e.getEntity()==actor){loose++;e.setCanceled(true);}
        });
        bus.addListener(UseItemOnBlockEvent.class,e->{
            if(e.getPlayer()==actor && e.getItemStack().is(Items.STICK)){
                phases.add(e.getUsePhase().name());e.cancelWithResult(InteractionResult.FAIL);
            }
        });
        bus.addListener(net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent.class,e->{
            if(e.getEntity()==actor){order.add("travel");e.setCanceled(true);}
        });
        ExplosionEvent.Start.BUS.addListener((Predicate<ExplosionEvent.Start>)e->{
            if(actor==null)return false;starts++;return cancel;
        });
        ExplosionEvent.Detonate.BUS.addListener(e->{
            if(actor!=null){forgeDetonate++;check(!e.getAffectedBlocks().isEmpty(),"explosion block list");}
        });
        bus.addListener(net.neoforged.neoforge.event.level.ExplosionEvent.Detonate.class,e->{
            if(actor!=null){neoDetonate++;e.getAffectedBlocks().clear();e.getAffectedEntities().clear();}
        });
    }
    void run(ServerLevel level,ServerPlayer player){
        actor=player;
        int xp=player.totalExperience,levels=player.experienceLevel;
        cancel=true;player.giveExperiencePoints(1);player.giveExperienceLevels(1);
        check(player.totalExperience==xp && player.experienceLevel==levels,"cancelled points/levels");
        cancel=false;player.giveExperiencePoints(1);player.giveExperienceLevels(1);
        check(player.totalExperience==xp+4 && player.experienceLevel==levels+2,"changed points/levels");
        check(order.equals(List.of("xpF","xpV","levelF","levelN","xpF","xpN","levelF","levelN")),"xp events "+order);
        order.clear();
        var hand=InteractionHand.MAIN_HAND;
        var original=player.getItemInHand(hand);
        player.setItemInHand(hand,new ItemStack(Items.SHIELD));
        cancel=true;player.startUsingItem(hand);check(!player.isUsingItem(),"cancelled start");
        cancel=false;player.startUsingItem(hand);check(player.getUseItemRemainingTicks()==4,"duration");
        player.releaseUsingItem();check(!player.isUsingItem(),"release cleanup");
        player.setItemInHand(hand,new ItemStack(Items.MILK_BUCKET));
        player.startUsingItem(hand);
        try{
            var m=LivingEntity.class.getDeclaredMethod("updateUsingItem",ItemStack.class);
            m.setAccessible(true);m.invoke(player,player.getUseItem());
        }catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
        check(!player.isUsingItem() && player.getMainHandItem().is(Items.GLASS_BOTTLE),"finish result");
        check(order.equals(List.of("startF","startV","startF","startN","stopF","stopV","startF","startN","tickF","tickN","finishF","finishN")),"order "+order);
        order.clear();
        ItemStack bow=new ItemStack(Items.BOW);
        var off=player.getOffhandItem();var ammo=new ItemStack(Items.ARROW,4);
        player.setItemInHand(hand,bow);player.setItemInHand(InteractionHand.OFF_HAND,ammo);
        check(Items.BOW.use(level,player,hand)==InteractionResult.FAIL && !player.isUsingItem() && nock==2,"bow nock "+nock);
        check(!Items.BOW.releaseUsing(bow,level,player,bow.getUseDuration(player)-22) && loose==2 &&
            ammo.getCount()==4 && bow.getDamageValue()==0,"cancelled shot "+loose);
        player.setItemInHand(InteractionHand.OFF_HAND,off);
        var pos=new BlockPos(10,200,10);var stick=new ItemStack(Items.STICK);
        player.setItemInHand(hand,stick);
        var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false);
        check(level.getBlockState(pos).useItemOn(stick,level,player,hand,hit)==InteractionResult.FAIL,"block veto");
        check(stick.useOn(new UseOnContext(player,hand,hit))==InteractionResult.FAIL,"item veto");
        check(phases.equals(List.of("BLOCK","ITEM_AFTER_BLOCK")),"phases "+phases);
        player.setItemInHand(hand,original);
        var before=player.position();
        check(player.teleport(new TeleportTransition(level,before.add(9,0,0),Vec3.ZERO,0,0,TeleportTransition.DO_NOTHING))==null
            && player.position().equals(before) && order.equals(List.of("travel")),"teleport veto");
        var center=new BlockPos(24,204,24);
        level.setBlockAndUpdate(center,Blocks.GLASS.defaultBlockState());
        for(boolean denied:new boolean[]{true,false}){
            cancel=denied;
            level.explode(null,24.5,204.5,24.5,2.5f,Level.ExplosionInteraction.BLOCK);
            check(level.getBlockState(center).is(Blocks.GLASS),"explosion edited protected list");
            check(forgeDetonate==(denied?0:1) && neoDetonate==forgeDetonate,"detonation "+forgeDetonate+"/"+neoDetonate);
        }
        check(starts==2 && watched==neoWatched && watched>0 && sent>0,"chunk watch "+watched+"/"+neoWatched+"/"+sent);
        actor=null;
        System.out.println("U100_INTERACTIONS points=4 levels=2 start=cancel/4 stop=cancel finish=bottle bow=4/0 use="+phases+" travel=cancel blast=2/1 watch="+watched+" sent="+sent);
    }
    void finish(){
        check(unwatched>0 && unwatched==neoUnwatched,"unwatch "+unwatched+"/"+neoUnwatched);
        System.out.println("U100_UNWATCH forge="+unwatched+" neo="+neoUnwatched);
    }
}
