/*
 * Portions copyright (c) NeoForged and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */
package net.neoforged.neoforge.attachment;
import com.mojang.serialization.*;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.util.ProblemReporter;
import net.minecraft.nbt.*;
import net.neoforged.neoforge.common.util.ValueIOSerializable;
import java.util.function.*;
import mc.unity.core.Attachments;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
public final class AttachmentType<T> implements Attachments.Key<T> {
    final AttachmentSyncHandler<T> syncHandler;
    final Function<IAttachmentHolder, T> initializer;
    private final Codec<T> codec;
    final IAttachmentSerializer<T> serializer;
    private final Predicate<? super T> shouldSave;
    private final boolean death;
    private final IAttachmentCopyHandler<T> copy;
    public boolean copyOnDeath() { return death; }
    public T copy(T value, Attachments.Owner owner, net.minecraft.core.HolderLookup.Provider registries) {
        return copy == null ? Attachments.Key.super.copy(value, owner, registries)
                            : copy.copy(value, (IAttachmentHolder)owner, registries);
    }
    private AttachmentType(Builder<T> builder) {
        syncHandler=builder.syncHandler;
        if(syncHandler!=null)AttachmentWire.install();
        initializer = builder.initializer;
        codec = builder.codec;
        serializer=builder.serializer;
        shouldSave=builder.shouldSave;
        death = builder.death;
        copy = builder.copy;
    }
    public Identifier id() {
        return Objects.requireNonNull(NeoForgeRegistries.ATTACHMENT_TYPES.getKey(this),
                                      "Unregistered attachment");
    }
    public Codec<T> codec() { return codec; }
    public static <T extends ValueIOSerializable> Builder<T> serializable(Supplier<T> factory) {
        return serializable(owner -> factory.get());
    }
    public static <T extends ValueIOSerializable> Builder<T> serializable(Function<IAttachmentHolder, T> defaultValueConstructor) {
        return builder(defaultValueConstructor).serialize(new IAttachmentSerializer<>() {
            @Override
            public T read(IAttachmentHolder holder, ValueInput input) {
                var ret = defaultValueConstructor.apply(holder);
                ret.deserialize(input);
                return ret;
            }

            @Override
            public boolean write(T attachment, ValueOutput output) {
                attachment.serialize(output);
                return true;
            }
        });
    }

    private net.minecraft.core.HolderLookup.Provider registries(Attachments.Owner owner){
        if(owner instanceof net.minecraft.world.level.block.entity.BlockEntity block && block.getLevel()!=null)return block.getLevel().registryAccess();
        if(owner instanceof net.minecraft.world.entity.Entity entity)return entity.registryAccess();
        if(owner instanceof net.minecraft.world.level.Level level)return level.registryAccess();
        if(owner instanceof net.minecraft.world.level.chunk.LevelChunk chunk)return chunk.getLevel().registryAccess();
        if(owner instanceof AttachmentHolder standalone)return standalone.lookup();
        throw new IllegalStateException("Missing registries for bound attachment "+id());
    }
    @Override public <O> Optional<O> encoded(Attachments.Owner owner,DynamicOps<O> ops,T value){
        if(serializer==null || !shouldSave.test(value))return Optional.empty();
        if(codec!=null)return Optional.of(codec.encodeStart(ops,value).getOrThrow());
        var output=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,registries(owner));
        return serializer.write(value,output)?Optional.of(NbtOps.INSTANCE.convertTo(ops,output.buildResult())):Optional.empty();
    }
    @Override public Codec<T> codec(Attachments.Owner owner) {
        if (codec!=null || serializer==null) return codec;
        var access=registries(owner);
        var target=owner instanceof AttachmentHolder h?h.exposed():(IAttachmentHolder)owner;
        return CompoundTag.CODEC.xmap(tag -> serializer.read(target,TagValueInput.create(ProblemReporter.DISCARDING,access,tag)),
            value->{
                var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,access);
                if(!serializer.write(value,out))throw new IllegalStateException("Attachment declined copy");
                return out.buildResult();
            });
    }
    public static <T> Builder<T> builder(Supplier<T> initializer) {
        return builder(holder -> initializer.get());
    }
    public static <T> Builder<T> builder(Function<IAttachmentHolder, T> initializer) {
        return new Builder<>(initializer);
    }
    public static final class Builder<T> {
        private final Function<IAttachmentHolder, T> initializer;
        private Codec<T> codec;
        private boolean death;
        private IAttachmentSerializer<T> serializer;
        private Predicate<? super T> shouldSave=v->true;
        private IAttachmentCopyHandler<T> copy;
        private AttachmentSyncHandler<T> syncHandler;
        public Builder<T> sync(AttachmentSyncHandler<T> handler){
            if(syncHandler!=null)throw new IllegalStateException("Duplicate attachment sync handler");
            syncHandler=Objects.requireNonNull(handler);return this;
        }
        public Builder<T> sync(net.minecraft.network.codec.StreamCodec<? super net.minecraft.network.RegistryFriendlyByteBuf,T> codec){
            return sync((holder,player)->true,codec);
        }
        public Builder<T> sync(BiPredicate<IAttachmentHolder,net.minecraft.server.level.ServerPlayer> filter,net.minecraft.network.codec.StreamCodec<? super net.minecraft.network.RegistryFriendlyByteBuf,T> codec){
            Objects.requireNonNull(filter);Objects.requireNonNull(codec);
            return sync(new AttachmentSyncHandler<T>(){
                public boolean sendToPlayer(IAttachmentHolder holder,net.minecraft.server.level.ServerPlayer p){return filter.test(holder,p);}
                public void write(net.minecraft.network.RegistryFriendlyByteBuf b,T v,boolean initial){codec.encode(b,v);}
                public T read(IAttachmentHolder holder,net.minecraft.network.RegistryFriendlyByteBuf b,T old){return codec.decode(b);}
            });
        }
        public Builder<T> copyOnDeath() {
            if(serializer==null)throw new IllegalStateException("copyOnDeath requires a serializer");
            death = true;
            return this;
        }
        public Builder<T> copyHandler(IAttachmentCopyHandler<T> handler) {
            if(serializer==null)throw new IllegalStateException("copyHandler requires a serializer");
            copy = Objects.requireNonNull(handler);
            return this;
        }
        private Builder(Function<IAttachmentHolder, T> initializer) {
            this.initializer = Objects.requireNonNull(initializer);
        }
        public Builder<T> serialize(IAttachmentSerializer<T> serializer) {
            if (this.serializer != null)throw new IllegalStateException("Duplicate attachment serializer");
            this.serializer=Objects.requireNonNull(serializer);
            return this;
        }
        public Builder<T> serialize(MapCodec<T> codec) {return serialize(codec,v->true);}
        public Builder<T> serialize(MapCodec<T> value,Predicate<? super T> filter) {
            Objects.requireNonNull(value);Objects.requireNonNull(filter);
            serialize(new IAttachmentSerializer<>() {
                public T read(IAttachmentHolder owner,ValueInput input){
                    return input.read(value).orElseThrow(()->new IllegalStateException("Invalid attachment data"));
                }
                public boolean write(T item,ValueOutput output){
                    if(!filter.test(item))return false;
                    output.store(value,item);
                    return true;
                }
            });
            codec=value.codec();shouldSave=filter;
            return this;
        }
        public AttachmentType<T> build() { return new AttachmentType<>(this); }
    }
}
