package mc.unity.core;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;

public final class ResourceCallbacks {
    private record Edge(Identifier before,Identifier after){}
    private static final class Batch {
        final Map<Identifier,PreparableReloadListener> entries=new LinkedHashMap<>();
        final Set<Edge> edges=new LinkedHashSet<>();
    }
    private static final Map<PackType,Batch> types=new EnumMap<>(PackType.class);
    public static synchronized void register(PackType type,Identifier id,PreparableReloadListener listener){
        var batch=types.computeIfAbsent(type,k->new Batch());var old=batch.entries.putIfAbsent(Objects.requireNonNull(id),Objects.requireNonNull(listener));
        if(old!=null && old!=listener)throw new IllegalArgumentException("Duplicate reload listener "+id);
    }
    public static synchronized void order(PackType type,Identifier before,Identifier after){
        types.computeIfAbsent(type,k->new Batch()).edges.add(new Edge(before,after));
    }
    public static List<PreparableReloadListener> client(List<PreparableReloadListener> listeners,PackType type){
        return type==PackType.CLIENT_RESOURCES?append(listeners,type):listeners;
    }
    public static synchronized List<PreparableReloadListener> append(List<PreparableReloadListener> vanilla,PackType type){
        var batch=types.get(type);if(batch==null || batch.entries.isEmpty())return vanilla;
        var remaining=new LinkedHashSet<>(batch.entries.keySet());var list=new ArrayList<>(vanilla);
        for(var edge:batch.edges)if(!remaining.contains(edge.before) || !remaining.contains(edge.after))
            throw new IllegalArgumentException("Unsupported ordering against an unknown reload listener: "+edge);
        while(!remaining.isEmpty()){
            var next=remaining.stream().filter(id->batch.edges.stream().noneMatch(e->e.after.equals(id) && remaining.contains(e.before)))
                .findFirst().orElseThrow(()->new IllegalArgumentException("Reload listener ordering cycle "+remaining));
            remaining.remove(next);list.add(batch.entries.get(next));
        }
        return List.copyOf(list);
    }
    public static synchronized void clear(){types.clear();}
}
