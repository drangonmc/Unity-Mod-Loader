package mc.unity.adapter.common;

import java.util.*;
import mc.unity.adapter.forge.CancelBus;
import mc.unity.adapter.forge.CommandBus;
import mc.unity.adapter.neoforge.NeoBus;
import mc.unity.core.Events;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.EntityMobGriefingEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.*;
import net.minecraftforge.event.level.*;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.player.UseItemOnBlockEvent;
import net.neoforged.neoforge.event.level.block.CropGrowEvent;
import net.neoforged.neoforge.event.level.BlockGrowFeatureEvent;

public final class InteractionEvents {
    private InteractionEvents(){}
    public interface PierceControl {void unityStopPiercing();}
    private static final List<Class<?>> NEO=List.of(
        net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Start.class,
        net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Stop.class,
        net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Tick.class,
        net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Finish.class,
        net.neoforged.neoforge.event.entity.player.PlayerXpEvent.XpChange.class,
        net.neoforged.neoforge.event.entity.player.PlayerXpEvent.LevelChange.class,
        net.neoforged.neoforge.event.entity.player.ArrowNockEvent.class,
        net.neoforged.neoforge.event.entity.player.ArrowLooseEvent.class,
        net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent.class,
        net.neoforged.neoforge.event.entity.ProjectileImpactEvent.class,
        net.neoforged.neoforge.event.level.ChunkWatchEvent.Watch.class,
        net.neoforged.neoforge.event.level.ChunkWatchEvent.Sent.class,
        net.neoforged.neoforge.event.level.ChunkWatchEvent.UnWatch.class,
        net.neoforged.neoforge.event.level.ExplosionEvent.Start.class,
        net.neoforged.neoforge.event.level.ExplosionEvent.Detonate.class,
        ChunkDataEvent.Save.class,ChunkDataEvent.Load.class,
        UseItemOnBlockEvent.class,CropGrowEvent.Pre.class,CropGrowEvent.Post.class,BlockGrowFeatureEvent.class);
    public static boolean handles(Class<?> subscribed,Set<String> active){
        boolean matched=false;
        for(var type:NEO)if(subscribed.isAssignableFrom(type)){active.add(type.getName());matched=true;}
        return matched;
    }
    public static void wire(){
        Events.XP_PICKUP.listen(p->{
            if(PlayerXpEvent.PickupXp.BUS.hasListeners())
                p.decision()[0]|=ForgeEventFactory.onPlayerPickupXp(p.player(),p.orb());
        });
    }
    public static void clear(){
        for(var b:List.of(BonemealEvent.BUS,NoteBlockEvent.Change.BUS,NoteBlockEvent.Play.BUS,BlockEvent.FluidPlaceBlockEvent.BUS,
                LivingEntityUseItemEvent.Start.BUS,LivingEntityUseItemEvent.Tick.BUS,LivingEntityUseItemEvent.Stop.BUS,
                PlayerXpEvent.XpChange.BUS,PlayerXpEvent.LevelChange.BUS,PlayerXpEvent.PickupXp.BUS,ArrowLooseEvent.BUS,ExplosionEvent.Start.BUS))
            ((CancelBus<?>)b).clearFamily();
        for(var b:List.of(NoteBlockEvent.BUS,BlockEvent.CropGrowEvent.BUS,BlockEvent.CropGrowEvent.Pre.BUS,BlockEvent.CropGrowEvent.Post.BUS,
                LivingEntityUseItemEvent.BUS,LivingEntityUseItemEvent.Finish.BUS,ArrowNockEvent.BUS,
                EntityMobGriefingEvent.BUS,ProjectileImpactEvent.BUS,ExplosionEvent.BUS,ExplosionEvent.Detonate.BUS,
                ChunkWatchEvent.BUS,ChunkWatchEvent.Watch.BUS,ChunkWatchEvent.UnWatch.BUS))
            ((CommandBus<?>)b).clear();
    }
    public static int duration(LivingEntity entity,ItemStack stack,InteractionHand hand,int value,boolean start){
        boolean veto=false;
        if(LivingEntityUseItemEvent.BUS.hasListeners() ||
            (start?LivingEntityUseItemEvent.Start.BUS.hasListeners():LivingEntityUseItemEvent.Tick.BUS.hasListeners())){
            LivingEntityUseItemEvent e=start?new LivingEntityUseItemEvent.Start(entity,stack,value):
                new LivingEntityUseItemEvent.Tick(entity,stack,value);
            LivingEntityUseItemEvent.BUS.post(e);
            veto=start?LivingEntityUseItemEvent.Start.BUS.post(e):LivingEntityUseItemEvent.Tick.BUS.post(e);
            value=e.getDuration();
        }
        if(start && NeoBus.clientEvent(net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Start.class)){
            var e=new net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Start(entity,stack,hand,value);
            e.setCanceled(veto);
            veto|=NeoForge.EVENT_BUS.post(e).isCanceled();
            value=e.getDuration();
        }else if(!start && NeoBus.clientEvent(net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Tick.class)){
            var e=new net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Tick(entity,stack,value);
            e.setCanceled(veto);
            veto|=NeoForge.EVENT_BUS.post(e).isCanceled();
            value=e.getDuration();
        }
        return veto?-1:value;
    }
    public static int start(LivingEntity entity,ItemStack stack,InteractionHand hand){
        return duration(entity,stack,hand,stack.getUseDuration(entity),true);
    }
    public static int tick(LivingEntity entity,ItemStack stack){
        return stack.isEmpty()?entity.getUseItemRemainingTicks():duration(entity,stack,entity.getUsedItemHand(),entity.getUseItemRemainingTicks(),false);
    }
    public static boolean stop(LivingEntity entity,ItemStack stack,int remaining){
        boolean veto=false;
        if(LivingEntityUseItemEvent.BUS.hasListeners() || LivingEntityUseItemEvent.Stop.BUS.hasListeners()){
            var e=new LivingEntityUseItemEvent.Stop(entity,stack,remaining);
            LivingEntityUseItemEvent.BUS.post(e);
            veto=LivingEntityUseItemEvent.Stop.BUS.post(e);
        }
        if(NeoBus.clientEvent(net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Stop.class)){
            var e=new net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Stop(entity,stack,remaining);
            e.setCanceled(veto);
            veto|=NeoForge.EVENT_BUS.post(e).isCanceled();
        }
        return veto;
    }
    public static ItemStack finish(ItemStack stack,Level level,LivingEntity entity){
        boolean forge=LivingEntityUseItemEvent.BUS.hasListeners() || LivingEntityUseItemEvent.Finish.BUS.hasListeners();
        boolean neo=NeoBus.clientEvent(net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Finish.class);
        if(!forge && !neo)return mc.unity.runtime.SurvivalHooks.finish(stack,level,entity);
        int duration=entity.getUseItemRemainingTicks();
        var old=stack.copy();
        var result=mc.unity.runtime.SurvivalHooks.finish(stack,level,entity);
        if(forge){
            var event=new LivingEntityUseItemEvent.Finish(entity,old,duration,result);
            LivingEntityUseItemEvent.BUS.post(event);
            LivingEntityUseItemEvent.Finish.BUS.post(event);
            result=event.getResultStack();
        }
        return neo?EventHooks.onItemUseFinish(entity,old,duration,result):result;
    }
    public static int experience(Player player,int amount,boolean levels){
        boolean cancel=false;
        if(levels){
            if(PlayerXpEvent.LevelChange.BUS.hasListeners()){
                var e=new PlayerXpEvent.LevelChange(player,amount);
                cancel=PlayerXpEvent.LevelChange.BUS.post(e);amount=e.getLevels();
            }
            if(NeoBus.clientEvent(net.neoforged.neoforge.event.entity.player.PlayerXpEvent.LevelChange.class)){
                var e=new net.neoforged.neoforge.event.entity.player.PlayerXpEvent.LevelChange(player,amount);
                e.setCanceled(cancel);cancel|=NeoForge.EVENT_BUS.post(e).isCanceled();amount=e.getLevels();
            }
        }else{
            if(PlayerXpEvent.XpChange.BUS.hasListeners()){
                var e=new PlayerXpEvent.XpChange(player,amount);
                cancel=PlayerXpEvent.XpChange.BUS.post(e);amount=e.getAmount();
            }
            if(NeoBus.clientEvent(net.neoforged.neoforge.event.entity.player.PlayerXpEvent.XpChange.class)){
                var e=new net.neoforged.neoforge.event.entity.player.PlayerXpEvent.XpChange(player,amount);
                e.setCanceled(cancel);cancel|=NeoForge.EVENT_BUS.post(e).isCanceled();amount=e.getAmount();
            }
        }
        return cancel?0:amount;
    }
    public static InteractionResult nock(Level world,Player player,InteractionHand hand,boolean ammo){
        var stack=player.getItemInHand(hand);
        var decision=ArrowNockEvent.BUS.hasListeners()?ForgeEventFactory.onArrowNock(stack,world,player,hand,ammo):null;
        if(decision!=null)return decision;
        return NeoBus.clientEvent(net.neoforged.neoforge.event.entity.player.ArrowNockEvent.class)?
            EventHooks.onArrowNock(stack,world,player,hand,ammo):null;
    }
    public static int release(int charge,ItemStack stack,Level world,LivingEntity user){
        if(!(user instanceof Player player))return charge;
        if(ArrowLooseEvent.BUS.hasListeners())charge=ForgeEventFactory.onArrowLoose(stack,world,player,charge,true);
        if(charge>=0 && NeoBus.clientEvent(net.neoforged.neoforge.event.entity.player.ArrowLooseEvent.class))
            charge=EventHooks.onArrowLoose(stack,world,player,charge,true);
        return charge;
    }
    public static boolean canGrief(boolean initial,ServerLevel level,Entity entity){
        if(entity==null)return initial;
        boolean allowed=initial;
        if(EntityMobGriefingEvent.BUS.hasListeners()){
            var e=new EntityMobGriefingEvent(entity);EntityMobGriefingEvent.BUS.post(e);
            if(!e.getResult().isDefault())allowed=e.getResult().isAllowed();
        }
        if(NeoBus.clientEvent(net.neoforged.neoforge.event.entity.EntityMobGriefingEvent.class)){
            var e=new net.neoforged.neoforge.event.entity.EntityMobGriefingEvent(level,entity);
            e.setCanGrief(allowed);allowed=NeoForge.EVENT_BUS.post(e).canGrief();
        }
        return allowed;
    }
    public static void watch(ServerPlayer player,LevelChunk chunk){
        if(ChunkWatchEvent.Watch.BUS.hasListeners() || ChunkWatchEvent.BUS.hasListeners()){
            var event=new ChunkWatchEvent.Watch(player,chunk,player.level());
            ChunkWatchEvent.BUS.post(event);ChunkWatchEvent.Watch.BUS.post(event);
        }
        if(NeoBus.clientEvent(net.neoforged.neoforge.event.level.ChunkWatchEvent.Watch.class))
            EventHooks.fireChunkWatch(player,chunk,player.level());
    }
    public static void sent(ServerGamePacketListenerImpl connection,ServerLevel level,LevelChunk chunk){
        if(NeoBus.clientEvent(net.neoforged.neoforge.event.level.ChunkWatchEvent.Sent.class))
            EventHooks.fireChunkSent(connection.getPlayer(),chunk,level);
    }
    public static void unwatch(ServerPlayer player,ChunkPos pos){
        if(ChunkWatchEvent.UnWatch.BUS.hasListeners() || ChunkWatchEvent.BUS.hasListeners()){
            var event=new ChunkWatchEvent.UnWatch(player,pos,player.level());
            ChunkWatchEvent.BUS.post(event);ChunkWatchEvent.UnWatch.BUS.post(event);
        }
        if(NeoBus.clientEvent(net.neoforged.neoforge.event.level.ChunkWatchEvent.UnWatch.class))
            EventHooks.fireChunkUnWatch(player,pos,player.level());
    }
    public static boolean travel(Entity entity,TeleportTransition target){
        return !NeoBus.clientEvent(net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent.class) ||
            CommonHooks.onTravelToDimension(entity,target.newLevel().dimension());
    }
    public static boolean phases(){return NeoBus.clientEvent(UseItemOnBlockEvent.class);}
    private static InteractionResult phase(UseOnContext context,UseItemOnBlockEvent.UsePhase phase){
        if(!phases())return null;
        var e=new UseItemOnBlockEvent(context,phase);
        return NeoForge.EVENT_BUS.post(e).isCanceled()?e.getCancellationResult():null;
    }
    public static InteractionResult before(UseOnContext context){
        return phase(context,UseItemOnBlockEvent.UsePhase.ITEM_BEFORE_BLOCK);
    }
    public static InteractionResult after(UseOnContext context){
        return phase(context,UseItemOnBlockEvent.UsePhase.ITEM_AFTER_BLOCK);
    }
    public static InteractionResult block(ItemStack stack,Level level,Player player,InteractionHand hand,BlockHitResult hit){
        if(!phases())return null;
        return phase(new UseOnContext(level,player,hand,stack,hit){},UseItemOnBlockEvent.UsePhase.BLOCK);
    }
    public static BlockState tune(Object next,BlockState state,Level level,BlockPos pos){
        var note=net.minecraft.world.level.block.NoteBlock.NOTE;
        var changed=(BlockState)next;
        if(!NoteBlockEvent.BUS.hasListeners() && !NoteBlockEvent.Change.BUS.hasListeners())return changed;
        int value=net.minecraftforge.common.ForgeHooks.onNoteChange(level,pos,state,state.getValue(note),changed.getValue(note));
        return value<0?null:state.setValue(note,value);
    }
    public static BlockState play(BlockState state,Level level,BlockPos pos){
        if(!NoteBlockEvent.BUS.hasListeners() && !NoteBlockEvent.Play.BUS.hasListeners())return state;
        var note=net.minecraft.world.level.block.NoteBlock.NOTE;
        var instrument=net.minecraft.world.level.block.NoteBlock.INSTRUMENT;
        var event=ForgeEventFactory.onNotePlay(level,pos,state,state.getValue(note),state.getValue(instrument));
        return event==null?null:state.setValue(note,event.getVanillaNoteId()).setValue(instrument,event.getInstrument());
    }
    public static boolean fertilize(ItemStack stack,Level level,BlockPos pos,Player player){
        if(player!=null && BonemealEvent.BUS.hasListeners()){
            int result=ForgeEventFactory.onApplyBonemeal(player,level,pos,level.getBlockState(pos),stack);
            if(result!=0)return result>0;
        }
        return BoneMealItem.growCrop(stack,level,pos);
    }
    public static int growth(int roll,ServerLevel world,BlockPos pos,BlockState state){
        if(BlockEvent.CropGrowEvent.Pre.BUS.hasListeners() || BlockEvent.CropGrowEvent.BUS.hasListeners())
            roll=net.minecraftforge.common.ForgeHooks.onCropsGrowPre(world,pos,state,roll==0)?0:1;
        return NeoBus.clientEvent(CropGrowEvent.Pre.class)?(CommonHooks.canCropGrow(world,pos,state,roll==0)?0:1):roll;
    }
    public static void grew(boolean success,ServerLevel world,BlockPos pos,BlockState prior){
        if(!success || world.getBlockState(pos)==prior)return;
        if(BlockEvent.CropGrowEvent.Post.BUS.hasListeners() || BlockEvent.CropGrowEvent.BUS.hasListeners())
            net.minecraftforge.common.ForgeHooks.onCropsGrowPost(world,pos,prior);
        if(NeoBus.clientEvent(CropGrowEvent.Post.class))
            CommonHooks.fireCropGrowPost(world,pos,prior);
    }
    public static BlockGrowFeatureEvent feature(Holder<ConfiguredFeature<?,?>> old,ServerLevel level,BlockPos pos,RandomSource random){
        return NeoBus.clientEvent(BlockGrowFeatureEvent.class)?EventHooks.fireBlockGrowFeature(level,random,pos,old):null;
    }
    public static boolean blast(ServerExplosion explosion){
        boolean veto=false;
        if(ExplosionEvent.BUS.hasListeners() || ExplosionEvent.Start.BUS.hasListeners()){
            var event=new ExplosionEvent.Start(explosion.level(),explosion);
            ExplosionEvent.BUS.post(event);veto=ExplosionEvent.Start.BUS.post(event);
        }
        if(NeoBus.clientEvent(net.neoforged.neoforge.event.level.ExplosionEvent.Start.class)){
            var event=new net.neoforged.neoforge.event.level.ExplosionEvent.Start(explosion.level(),explosion);
            event.setCanceled(veto);veto|=NeoForge.EVENT_BUS.post(event).isCanceled();
        }
        return veto;
    }
    public static List<Entity> detonate(List<Entity> entities,ServerExplosion explosion,List<BlockPos> blocks){
        if(ExplosionEvent.BUS.hasListeners() || ExplosionEvent.Detonate.BUS.hasListeners()){
            var event=new ExplosionEvent.Detonate(explosion.level(),explosion,blocks,entities);
            ExplosionEvent.BUS.post(event);ExplosionEvent.Detonate.BUS.post(event);
        }
        if(NeoBus.clientEvent(net.neoforged.neoforge.event.level.ExplosionEvent.Detonate.class))
            EventHooks.onExplosionDetonate(explosion.level(),explosion,entities,blocks);
        return entities;
    }
    public static HitResult collision(HitResult hit,Projectile projectile){
        if(impact(projectile,hit))return hit;
        Vec3 end=projectile.position().add(projectile.getDeltaMovement());
        return BlockHitResult.miss(end,Direction.UP,BlockPos.containing(end));
    }
    public static boolean arrowGroup(Projectile projectile,Collection<EntityHitResult> hits){
        return hits.isEmpty() || impact(projectile,hits.iterator().next());
    }
    public static boolean impact(Projectile entity,HitResult hit){
        if(hit.getType()==HitResult.Type.MISS)return true;
        if(ProjectileImpactEvent.BUS.hasListeners()){
            switch(ForgeEventFactory.onProjectileImpactResult(entity,hit)){
                case STOP_AT_CURRENT_NO_DAMAGE -> {entity.discard();return false;}
                case SKIP_ENTITY -> {if(hit instanceof EntityHitResult)return false;}
                case STOP_AT_CURRENT -> {
                    if(entity instanceof net.minecraft.world.entity.projectile.arrow.AbstractArrow arrow)((PierceControl)arrow).unityStopPiercing();
                }
            }
        }
        return !NeoBus.clientEvent(net.neoforged.neoforge.event.entity.ProjectileImpactEvent.class)
            || !EventHooks.onProjectileImpact(entity,hit);
    }
}