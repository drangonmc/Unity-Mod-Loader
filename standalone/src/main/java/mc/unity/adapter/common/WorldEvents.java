package mc.unity.adapter.common;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.resources.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.minecraftforge.event.ForgeEventFactory;
import mc.unity.adapter.neoforge.NeoBus;
import mc.unity.adapter.forge.CancelBus;
import mc.unity.adapter.forge.CommandBus;

/** Common game events for both SDKs. Each observer sees the previous platform's decision. */
public final class WorldEvents {
    private WorldEvents(){}
    public interface Lookups { HolderLookup.Provider unityRegistries(); }
    public static boolean handles(Class<?> subscribed,Set<String> active){
        boolean matched=false;
        for(var event:List.of(EntityEvent.EntityConstructing.class,EntityEvent.EnteringSection.class,EntityMountEvent.class,
                BlockEvent.FarmlandTrampleEvent.class,AnimalTameEvent.class,LivingEquipmentChangeEvent.class,LivingFallEvent.class,
                net.neoforged.neoforge.event.LootTableLoadEvent.class)){
            if(subscribed.isAssignableFrom(event)){matched=true;active.add(event.getName());}
        }
        return matched;
    }
    public static void clear(){
        for(var bus:List.of(net.minecraftforge.event.entity.EntityEvent.EnteringSection.BUS,
                net.minecraftforge.event.entity.EntityEvent.EntityConstructing.BUS,
                net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent.BUS))
            ((CommandBus<?>)bus).clear();
        for(var bus:List.of(net.minecraftforge.event.entity.EntityMountEvent.BUS,
                net.minecraftforge.event.entity.living.AnimalTameEvent.BUS,net.minecraftforge.event.entity.living.LivingFallEvent.BUS,
                net.minecraftforge.event.LootTableLoadEvent.BUS))
            ((CancelBus<?>)bus).clearFamily();
    }
    public static void constructed(Entity entity){
        var forge=net.minecraftforge.event.entity.EntityEvent.EntityConstructing.BUS;
        if(forge.hasListeners())forge.post(new net.minecraftforge.event.entity.EntityEvent.EntityConstructing(entity));
        if(NeoBus.clientEvent(EntityEvent.EntityConstructing.class))
            NeoForge.EVENT_BUS.post(new EntityEvent.EntityConstructing(entity));
    }
    public static void section(Object raw,long previous,long current){
        if(previous==current || !(raw instanceof Entity entity))return;
        if(net.minecraftforge.event.entity.EntityEvent.EnteringSection.BUS.hasListeners())
            ForgeEventFactory.onEntityEnterSection(entity,previous,current);
        if(NeoBus.clientEvent(EntityEvent.EnteringSection.class))
            NeoForge.EVENT_BUS.post(new EntityEvent.EnteringSection(entity,previous,current));
    }
    public static boolean trample(Entity entity,Level level,BlockPos pos,BlockState state,double distance,boolean denied){
        if(!NeoBus.clientEvent(BlockEvent.FarmlandTrampleEvent.class))return !denied;
        var event=new BlockEvent.FarmlandTrampleEvent(level,pos,state,distance,entity);
        event.setCanceled(denied);
        return !NeoForge.EVENT_BUS.post(event).isCanceled() && !denied;
    }
    public static boolean mount(Entity entity,Entity vehicle,boolean enter){
        boolean veto=net.minecraftforge.event.entity.EntityMountEvent.BUS.hasListeners() &&
            !ForgeEventFactory.canMountEntity(entity,vehicle,enter);
        if(NeoBus.clientEvent(EntityMountEvent.class)){
            var event=new EntityMountEvent(entity,vehicle,entity.level(),enter);
            event.setCanceled(veto);veto|=NeoForge.EVENT_BUS.post(event).isCanceled();
        }
        return !veto;
    }
    public static boolean tame(LivingEntity entity,Player player){
        if(!(entity instanceof Animal animal))return true;
        boolean veto=net.minecraftforge.event.entity.living.AnimalTameEvent.BUS.hasListeners() &&
                ForgeEventFactory.onAnimalTame(animal,player);
        if(NeoBus.clientEvent(AnimalTameEvent.class)){
            var event=new AnimalTameEvent(animal,player);event.setCanceled(veto);
            veto|=NeoForge.EVENT_BUS.post(event).isCanceled();
        }
        return !veto;
    }
    public static boolean equipment(boolean changed,LivingEntity entity,EquipmentSlot slot,ItemStack old,ItemStack current){
        if(!changed)return false;
        if(net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent.BUS.hasListeners())
            ForgeEventFactory.onLivingEquipmentChange(entity,slot,old,current);
        if(NeoBus.clientEvent(LivingEquipmentChangeEvent.class))
            NeoForge.EVENT_BUS.post(new LivingEquipmentChangeEvent(entity,slot,old,current));
        return true;
    }
    public record Fall(double distance,float multiplier){}
    public static Fall fall(LivingEntity entity,double distance,float multiplier){
        boolean veto=false;
        if(net.minecraftforge.event.entity.living.LivingFallEvent.BUS.hasListeners()){
            var event=ForgeEventFactory.onLivingFall(entity,distance,multiplier);
            if(event==null)veto=true;
            else {distance=event.getDistance();multiplier=event.getDamageMultiplier();}
        }
        if(NeoBus.clientEvent(LivingFallEvent.class)){
            var event=new LivingFallEvent(entity,distance,multiplier);event.setCanceled(veto);
            veto|=NeoForge.EVENT_BUS.post(event).isCanceled();
            distance=event.getDistance();multiplier=event.getDamageMultiplier();
        }
        return veto?null:new Fall(distance,multiplier);
    }
    public static void loot(Map<Identifier,Object> tables,RegistryOps<?> ops){
        boolean forge=net.minecraftforge.event.LootTableLoadEvent.BUS.hasListeners();
        boolean neo=NeoBus.clientEvent(net.neoforged.neoforge.event.LootTableLoadEvent.class);
        if(!forge && !neo)return;
        HolderLookup.Provider provider=null;
        for(var entries=tables.entrySet().iterator();entries.hasNext();){
            var row=entries.next();
            if(!(row.getValue() instanceof LootTable table) || table==LootTable.EMPTY)continue;
            if(forge){
                var event=new net.minecraftforge.event.LootTableLoadEvent(row.getKey(),table);
                if(net.minecraftforge.event.LootTableLoadEvent.BUS.post(event) || event.getTable()==null){
                    entries.remove();continue;
                }
                table=event.getTable();
            }
            if(neo){
                if(provider==null)provider=net.neoforged.neoforge.common.CommonHooks.extractLookupProvider(ops);
                table=net.neoforged.neoforge.event.EventHooks.loadLootTable(provider,row.getKey(),table);
            }
            if(table==null)entries.remove();else row.setValue(table);
        }
    }
}
