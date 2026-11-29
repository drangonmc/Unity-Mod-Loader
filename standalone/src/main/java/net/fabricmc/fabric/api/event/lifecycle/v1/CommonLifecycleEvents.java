package net.fabricmc.fabric.api.event.lifecycle.v1;
import mc.unity.adapter.fabric.SessionEvent;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.core.RegistryAccess;
public final class CommonLifecycleEvents {
    public interface TagsLoaded {void onTagsLoaded(RegistryAccess registries,boolean client);}
    public static final Event<TagsLoaded> TAGS_LOADED=new SessionEvent<>(TagsLoaded.class,cbs->(r,c)->{for(var cb:cbs)cb.onTagsLoaded(r,c);});
}
