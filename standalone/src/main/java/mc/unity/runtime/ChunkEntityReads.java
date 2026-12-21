package mc.unity.runtime;

import java.lang.invoke.*;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.entity.*;

public final class ChunkEntityReads {
    public interface Access { ChunkEntityReads unityEntityReads(); }
    private record Failed(long key,CompletableFuture<?> future){}
    private final java.util.concurrent.ConcurrentLinkedQueue<Failed> failures=new java.util.concurrent.ConcurrentLinkedQueue<>();
    private final Long2ObjectMap<CompletableFuture<?>> pending=new Long2ObjectOpenHashMap<>();
    private final it.unimi.dsi.fastutil.longs.LongOpenHashSet applying=new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
    public static <T extends EntityAccess> void apply(ChunkEntities<T> chunk,java.util.function.Consumer<T> accept,Access owner){
        var reads=owner.unityEntityReads();long key=chunk.getPos().pack();
        boolean outer=reads.applying.add(key);
        try{chunk.getEntities().forEach(accept);}finally{if(outer)reads.applying.remove(key);}
    }
    private static final VarHandle MANAGER,SECTIONS,STATUS;
    private static final MethodHandle ENSURE;
    static {
        try {
            var lookup=MethodHandles.lookup();
            var level=MethodHandles.privateLookupIn(ServerLevel.class,lookup);
            var manager=MethodHandles.privateLookupIn(PersistentEntitySectionManager.class,lookup);
            MANAGER=level.findVarHandle(ServerLevel.class,"entityManager",PersistentEntitySectionManager.class);
            SECTIONS=manager.findVarHandle(PersistentEntitySectionManager.class,"sectionStorage",EntitySectionStorage.class);
            STATUS=manager.findVarHandle(PersistentEntitySectionManager.class,"chunkLoadStatuses",Long2ObjectMap.class);
            ENSURE=manager.findVirtual(PersistentEntitySectionManager.class,"ensureChunkQueuedForLoad",MethodType.methodType(void.class,long.class));
        } catch(ReflectiveOperationException failure){throw new ExceptionInInitializerError(failure);}
    }
    public static CompletableFuture<?> started(CompletableFuture<?> queued,Access owner,long key){
        var reads=owner.unityEntityReads();
        reads.pending.put(key,queued);
        queued.whenComplete((ignored,failure)->{
            if(failure!=null)reads.failures.add(new Failed(key,queued));
        });
        return queued;
    }
    /** IO completion threads cannot mutate the manager's fastutil maps. */
    public static void discardFailures(Access owner){
        var reads=owner.unityEntityReads();
        for(Failed failed;(failed=reads.failures.poll())!=null;){
            if(reads.pending.remove(failed.key,failed.future))
                ((Long2ObjectMap<?>)STATUS.get(owner)).remove(failed.key);
        }
    }
    public static long finished(long key,Access owner){
        owner.unityEntityReads().pending.remove(key);
        return key;
    }
    @SuppressWarnings("unchecked")
    public static List<Entity> get(ServerLevel level,int x,int z){
        if(!level.getServer().isSameThread())throw new IllegalStateException("Chunk entity access requires the server thread");
        long key=ChunkPos.pack(x,z);
        var manager=(PersistentEntitySectionManager<Entity>)MANAGER.get(level);
        var reads=((Access)(Object)manager).unityEntityReads();
        if(!manager.areEntitiesLoaded(key) && !reads.applying.contains(key)){
            level.getChunk(x,z);
            try { ENSURE.invoke(manager,key); }
            catch(RuntimeException|Error e){throw e;}catch(Throwable e){throw new IllegalStateException(e);}
            var future=reads.pending.get(key);
            if(future!=null){
                level.getServer().managedBlock(future::isDone);
                try{future.join();}catch(java.util.concurrent.CompletionException|java.util.concurrent.CancellationException failure){
                    if(reads.pending.remove(key,future))((Long2ObjectMap<?>)STATUS.get(manager)).remove(key);
                    throw new IllegalStateException("Reading entities for "+x+","+z,failure);
                }
            }
            manager.processPendingLoads();
            if(!manager.areEntitiesLoaded(key))throw new IllegalStateException("Chunk entity load is already being applied for "+x+","+z);
        }
        var storage=(EntitySectionStorage<Entity>)SECTIONS.get(manager);
        return storage.getExistingSectionsInChunk(key).flatMap(EntitySection::getEntities).filter(e->!e.isRemoved()).toList();
    }
    public static boolean loaded(ServerLevel level,int x,int z){
        if(!level.getServer().isSameThread())throw new IllegalStateException("Chunk entity access requires the server thread");
        return ((PersistentEntitySectionManager<?>)MANAGER.get(level)).areEntitiesLoaded(ChunkPos.pack(x,z));
    }
}
