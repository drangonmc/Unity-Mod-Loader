package net.neoforged.neoforge.client.event;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.*;
import net.neoforged.neoforge.event.SortedReloadListenerEvent;
import net.neoforged.neoforge.client.resources.VanillaClientListeners;

public class AddClientReloadListenersEvent extends SortedReloadListenerEvent implements net.neoforged.fml.event.IModBusEvent{
    public AddClientReloadListenersEvent(ReloadableResourceManager manager){this(mc.unity.client.ClientData.listeners(manager));}
    private AddClientReloadListenersEvent(List<PreparableReloadListener> previous){super(previous,names(previous));}
    private static NameLookup names(List<PreparableReloadListener> listeners){
        var ids=new IdentityHashMap<PreparableReloadListener,Identifier>();
        for(int i=0;i<listeners.size();i++){
            var l=listeners.get(i);var key=VanillaClientListeners.getNameForClass(l.getClass());
            ids.put(l,key==null?Identifier.fromNamespaceAndPath("unity","client_listener/"+i):key);
        }
        return ids::get;
    }
}
