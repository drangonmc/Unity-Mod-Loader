package mc.unity.adapter.neoforge;

import java.util.*;
import mc.unity.core.Events;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.server.permission.PermissionAPI;
import net.neoforged.neoforge.server.permission.events.PermissionGatherEvent;

public final class Gameplay52 {
    static boolean listens(Class<?> type,Set<String> listeners){
        boolean supported=false;
        for(var event:List.of(PermissionGatherEvent.Nodes.class,PermissionGatherEvent.Handler.class)){
            if(type.isAssignableFrom(event)){listeners.add(event.getName());supported=true;}
        }
        return supported;
    }
    public static void install(){
        Events.SERVER_ABOUT_TO_START.listen(NeoBiomes::apply);
        Events.SERVER_STARTING.listen(s->PermissionAPI.initializePermissionAPI());
        Events.SERVER_STOPPED.listen(s->PermissionAPI.unityClose());
    }
}
