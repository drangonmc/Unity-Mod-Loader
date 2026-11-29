package net.fabricmc.fabric.api.resource.v1;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import mc.unity.core.ResourceCallbacks;
public interface ResourceLoader {
    static ResourceLoader get(PackType type){return Handles.valueOf(type.name());}
    void registerReloadListener(Identifier id,PreparableReloadListener listener);
    void addListenerOrdering(Identifier before,Identifier after);
    enum Handles implements ResourceLoader {
        SERVER_DATA, CLIENT_RESOURCES;
        public void registerReloadListener(Identifier id,PreparableReloadListener listener){ResourceCallbacks.register(PackType.valueOf(name()),id,listener);}
        public void addListenerOrdering(Identifier before,Identifier after){ResourceCallbacks.order(PackType.valueOf(name()),before,after);}
    }
}
