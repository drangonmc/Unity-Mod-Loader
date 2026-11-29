package net.minecraftforge.common.capabilities;
import net.minecraftforge.common.util.LazyOptional;
public final class Capability<T> {
    private final String name;
    private final boolean registered;
    Capability(String name){this(name,true);}
    Capability(String name,boolean registered){this.name=name;this.registered=registered;}
    public Capability<T> addListener(java.util.function.Consumer<Capability<T>> callback){
        java.util.Objects.requireNonNull(callback);
        if(registered)callback.accept(this);
        return this;
    }
    public String getName() { return name; }
    public boolean isRegistered() { return registered; }
    public <R> LazyOptional<R> orEmpty(Capability<R> requested, LazyOptional<T> supplied) {
        return this == requested ? supplied.cast() : LazyOptional.empty();
    }
}
