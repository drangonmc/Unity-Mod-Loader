package mc.unity.adapter.forge;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.*;
import java.lang.ref.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.chunk.LevelChunk;

/** Associate topology reads during network discovery with their owning block entity. */
public final class InventoryRoutes {
    private static final int MAX_POSITIONS = 2048;
    private static volatile Map<Level, World> worlds = Map.of();
    private static final ThreadLocal<Reads> reading = new ThreadLocal<>();

    private static final class Reads {
        final Level world;
        final long origin;
        boolean expanded;
        Watch cached;
        final LongOpenHashSet positions = new LongOpenHashSet();
        boolean overflow;
        Reads(Level world,long origin) { this.world = world; this.origin=origin; }
        void add(long position) {
            if (overflow || !positions.add(position)) return;
            expanded = true;
            if (positions.size() > MAX_POSITIONS) {
                positions.clear();
                overflow = true;
            }
        }
    }

    private static final class World {
        final Map<BlockEntity, Reads> traces = new WeakHashMap<>();
        final Cells blocks = new Cells(), chunks = new Cells();
        Cell global = new Cell();
        long revision;
        boolean closed;
        synchronized void change(long pos, boolean chunk) {
            revision++;
            global.invalid = true;
            (chunk ? chunks : blocks).invalidate(pos);
        }
    }
    private static final class Cell {
        boolean invalid;
        // A router can discover more nodes after the first quote. Extend all live
        // observers without invalidating the old footprint or discarding actual edits.
        final Set<Watch> observers=Collections.newSetFromMap(new WeakHashMap<>());
    }
    private static final class Entry extends WeakReference<Cell> {
        final long key;
        Entry(long key, Cell cell, ReferenceQueue<Cell> queue){super(cell,queue);this.key=key;}
    }
    private static final class Cells {
        final Map<Long,Entry> entries = new HashMap<>();
        final ReferenceQueue<Cell> expired = new ReferenceQueue<>();
        void clean(){
            Entry ref;
            while((ref=(Entry)expired.poll())!=null)entries.remove(ref.key,ref);
        }
        Cell get(long key){
            clean();
            Entry ref=entries.get(key);
            Cell cell=ref==null?null:ref.get();
            if(cell==null){cell=new Cell();entries.put(key,new Entry(key,cell,expired));}
            return cell;
        }
        Cell find(long key) {
            var entry = entries.get(key);
            return entry == null ? null : entry.get();
        }
        void invalidate(long key){
            clean();
            Entry ref=entries.remove(key);
            Cell cell=ref==null?null:ref.get();
            if(cell!=null)cell.invalid=true;
        }
    }

    static final class Watch {
        final World world;
        final Set<Cell> cells=Collections.newSetFromMap(new IdentityHashMap<>());
        private long checked;
        Watch(World world, LongOpenHashSet positions, long start) {
            this.world=world;
            synchronized(world){
                if(world.closed || start!=world.revision)throw changed();
                checked=start;
                if(positions==null){
                    if(world.global.invalid)world.global=new Cell();
                    cells.add(world.global);
                }else{

                    var chunks=new LongOpenHashSet();
                    for(var it=positions.iterator();it.hasNext();){
                        long p=it.nextLong();
                        subscribe(p);
                        if(chunks.add(chunk(p)))cells.add(world.chunks.get(chunk(p)));
                    }

                }
            }
        }
        private void subscribe(long pos) {
            var cell=world.blocks.get(pos);
            if (cells.add(cell)) cell.observers.add(this);
        }

