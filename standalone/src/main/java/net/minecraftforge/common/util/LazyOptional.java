package net.minecraftforge.common.util;
import java.util.*;
public class LazyOptional<T> {
    private static final LazyOptional<?> EMPTY = new LazyOptional<>(null);
    private java.util.function.Supplier<Optional<T>> supplier;
    private LazyOptional<?> parent;
    private Set<LazyOptional<?>> children;
    private T value;
    private final Set<NonNullConsumer<LazyOptional<T>>> listeners = new LinkedHashSet<>();
    private boolean valid;
    private LazyOptional(NonNullSupplier<T> supplier) {
        this.supplier = supplier==null?null:()->Optional.of(Objects.requireNonNull(supplier.get()));
        valid = supplier != null;
    }
    public static <T> LazyOptional<T> of(NonNullSupplier<T> supplier) {
        return new LazyOptional<>(Objects.requireNonNull(supplier));
    }
    @SuppressWarnings("unchecked")
    public static <T> LazyOptional<T> empty() {
        return (LazyOptional<T>)EMPTY;
    }
    @SuppressWarnings("unchecked")
    public <X> LazyOptional<X> cast() {
        return (LazyOptional<X>)this;
    }
    public synchronized boolean isPresent() { return valid && (parent==null || parent.isPresent()); }
    public synchronized Optional<T> resolve() {
        if (!isPresent())
            return Optional.empty();
        if (supplier != null) {
            var resolved=supplier.get();
            if(resolved.isEmpty())return Optional.empty();
            value=resolved.get();
            supplier = null;
        }
        return Optional.of(value);
    }
    public T orElse(T other) { return resolve().orElse(other); }
    public T orElseGet(NonNullSupplier<? extends T> other) { return resolve().orElseGet(other::get); }
    public <X extends Throwable> T orElseThrow(NonNullSupplier<? extends X> error) throws X {
        return resolve().orElseThrow(error::get);
    }
    public void ifPresent(NonNullConsumer<? super T> consumer) { resolve().ifPresent(consumer::accept); }
    public <U> LazyOptional<U> lazyMap(NonNullFunction<? super T,U> mapper){
        Objects.requireNonNull(mapper);
        if(!isPresent())return empty();
        var mapped=new LazyOptional<U>(null);
        mapped.valid=true;mapped.parent=this;
        mapped.supplier=()->resolve().map(v->Objects.requireNonNull(mapper.apply(v)));
        synchronized(this){
            if(!isPresent())return empty();
            if(children==null)children=Collections.newSetFromMap(new WeakHashMap<>());
            children.add(mapped);
        }
        return mapped;
    }
    public <U> Optional<U> map(NonNullFunction<? super T, ? extends U> function) {
        return resolve().map(function::apply);
    }
    public Optional<T> filter(NonNullPredicate<? super T> predicate) {
        return resolve().filter(predicate::test);
    }
    public void addListener(NonNullConsumer<LazyOptional<T>> listener) {
        synchronized (this) {
            if (valid) {
                listeners.add(listener);
                return;
            }
        }
        listener.accept(this);
    }
    public synchronized void removeListener(NonNullConsumer<LazyOptional<T>> listener) {
        listeners.remove(listener);
    }
    public void invalidate() {
        List<NonNullConsumer<LazyOptional<T>>> callbacks;List<LazyOptional<?>> derived;LazyOptional<?> upstream;
        synchronized (this) {
            if (!valid)
                return;
            valid = false;
            value = null;
            supplier=null;upstream=parent;parent=null;
            derived=children==null?List.of():List.copyOf(children);
            children=null;
            callbacks = List.copyOf(listeners);
            listeners.clear();
        }
        if(upstream!=null)synchronized(upstream){if(upstream.children!=null)upstream.children.remove(this);}
        RuntimeException error = null;
        for(var child:derived)try{child.invalidate();}catch(RuntimeException ex){if(error==null)error=ex;else error.addSuppressed(ex);}
        for (var cb : callbacks)
            try {
                cb.accept(this);
            } catch (RuntimeException e) {
                if (error == null)
                    error = e;
                else
                    error.addSuppressed(e);
            }
        if (error != null)
            throw error;
    }
}
