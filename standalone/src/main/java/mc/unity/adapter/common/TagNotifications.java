package mc.unity.adapter.common;
import mc.unity.adapter.fabric.LoaderView;
import mc.unity.adapter.neoforge.NeoBus;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.ReloadableServerResources;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;

public final class TagNotifications {
    public static void server(ReloadableServerResources resources,RegistryAccess access){
        if(!LoaderView.upstream())CommonLifecycleEvents.TAGS_LOADED.invoker().onTagsLoaded(access,false);
        if(NeoBus.clientEvent(TagsUpdatedEvent.class)||NeoBus.clientEvent(TagsUpdatedEvent.ServerDataLoad.class))
            NeoForge.EVENT_BUS.post(new TagsUpdatedEvent.ServerDataLoad(resources,access));
    }
    public static void client(RegistryAccess access,boolean local){
        if(!LoaderView.upstream())CommonLifecycleEvents.TAGS_LOADED.invoker().onTagsLoaded(access,true);
        if(NeoBus.clientEvent(TagsUpdatedEvent.class)||NeoBus.clientEvent(TagsUpdatedEvent.ClientPacketReceived.class))
            NeoForge.EVENT_BUS.post(new TagsUpdatedEvent.ClientPacketReceived(access,local));
    }
}
