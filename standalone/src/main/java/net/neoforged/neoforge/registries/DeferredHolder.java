package net.neoforged.neoforge.registries;
import java.util.function.Supplier;
import net.minecraft.resources.*;
public class DeferredHolder<R, T extends R> implements net.minecraft.core.Holder<R>, Supplier<T> {
    @Override public boolean equals(Object other) {
        return other==this || other instanceof net.minecraft.core.Holder<?> holder &&
            holder.kind()==net.minecraft.core.Holder.Kind.REFERENCE && holder.unwrapKey().orElse(null)==key;
    }
    @Override public int hashCode(){return key.hashCode();}
    final ResourceKey<R> key;
    final Supplier<? extends T> factory;
    T value;
    private net.minecraft.core.Holder<R> delegate;
    public static <R,T extends R> DeferredHolder<R,T> create(ResourceKey<R> key){return new DeferredHolder<>(java.util.Objects.requireNonNull(key),null);}
    @SuppressWarnings("unchecked")
    private void resolveReference(){
        if(factory!=null || value!=null)return;
        var registry=mc.unity.core.Content.registry(key.registryKey());
        if(registry!=null){
            var holder=registry.get(key);
            if(holder.isPresent() && holder.get().isBound()){delegate=holder.get();value=(T)delegate.value();}
        }
    }
    public net.minecraft.core.Holder<R> getDelegate() {
        resolveReference();
        return java.util.Objects.requireNonNull(delegate, "Unbound " + key);
    }
    public boolean areComponentsBound() {
        resolveReference();return delegate != null && delegate.areComponentsBound();
    }
    public boolean is(Identifier id) {
        return key.identifier().equals(id);
    }
    public boolean is(ResourceKey<R> other) {
        return key.equals(other);
    }
    public boolean is(java.util.function.Predicate<ResourceKey<R>> fn) {
        return fn.test(key);
    }
    public boolean is(net.minecraft.tags.TagKey<R> tag) {
        return getDelegate().is(tag);
    }
    public boolean is(net.minecraft.core.Holder<R> h) {
        return h == this || h.unwrapKey().filter(key::equals).isPresent();
    }
    public java.util.stream.Stream<net.minecraft.tags.TagKey<R>> tags() {
        return getDelegate().tags();
    }
    public net.minecraft.core.component.DataComponentMap components() {
        return getDelegate().components();
    }
    public com.mojang.datafixers.util.Either<ResourceKey<R>, R> unwrap() {
        return com.mojang.datafixers.util.Either.left(key);
    }
    public java.util.Optional<ResourceKey<R>> unwrapKey() {
        return java.util.Optional.of(key);
    }
    public Kind kind() {
        return Kind.REFERENCE;
    }
    public boolean canSerializeIn(net.minecraft.core.HolderOwner<R> o) {
        return getDelegate().canSerializeIn(o);
    }
    public java.util.Optional<T> asOptional() {
        resolveReference();return java.util.Optional.ofNullable(value);
    }

    DeferredHolder(ResourceKey<R> key, Supplier<? extends T> factory) {
        this.key = key;
        this.factory = factory;
    }
    public static <R,T extends R> DeferredHolder<R,T> unityBuiltin(net.minecraft.core.Registry<R> registry,Identifier id,Supplier<T> factory){
        var holder=new DeferredHolder<R,T>(ResourceKey.create(registry.key(),id),factory);
        holder.bind(registry);return holder;
    }
    public T get() {
        resolveReference();
        return java.util.Objects.requireNonNull(value, "Unbound " + key);
    }
    public T value() {
        return get();
    }
    public boolean isBound() {
        resolveReference();return value != null;
    }
    public Identifier getId() {
        return key.identifier();
    }
    public ResourceKey<R> getKey() {
        return key;
    }
    void bind(net.minecraft.core.Registry<R> registry) {
        if (value != null || registry.containsKey(getId()))
            throw new IllegalStateException("Duplicate " + key);
        T v = factory.get();
        net.minecraft.core.Registry.register(registry, key, v);
        delegate = registry.get(key).orElseThrow();
        value = v;
    }
}
