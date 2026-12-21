/*
 * Portions copyright (c) NeoForged and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */
package net.neoforged.neoforge.attachment;

import java.util.*;
import mc.unity.core.Attachments;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Base class and field variant share the live attachment store used by game objects. */
public abstract class AttachmentHolder implements IAttachmentHolder {
    public static final String ATTACHMENTS_NBT_KEY="neoforge:attachments";
    private static final org.slf4j.Logger LOGGER=com.mojang.logging.LogUtils.getLogger();
    private volatile Attachments values;
    private HolderLookup.Provider provider;
    public final Attachments unity$attachments(boolean create){
        var current=values;
        if(current!=null || !create)return current;
        synchronized(this){
            if(values==null)values=new Attachments();
            return values;
        }
    }
    IAttachmentHolder exposed(){return this;}
    HolderLookup.Provider lookup(){
        return Objects.requireNonNull(provider,"Attachment field has no registry context");
    }
    public final boolean hasAttachments(){return IAttachmentHolder.super.hasAttachments();}
    public final boolean hasData(AttachmentType<?> type){return IAttachmentHolder.super.hasData(type);}
    public final <T> T getData(AttachmentType<T> type){
        var existing=getExistingDataOrNull(type);
        if(existing!=null)return existing;
        var value=Attachments.initializeOrGet(this,type,Objects.requireNonNull(type.initializer.apply(exposed())));
        syncData(type);
        return value;
    }
    public <T> T getExistingDataOrNull(AttachmentType<T> type){return Attachments.find(this,type);}
    public <T> T setData(AttachmentType<T> type,T value){return IAttachmentHolder.super.setData(type,value);}
    public <T> T removeData(AttachmentType<T> type){return IAttachmentHolder.super.removeData(type);}

    public final void serializeAttachments(ValueOutput output){
        for(var key:Attachments.presentKeys(this))if(key instanceof AttachmentType<?> type && type.serializer!=null)
            write(output,type);
    }
    private <T> void write(ValueOutput output,AttachmentType<T> type){
        String key=type.id().toString();
        try{
            T value=getExistingDataOrNull(type);
            if(value!=null && !type.serializer.write(value,output.child(key)))output.discard(key);
        }catch(RuntimeException failure){
            output.discard(key);
            LOGGER.error("Could not write attachment {}",key,failure);
        }
    }
    protected final void deserializeAttachments(ValueInput input){
        for(var id:NeoForgeRegistries.ATTACHMENT_TYPES.keySet()){
            var type=NeoForgeRegistries.ATTACHMENT_TYPES.getValue(id);
            if(type==null || type.serializer==null)continue;
            var child=input.child(id.toString());
            if(child.isEmpty())continue;
            try{read(child.get(),type);}
            catch(RuntimeException failure){LOGGER.error("Could not read attachment {}",id,failure);}
        }
    }
    private <T> void read(ValueInput input,AttachmentType<T> type){
        T value=type.serializer.read(exposed(),input);
        Attachments.set(this,type,Objects.requireNonNull(value));
    }
    private void readWithContext(HolderLookup.Provider provider,ValueInput input){
        this.provider=Objects.requireNonNull(provider);
        deserializeAttachments(input);
    }
    public static class AsField extends AttachmentHolder {
        private final IAttachmentHolder owner;
        public AsField(IAttachmentHolder owner){this.owner=Objects.requireNonNull(owner);}
        @Override IAttachmentHolder exposed(){return owner;}
        public void deserializeInternal(HolderLookup.Provider provider,ValueInput input){super.readWithContext(provider,input);}
        @Override public void syncData(AttachmentType<?> type){owner.syncData(type);}
    }
}
