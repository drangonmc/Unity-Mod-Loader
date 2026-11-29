package net.fabricmc.fabric.api.entity.event.v1;
import mc.unity.adapter.fabric.SessionEvent;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.level.ServerPlayer;
public final class ServerPlayerEvents {
    public interface Join {void onJoin(ServerPlayer p);}
    public static final Event<Join> JOIN=new SessionEvent<>(Join.class,list->(p)->{for(var listener:list)listener.onJoin(p);});
    public interface Leave {void onLeave(ServerPlayer p);}
    public static final Event<Leave> LEAVE=new SessionEvent<>(Leave.class,list->(p)->{for(var listener:list)listener.onLeave(p);});
    public interface AfterRespawn {void afterRespawn(ServerPlayer old,ServerPlayer player,boolean alive);}
    public static final Event<AfterRespawn> AFTER_RESPAWN=new SessionEvent<>(AfterRespawn.class,list->(old,player,alive)->{for(var listener:list)listener.afterRespawn(old,player,alive);});
    public interface CopyFrom {void copyFromPlayer(ServerPlayer old,ServerPlayer player,boolean alive);}
    public static final Event<CopyFrom> COPY_FROM=new SessionEvent<>(CopyFrom.class,list->(old,player,alive)->{for(var listener:list)listener.copyFromPlayer(old,player,alive);});
}
