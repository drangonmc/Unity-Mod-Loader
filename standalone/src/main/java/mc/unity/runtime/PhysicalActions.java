package mc.unity.runtime;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

/** Vetoes are applied before lighting, redstone and ownership state changes. */
public final class PhysicalActions {
    private PhysicalActions(){}
    public static boolean physical(Entity raw,BlockPos pos){
        var host=SurvivalHooks.host(raw.level());
        return host==null || host.physical(raw,pos) && !raw.isRemoved();
    }
    public static int count(Level level,AABB bounds,Class<? extends Entity> kind,BlockPos pos,boolean weighted){
        var selected=level.getEntitiesOfClass(kind,bounds,EntitySelector.NO_SPECTATORS.and(entity->!entity.isIgnoringBlockTriggers()));
        if(selected.isEmpty())return 0;
        var host=SurvivalHooks.host(level);
        if(host==null || (!weighted && level.getBlockState(pos).getValueOrElse(BlockStateProperties.POWERED,false)))return selected.size();
        int accepted=0;
        for(var entity:selected){
            if(!physical(entity,pos))continue;
            if(!weighted)return 1;
            accepted++;
        }
        return accepted;
    }
    public static boolean trip(Entity entity,Level level,BlockPos pos,boolean powered){
        return entity.isIgnoringBlockTriggers() || !powered &&
            level.getBlockState(pos).getValueOrElse(BlockStateProperties.ATTACHED,false) && !physical(entity,pos);
    }
    public static boolean glide(LivingEntity raw,boolean enabled){
        if(raw.isFallFlying()==enabled)return true;
        var host=SurvivalHooks.host(raw.level());
        return host==null || host.glide(raw,enabled);
    }
    public static int roll(int chance,LivingEntity animal,Player player){
        if(chance!=0 || !(player instanceof ServerPlayer who))return chance;
        if(!mc.unity.adapter.common.WorldEvents.tame(animal,player))return 1;
        var host=SurvivalHooks.host(who.level());
        return host==null || host.tame(animal,who) && animal.isAlive()?0:1;
    }
    public static boolean tie(Leashable subject,Entity holder,Player player,InteractionHand hand){
        if(!(player instanceof ServerPlayer who) || !(subject instanceof Entity raw))return true;
        var host=SurvivalHooks.host(raw.level());
        if(host==null)return true;
        var old=subject.getLeashHolder();
        return host.tie(raw,holder,who,hand) && !raw.isRemoved() && old==subject.getLeashHolder();
    }
    public static boolean release(Leashable subject,Player player,InteractionHand hand,boolean drop){
        if(!(subject instanceof Entity raw))return false;
        var host=SurvivalHooks.host(raw.level());
        var owner=subject.getLeashHolder();
        int result=(host==null || !(player instanceof ServerPlayer who))?(drop?1:0):host.untie(raw,who,hand,drop,"PLAYER_UNLEASH");
        if(result<0 || owner!=subject.getLeashHolder())return false;
        if(result>0)subject.dropLeash();else subject.removeLeash();
        return true;
    }
    public static void automatic(Leashable subject,boolean drop,boolean distance){
        if(!(subject instanceof Entity raw))return;
        var host=SurvivalHooks.host(raw.level());
        var owner=subject.getLeashHolder();
        String reason=distance?"DISTANCE":raw.isAlive()?"HOLDER_GONE":"LEASHED_GONE";
        int result=host==null?(drop?1:0):host.untie(raw,null,null,drop,reason);
        if(result<0 || subject.getLeashHolder()!=owner)return;
        if(result>0)subject.dropLeash();else subject.removeLeash();
    }
    private record Source(Entity subject,Entity attacker){}
    private static final ThreadLocal<Source> FIRE=new ThreadLocal<>();
    static Entity igniter(Entity target){
        var cause=FIRE.get();return cause!=null && cause.subject()==target?cause.attacker():null;
    }
    public static void light(Entity target,float seconds,Entity source){
        var before=FIRE.get();FIRE.set(new Source(target,source));
        try{target.igniteForSeconds(seconds);}
        finally{if(before==null)FIRE.remove();else FIRE.set(before);}
    }
}
