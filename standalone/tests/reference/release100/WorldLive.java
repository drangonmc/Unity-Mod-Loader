package qa.release100;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;

/** Isolated game actions. No test content or handler is attached to a machine. */
final class WorldLive {
    private final AtomicInteger loaded=new AtomicInteger(),saved=new AtomicInteger(),lootF=new AtomicInteger(),lootN=new AtomicInteger();
    private int equipmentF,equipmentN,sectionsF,sectionsN,fallsF,fallsN,constructF,constructN;
    private LivingEntity subject;
    private boolean tracking;
    private static void require(boolean condition,String detail){if(!condition)throw new AssertionError(detail);}
    void install(){
        var bus=NeoForge.EVENT_BUS;
        net.minecraftforge.event.entity.EntityEvent.EntityConstructing.BUS.addListener(e->{if(tracking)constructF++;});
        bus.addListener(net.neoforged.neoforge.event.entity.EntityEvent.EntityConstructing.class,e->{if(tracking)constructN++;});
        net.minecraftforge.event.entity.EntityEvent.EnteringSection.BUS.addListener(e->{
            if(e.getEntity()==subject && e.didChunkChange())sectionsF++;
        });
        bus.addListener(net.neoforged.neoforge.event.entity.EntityEvent.EnteringSection.class,e->{
            if(e.getEntity()==subject && e.didChunkChange())sectionsN++;
        });
        net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent.BUS.addListener(e->{
            if(e.getEntity()==subject && e.getSlot()==EquipmentSlot.MAINHAND && e.getTo().is(Items.STICK))equipmentF++;
        });
        bus.addListener(net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent.class,e->{
            if(e.getEntity()==subject && e.getSlot()==EquipmentSlot.MAINHAND && e.getTo().is(Items.STICK))equipmentN++;
        });
        LivingFallEvent.BUS.addListener((Predicate<LivingFallEvent>)e->{
            if(e.getEntity()!=subject)return false;
            fallsF++;e.setDistance(10);return false;
        });
        bus.addListener(net.neoforged.neoforge.event.entity.living.LivingFallEvent.class,e->{
            if(e.getEntity()==subject && e.getDistance()==10){fallsN++;e.setCanceled(true);}
        });
        bus.addListener(net.neoforged.neoforge.event.level.ChunkDataEvent.Save.class,e->{
            if(e.getChunk()!=null && e.getData()!=null && e.getLevel()!=null)saved.incrementAndGet();
        });
        bus.addListener(net.neoforged.neoforge.event.level.ChunkDataEvent.Load.class,e->{
            if(e.getChunk()!=null && e.getData()!=null && e.getType()!=null)loaded.incrementAndGet();
        });
        net.minecraftforge.event.LootTableLoadEvent.BUS.addListener((Predicate<net.minecraftforge.event.LootTableLoadEvent>)e->{
            if(e.getName()!=null && e.getTable()!=null)lootF.incrementAndGet();return false;
        });
        bus.addListener(net.neoforged.neoforge.event.LootTableLoadEvent.class,e->{
            if(e.getRegistries()!=null && e.getTable()!=null && e.getKey().identifier().equals(e.getName()))lootN.incrementAndGet();
        });
    }
    void actions(ServerLevel level){
        tracking=true;
        try{subject=EntityTypes.COW.create(level,EntitySpawnReason.COMMAND);}finally{tracking=false;}
        require(subject!=null && constructN==1 && constructF==1,"construction "+constructF+"/"+constructN);
        subject.snapTo(13,201,14,0,0);
        require(level.addFreshEntity(subject),"admission");
        try{
            subject.setPos(18,201,14);
            require(sectionsF==1 && sectionsN==1,"section move "+sectionsF+"/"+sectionsN);
            subject.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.STICK));
            var updates=LivingEntity.class.getDeclaredMethod("detectEquipmentUpdates");
            updates.setAccessible(true);
            updates.invoke(subject);updates.invoke(subject);
            require(equipmentF==1 && equipmentN==1,"equipment "+equipmentF+"/"+equipmentN);
            float before=subject.getHealth();
            boolean applied=subject.causeFallDamage(18,1,subject.damageSources().fall());
            require(!applied && subject.getHealth()==before && fallsN==1 && fallsF==1,"fall veto "+fallsF+"/"+fallsN);
        }catch(ReflectiveOperationException ex){throw new AssertionError(ex);}
        finally{subject.discard();subject=null;}
        System.out.println("U100_WORLD constructing=1/1 equipment=1/1 section=1/1 fall=1/1 cancelled=true");
    }
    void persistence(){
        require(lootF.get()>0 && lootF.get()==lootN.get(),"loot "+lootF+"/"+lootN);
        require(saved.get()>0,"chunk save");
        System.out.println("U100_RELOAD tables="+lootF+"/"+lootN+" saves="+saved+" reads="+loaded+" PASS");
    }
}
