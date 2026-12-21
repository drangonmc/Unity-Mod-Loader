package mc.unity.runtime;

import java.lang.invoke.*;
import java.util.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;

/** Server-thread state for plugin visibility overrides and temporary entities. */
public final class EntityPresentation {
    private static final class State {
        volatile boolean persistent=true, visible=true;
        final Map<UUID,Map<Object,Boolean>> overrides=new HashMap<>();
    }
    private static final Map<Entity,State> states=Collections.synchronizedMap(new WeakHashMap<>());
    private static volatile boolean used;
    private static final VarHandle TRACKED;
    private static final MethodHandle UPDATE;
    private static final VarHandle SEEN;
    static {
        try{
            var type=Class.forName("net.minecraft.server.level.ChunkMap$TrackedEntity");
            TRACKED=MethodHandles.privateLookupIn(ChunkMap.class,MethodHandles.lookup()).findVarHandle(ChunkMap.class,"entityMap",it.unimi.dsi.fastutil.ints.Int2ObjectMap.class);
            SEEN=MethodHandles.privateLookupIn(type,MethodHandles.lookup()).findVarHandle(type,"seenBy",Set.class);
            UPDATE=MethodHandles.privateLookupIn(type,MethodHandles.lookup()).findVirtual(type,"updatePlayer",MethodType.methodType(void.class,ServerPlayer.class));
        }catch(ReflectiveOperationException e){throw new ExceptionInInitializerError(e);}
    }
    private static State edit(Entity e){used=true;return states.computeIfAbsent(e,k->new State());}
    public static boolean canSave(Entity e){if(!used)return true;var s=states.get(e);return s==null || s.persistent;}
    public static void persistent(Entity e,boolean value){edit(e).persistent=value;}
    public static boolean defaultVisible(Entity e){var s=states.get(e);return s==null || s.visible;}
    public static boolean visible(Entity e,ServerPlayer p){
        if(!used)return true;
        var s=states.get(e);if(s==null)return true;
        synchronized(s){
            var requests=s.overrides.get(p.getUUID());
            if(requests==null || requests.isEmpty())return s.visible;
            return !requests.containsValue(false);
        }
    }
    public static void defaultVisible(Entity e,boolean value){
        var state=edit(e);
        synchronized(state){
            if(state.visible==value)return;
            state.visible=value;
            if(value){
                state.overrides.values().forEach(requests -> requests.values().removeIf(Boolean.TRUE::equals));
                state.overrides.values().removeIf(Map::isEmpty);
            }
        }
        if(e.level() instanceof ServerLevel level)for(var player:level.players())refresh(level,e,player);
    }
    public static void visible(Entity e,ServerPlayer player,Object plugin,boolean value){
        var state=edit(e);
        synchronized(state){
            UUID id=player.getUUID();
            // Explicit hides must still win over other plugins' positive grants on a hidden-by-default entity.
            if(value && state.visible){
                var requests=state.overrides.get(id);
                if(requests!=null){requests.remove(plugin);if(requests.isEmpty())state.overrides.remove(id);}
            }else state.overrides.computeIfAbsent(id,k->new IdentityHashMap<>()).put(plugin,value);
        }
        if(e.level()==player.level())refresh(player.level(),e,player);
    }
    public static void forgetViewer(UUID viewer){
        synchronized(states){
            for(var state:states.values())synchronized(state){state.overrides.remove(viewer);}
        }
    }
    public static void release(Object plugin){
        Map<Entity,State> snapshot;
        synchronized(states){snapshot=new IdentityHashMap<>(states);}
        for(var entry:snapshot.entrySet()){
            var state=entry.getValue();var changed=new ArrayList<UUID>();
            synchronized(state){
                state.overrides.forEach((id,map)->{if(map.remove(plugin)!=null)changed.add(id);});
                state.overrides.values().removeIf(Map::isEmpty);
            }
            var entity=entry.getKey();
            if(entity.level() instanceof ServerLevel level)for(var id:changed){
                var viewer=level.getServer().getPlayerList().getPlayer(id);
                if(viewer!=null && viewer.level()==level)refresh(level,entity,viewer);
            }
        }
    }
    public static List<ServerPlayer> tracking(Entity entity){
        if(!(entity.level() instanceof ServerLevel level))throw new IllegalArgumentException("Tracking requires a server entity");
        var entry=((it.unimi.dsi.fastutil.ints.Int2ObjectMap<?>)TRACKED.get(level.getChunkSource().chunkMap)).get(entity.getId());
        if(entry==null)return List.of();
        @SuppressWarnings("unchecked") var players=(Set<net.minecraft.server.network.ServerPlayerConnection>)SEEN.get(entry);
        return players.stream().map(net.minecraft.server.network.ServerPlayerConnection::getPlayer).toList();
    }
    private static void refresh(ServerLevel level,Entity e,ServerPlayer p){
        var tracked=((it.unimi.dsi.fastutil.ints.Int2ObjectMap<?>)TRACKED.get(level.getChunkSource().chunkMap)).get(e.getId());
        if(tracked!=null)try{UPDATE.invoke(tracked,p);}catch(RuntimeException|Error ex){throw ex;}catch(Throwable ex){throw new IllegalStateException(ex);}
    }
    public static void clear(){states.clear();used=false;}
}
