package mc.unity.adapter.neoforge;

import java.util.*;
import net.minecraft.core.Holder;
import net.minecraft.util.TriState;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.*;

public final class Gameplay50 {
    private static final List<Class<? extends Event>> EVENTS=List.of(ItemTossEvent.class,ItemEntityPickupEvent.Pre.class,
        ItemEntityPickupEvent.Post.class,MobEffectEvent.Expired.class,MobEffectEvent.Added.class,MobEffectEvent.Applicable.class,
        MobEffectEvent.Remove.class,PlayerContainerEvent.Open.class,PlayerContainerEvent.Close.class);
    static boolean listen(Class<?> base,Set<String> types) {
        boolean found=false;
        for(var type:EVENTS)if(base.isAssignableFrom(type)){types.add(type.getName());found=true;}
        return found;
    }
    public static void menu(Player player,AbstractContainerMenu menu,boolean open){
        if(menu==player.inventoryMenu)return;
        mc.unity.adapter.common.PlaySignals.menu(player,menu,open);
        if(open && NeoBus.clientEvent(PlayerContainerEvent.Open.class))NeoForge.EVENT_BUS.post(new PlayerContainerEvent.Open(player,menu));
        if(!open && NeoBus.clientEvent(PlayerContainerEvent.Close.class))NeoForge.EVENT_BUS.post(new PlayerContainerEvent.Close(player,menu));
    }
    public static boolean applicable(LivingEntity mob,MobEffectInstance effect,Entity source) {
        if(!NeoBus.clientEvent(MobEffectEvent.Applicable.class))return mob.canBeAffected(effect);
        return NeoForge.EVENT_BUS.post(new MobEffectEvent.Applicable(mob,effect,source)).getApplicationResult();
    }
    public static int added(LivingEntity mob,MobEffectInstance previous,MobEffectInstance next,Entity source) {
        int decision=mc.unity.runtime.EffectActions.effect(mob,previous,next,source,false,false);
        if(decision>=0 && NeoBus.clientEvent(MobEffectEvent.Added.class))
            NeoForge.EVENT_BUS.post(new MobEffectEvent.Added(mob,previous,next,source));
        return decision;
    }
    public static boolean removed(LivingEntity mob,Holder<MobEffect> key) {
        var old=mob.getEffect(key);
        if(NeoBus.clientEvent(MobEffectEvent.Remove.class) && NeoForge.EVENT_BUS.post(new MobEffectEvent.Remove(mob,key)).isCanceled())return true;
        return old!=null && mc.unity.runtime.EffectActions.effect(mob,old,null,null,false,false)<0;
    }
    public static void filterCopy(Map<Holder<MobEffect>,MobEffectInstance> copy,LivingEntity mob){
        copy.values().removeIf(effect->(NeoBus.clientEvent(MobEffectEvent.Remove.class) &&
            NeoForge.EVENT_BUS.post(new MobEffectEvent.Remove(mob,effect)).isCanceled()) ||
            mc.unity.runtime.EffectActions.effect(mob,effect,null,null,true,false)<0);
    }
    public static Map<Holder<MobEffect>,MobEffectInstance> removalView(Map<Holder<MobEffect>,MobEffectInstance> active,Map<Holder<MobEffect>,MobEffectInstance> selected){
        if(active.equals(selected))return active;
        return new AbstractMap<>() {
            public Set<Entry<Holder<MobEffect>,MobEffectInstance>> entrySet(){return active.entrySet();}
            public void clear(){selected.forEach(active::remove);}
        };
    }
    public static boolean expired(LivingEntity mob,MobEffectInstance effect){
        return NeoBus.clientEvent(MobEffectEvent.Expired.class) && NeoForge.EVENT_BUS.post(new MobEffectEvent.Expired(mob,effect)).isCanceled()
            || mc.unity.runtime.EffectActions.effect(mob,effect,null,null,false,true)<0;
    }
    public static TriState pickup(ItemEntity item,Player player) {
        return NeoBus.clientEvent(ItemEntityPickupEvent.Pre.class)?NeoForge.EVENT_BUS.post(new ItemEntityPickupEvent.Pre(player,item)).canPickup():TriState.DEFAULT;
    }
    public static ItemStack copyPickup(ItemStack stack){
        return NeoBus.clientEvent(ItemEntityPickupEvent.Post.class)?stack.copy():null;
    }
    public static void picked(ItemEntity item, Player player,ItemStack before){
        if(before!=null)NeoForge.EVENT_BUS.post(new ItemEntityPickupEvent.Post(player,item,before));
    }
    private static final class Toss {
        final Player player;
        boolean posted;
        Toss(Player player){this.player=player;}
    }
    private static final ThreadLocal<Toss> tossing=new ThreadLocal<>();
    public static boolean captureToss(Entity entity,Entity owner){
        var current=tossing.get();
        return current!=null && !current.posted && current.player==owner && entity instanceof ItemEntity;
    }
    public static ItemEntity beforeStats(ItemEntity item,Player player){
        var current=tossing.get();
        if(item==null || current==null || current.posted || current.player!=player)return item;
        current.posted=true;
        return NeoForge.EVENT_BUS.post(new ItemTossEvent(item,player)).isCanceled()?null:item;
    }
    public static ItemEntity toss(Player player,ItemStack stack,boolean around,boolean trace){
        if(!NeoBus.clientEvent(ItemTossEvent.class) || player.level().isClientSide())return player.drop(stack,around,trace);
        var outer=tossing.get();tossing.set(new Toss(player));
        ItemEntity item;
        try{item=beforeStats(player.drop(stack,around,trace),player);}
        finally{if(outer==null)tossing.remove();else tossing.set(outer);}
        if(item!=null)mc.unity.core.LivingFlow.spawn(player.level(),item,player);
        return item;
    }
}