        void expand(Reads trace) {
            // Preserve all prior subscriptions; a previously invalidated cell may not be renewed.
            if (trace.overflow || cells.size() > MAX_POSITIONS * 2) {
                if (world.global.invalid) world.global = new Cell();
                cells.add(world.global);
                return;
            }
            for (var it=trace.positions.iterator(); it.hasNext();) {
                long key=it.nextLong();
                subscribe(key);
                cells.add(world.chunks.get(chunk(key)));
            }
        }
        private boolean valid() {
            synchronized(world){
                if(world.closed)return false;
                if(checked==world.revision)return true;
                for(var cell:cells)if(cell.invalid)return false;
                checked=world.revision;
                return true;
            }
        }
        void validate(){if(!valid())throw changed();}
        private ConcurrentModificationException changed() {
            return new ConcurrentModificationException("Inventory network topology changed");
        }
    }
    private static long chunk(long pos) {
        return ChunkPos.pack(BlockPos.getX(pos) >> 4,BlockPos.getZ(pos) >> 4);
    }
    private static World world(Level level) {
        World found = worlds.get(level);
        if (found != null) return found;
        synchronized (InventoryRoutes.class) {
            var copy = new IdentityHashMap<>(worlds);
            found = copy.computeIfAbsent(level, unused -> new World());
            worlds = Map.copyOf(copy);
            return found;
        }
    }
    public static void read(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel)) return;
        Reads active = reading.get();
        if (active != null) {
            if(active.world==level)active.add(pos.asLong());
            else if(!active.overflow){active.overflow=true;active.expanded=true;}
        }
    }
    private static Reads enter(BlockEntity owner) {
        var previous = reading.get();
        var level = owner.getLevel();
        var trace = world(level).traces.computeIfAbsent(owner, unused -> new Reads(level,owner.getBlockPos().asLong()));
        if (previous != null && previous != trace) {
            if (previous.world == level) previous.add(trace.origin);
            else { previous.overflow=true; previous.expanded=true; }
        }
        reading.set(trace);
        return previous;
    }
    private static final Object NO_SCOPE = new Object();
    public static void leave(Object previous) {
        if(previous==NO_SCOPE)return;
        var active=reading.get();
        if(active != previous && active.expanded){
            active.expanded=false;
            var level = world(active.world);
            synchronized (level) {
                var node = level.blocks.find(active.origin);
                if(node != null) {
                    for (var observer : List.copyOf(node.observers)) observer.expand(active);
                }
            }
        }
        if(previous==null)reading.remove();else reading.set((Reads)previous);
    }
    public static Object enterTicker(BlockEntity owner) {
        return owner.getLevel() instanceof ServerLevel level && level.getServer().isSameThread() ? enter(owner) : NO_SCOPE;
    }
    public static Object enterScheduled(ServerLevel level,BlockPos pos) {
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4,pos.getZ() >> 4);
        var owner = chunk == null ? null : chunk.getBlockEntity(pos,LevelChunk.EntityCreationType.CHECK);
        return owner==null ? NO_SCOPE : enter(owner);
    }

    static Watch watch(BlockEntity origin) {
        var level = (ServerLevel)origin.getLevel();
        var world = world(level);
        long start;
        synchronized (world) { start = world.revision; }
        // A non-ticking endpoint may have no discovery pass. Its own position and chunk
        // still have invalidation signals. Extend that footprint as the provider performs reads.
        var own = world.traces.computeIfAbsent(origin, key -> new Reads(level,key.getBlockPos().asLong()));
        if (own.overflow) return new Watch(world,null,start);
        if (own.cached!=null && own.cached.valid())return own.cached;
        var positions = new LongOpenHashSet();
        positions.add(origin.getBlockPos().asLong());
        var pending = new ArrayDeque<Reads>();
        pending.add(own);
        var visited = Collections.newSetFromMap(new IdentityHashMap<Reads,Boolean>());
        while (!pending.isEmpty()) {
            var trace = pending.removeFirst();
            if (!visited.add(trace)) continue;
            if (trace.overflow) return new Watch(world,null,start);
            for (var it = trace.positions.iterator(); it.hasNext();) {
                long key = it.nextLong();
                if (!positions.add(key)) continue;
                if (positions.size() > MAX_POSITIONS) return new Watch(world,null,start);
                var pos = BlockPos.of(key);
                var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4,pos.getZ() >> 4);
                if (chunk == null) continue;
                var child = chunk.getBlockEntity(pos,LevelChunk.EntityCreationType.CHECK);
                var next = child == null ? null : world.traces.get(child);
                if (next != null) pending.add(next);
            }
        }
        return own.cached=new Watch(world,positions,start);
    }
    public static void changed(ServerLevel level,BlockPos pos) {
        World world = worlds.get(level);
        if (world != null) world.change(pos.asLong(), false);
    }
    public static void loadedChunk(LevelChunk chunk) {
        if (chunk.getLevel() instanceof ServerLevel level) unloadedChunk(level,chunk.getPos());
    }
    public static void unloadedChunk(ServerLevel level, ChunkPos pos) {
        World world = worlds.get(level);
        if (world != null) world.change(pos.pack(),true);
    }
    public static synchronized void unloaded(Level level) {
        var copy = new IdentityHashMap<>(worlds);
        var world = copy.remove(level);
        if (world != null) synchronized (world) { world.closed = true; }
        worlds = Map.copyOf(copy);
    }
    public static synchronized void clear() {
        worlds.keySet().forEach(InventoryRoutes::unloaded);
    }
}
