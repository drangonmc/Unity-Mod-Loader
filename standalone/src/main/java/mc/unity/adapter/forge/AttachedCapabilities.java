package mc.unity.adapter.forge;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;

public final class AttachedCapabilities {
    public interface Owner extends ICapabilityProviderImpl<Owner> {
        AttachedCapabilities unity$getCaps();
        void unity$setCaps(AttachedCapabilities value);
        default <T> LazyOptional<T> getCapability(Capability<T> type, Direction side) {
            return find(this,type,side);
        }
        default void invalidateCaps() { invalidate(this); }
        default void reviveCaps() { revive(this); }
    }
    private static final AttachedCapabilities EMPTY=new AttachedCapabilities();
    private static final AttachedCapabilities INITIALIZING=new AttachedCapabilities();
    private volatile CapabilityDispatcher dispatcher;
    private volatile boolean valid = true;
    private CompoundTag unclaimed;
    public static void gather(Owner owner) {
        var known=owner.unity$getCaps();
        if(known!=null && known!=INITIALIZING)return;
        AttachCapabilitiesEvent event;
        if(owner instanceof Entity e && AttachCapabilitiesEvent.Entities.BUS.hasListeners()) event=new AttachCapabilitiesEvent.Entities(e);
        else if(owner instanceof BlockEntity b && AttachCapabilitiesEvent.BlockEntities.BUS.hasListeners()) event=new AttachCapabilitiesEvent.BlockEntities(b);
        else if((Object)owner instanceof ItemStack s && AttachCapabilitiesEvent.ItemStacks.BUS.hasListeners() && !s.isEmpty()) event=new AttachCapabilitiesEvent.ItemStacks(s);
        else if(owner instanceof Level level && AttachCapabilitiesEvent.Levels.BUS.hasListeners())event=new AttachCapabilitiesEvent.Levels(level);
        else if(owner instanceof LevelChunk c && AttachCapabilitiesEvent.LevelChunks.BUS.hasListeners())event=new AttachCapabilitiesEvent.LevelChunks(c);
        else return;
        synchronized(owner){
            if(owner.unity$getCaps()!=null)return;
            var state=new AttachedCapabilities();
            owner.unity$setCaps(INITIALIZING);
            try {
                switch(event) {
                    case AttachCapabilitiesEvent.Entities e -> AttachCapabilitiesEvent.Entities.BUS.post(e);
                    case AttachCapabilitiesEvent.BlockEntities b -> AttachCapabilitiesEvent.BlockEntities.BUS.post(b);
                    case AttachCapabilitiesEvent.ItemStacks s -> AttachCapabilitiesEvent.ItemStacks.BUS.post(s);
                    case AttachCapabilitiesEvent.Levels l -> AttachCapabilitiesEvent.Levels.BUS.post(l);
                    case AttachCapabilitiesEvent.LevelChunks c -> AttachCapabilitiesEvent.LevelChunks.BUS.post(c);
                    default -> throw new IllegalStateException(event.getClass().getName());
                }
                if(event.getCapabilities().isEmpty() && event.getListeners().isEmpty())owner.unity$setCaps(EMPTY);
                else {
                    state.dispatcher=new CapabilityDispatcher(event.getCapabilities(),event.getListeners());
                    owner.unity$setCaps(state);
                }
            } catch (RuntimeException | Error failure) {owner.unity$setCaps(null);throw failure;}
        }
    }
    public static <T> LazyOptional<T> find(Owner owner,Capability<T> type,Direction side) {
        gather(owner);
        var state=owner.unity$getCaps();
        return state==null || !state.valid || state.dispatcher==null ? LazyOptional.empty() : state.dispatcher.getCapability(type,side);
    }
    public static void invalidate(Owner owner){
        var current=owner.unity$getCaps();
        if(current!=null && current!=EMPTY && current!=INITIALIZING && current.valid){
            current.valid=false;
            if(current.dispatcher!=null)current.dispatcher.invalidate();
        }
    }
    public static void revive(Owner owner) {
        var current=owner.unity$getCaps();
        if(current!=null && current!=EMPTY && current!=INITIALIZING)current.valid=true;
    }
    public static void load(Owner owner,net.minecraft.world.level.storage.ValueInput input) {
        input.read("ForgeCaps",CompoundTag.CODEC).ifPresent(raw->read(owner,input.lookup(),raw));
    }

    public static void read(Owner owner,HolderLookup.Provider lookup,CompoundTag raw) {
        if(raw==null || raw.isEmpty())return;
        gather(owner);
        var state=owner.unity$getCaps();
        if(state==INITIALIZING)throw new IllegalStateException("Cannot load capabilities while attaching them");
        if(state==null || state==EMPTY){state=new AttachedCapabilities();owner.unity$setCaps(state);}
        state.unclaimed=raw.copy();
        if(state.dispatcher!=null){
            state.dispatcher.deserializeNBT(lookup,raw.copy());
            state.dispatcher.unitySavedKeys().forEach(state.unclaimed::remove);
        }
    }

    public static CompoundTag write(Owner owner,HolderLookup.Provider lookup) {
        var state=owner.unity$getCaps();
        if(state==null || state==EMPTY || state==INITIALIZING)return null;
        CompoundTag data=state.unclaimed==null ? new CompoundTag() : state.unclaimed.copy();
        if(state.dispatcher!=null)state.dispatcher.serializeNBT(lookup).forEach((key,tag)->data.put(key,tag.copy()));
        return data.isEmpty()?null:data;
    }

    public static void save(Owner owner,net.minecraft.world.level.storage.ValueOutput out,HolderLookup.Provider registries) {
        var data=write(owner,registries);
        if(data!=null)out.store("ForgeCaps",CompoundTag.CODEC,data);
    }

    private static final class LevelData extends net.minecraft.world.level.saveddata.SavedData {
        private CompoundTag tag;
        LevelData(CompoundTag tag){this.tag=tag;}
        static final net.minecraft.world.level.saveddata.SavedDataType<LevelData> TYPE=
            new net.minecraft.world.level.saveddata.SavedDataType<>(net.minecraft.resources.Identifier.parse("unity:forge_caps"),
                ()->new LevelData(new CompoundTag()),CompoundTag.CODEC.xmap(LevelData::new,data->data.tag.copy()),null);
    }

    public static void levelReady(Owner owner) {
        gather(owner);
        if(owner instanceof net.minecraft.server.level.ServerLevel level){
            var data=level.getDataStorage().get(LevelData.TYPE);
            if(data!=null)read(owner,level.registryAccess(),data.tag);
        }
    }

    public static void saveLevel(net.minecraft.server.level.ServerLevel level) {
        var serialized=write((Owner)level,level.registryAccess());
        var storage=level.getDataStorage();
        var data=serialized==null ? storage.get(LevelData.TYPE) : storage.computeIfAbsent(LevelData.TYPE);
        if(data!=null){
            var next=serialized==null ? new CompoundTag() : serialized;
            if(!next.equals(data.tag)){data.tag=next;data.setDirty();}
        }
    }
    public static void clear(){
        for(var bus:List.of(AttachCapabilitiesEvent.Entities.BUS,AttachCapabilitiesEvent.BlockEntities.BUS,
                AttachCapabilitiesEvent.ItemStacks.BUS,AttachCapabilitiesEvent.Levels.BUS,AttachCapabilitiesEvent.LevelChunks.BUS))
            ((CommandBus<?>)bus).clear();
    }
}
