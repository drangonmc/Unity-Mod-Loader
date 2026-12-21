package mc.unity.client;
import java.lang.invoke.*;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.client.gui.components.debug.*;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.client.extensions.IBlockEntityRendererExtension;
import mc.unity.adapter.neoforge.NeoBus;

public final class ClientData {
    private static final Set<ReloadableResourceManager> forgeInstalled=Collections.newSetFromMap(new WeakHashMap<>());
    private static final VarHandle LIST;
    private static final Set<ReloadableResourceManager> installed=Collections.newSetFromMap(new WeakHashMap<>());
    private static Map<Identifier,DebugScreenEntry> debugEntries;
    private static Map<DebugScreenProfile,Map<Identifier,DebugScreenEntryStatus>> profiles;
    static{try{LIST=MethodHandles.privateLookupIn(ReloadableResourceManager.class,MethodHandles.lookup()).findVarHandle(ReloadableResourceManager.class,"listeners",List.class);}
        catch(ReflectiveOperationException failure){throw new ExceptionInInitializerError(failure);}}
    @SuppressWarnings("unchecked") public static List<PreparableReloadListener> listeners(ReloadableResourceManager manager){return (List<PreparableReloadListener>)LIST.get(manager);}
    public static List<PreparableReloadListener> reload(List<PreparableReloadListener> original,PackType type,ReloadableResourceManager manager){
        if(type!=PackType.CLIENT_RESOURCES)return original;
        var bus=net.minecraftforge.client.event.RegisterClientReloadListenersEvent.BUS;
        if(bus.hasListeners() && forgeInstalled.add(manager))bus.post(new net.minecraftforge.client.event.RegisterClientReloadListenersEvent(manager));
        if(mc.unity.runtime.Platforms.mayHaveClientModListener(AddClientReloadListenersEvent.class) && !installed.contains(manager)){
            var event=new AddClientReloadListenersEvent(manager);
            mc.unity.runtime.Platforms.clientModEvent(event);var sorted=event.unityOrder();
            original.clear();original.addAll(sorted);installed.add(manager);
        }
        return mc.unity.core.ResourceCallbacks.client(original,type);
    }
    public static Map<Identifier,DebugScreenEntry> entries(Map<Identifier,DebugScreenEntry> data){
        debugEntries=new LinkedHashMap<>(data);return debugEntries;
    }
    public static Map<DebugScreenProfile,Map<Identifier,DebugScreenEntryStatus>> profiles(Map<DebugScreenProfile,Map<Identifier,DebugScreenEntryStatus>> data){
        profiles=new EnumMap<>(data);return Collections.unmodifiableMap(profiles);
    }
    private static boolean registered;
    public static void debug(){
        if(registered || !mc.unity.runtime.Platforms.mayHaveClientModListener(RegisterDebugEntriesEvent.class))return;
        try{Class.forName(DebugScreenEntries.class.getName(),true,DebugScreenEntries.class.getClassLoader());}catch(ClassNotFoundException e){throw new AssertionError(e);}
        var event=new RegisterDebugEntriesEvent(debugEntries,profiles);
        mc.unity.runtime.Platforms.clientModEvent(event);profiles.putAll(event.validateProfiles());registered=true;
    }
    private static final ClassValue<Boolean> customBounds=new ClassValue<>(){
        protected Boolean computeValue(Class<?> type){
            try{return type.getMethod("getRenderBoundingBox",BlockEntity.class).getDeclaringClass()!=IBlockEntityRendererExtension.class;}
            catch(NoSuchMethodException e){throw new IllegalStateException(e);}
        }
    };
    public static boolean customVisible(BlockEntityRenderDispatcher dispatcher,BlockEntity tile,Frustum view){
        var renderer=dispatcher.getRenderer(tile);
        return renderer!=null && (!customBounds.get(renderer.getClass()) || visible(dispatcher,tile,view));
    }
    @SuppressWarnings({"rawtypes","unchecked"}) public static boolean visible(BlockEntityRenderDispatcher dispatcher,BlockEntity tile,Frustum frustum){
        if(frustum==null)return true;
        var renderer=dispatcher.getRenderer(tile);if(renderer==null)return false;
        var box=((IBlockEntityRendererExtension)renderer).getRenderBoundingBox(tile);
        return frustum.isVisible(box);
    }
}
