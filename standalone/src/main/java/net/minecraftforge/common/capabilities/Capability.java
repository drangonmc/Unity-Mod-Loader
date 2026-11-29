package net.minecraftforge.common.capabilities;
import net.minecraftforge.common.util.LazyOptional;
public final class Capability<T> {
    private final String name;
    private volatile boolean registered;
    private final java.util.List<java.util.function.Consumer<Capability<T>>> waiting=new java.util.ArrayList<>();
    Capability(String name){this(name,true);}
    Capability(String name,boolean registered){this.name=name;this.registered=registered;}
    public Capability<T> addListener(java.util.function.Consumer<Capability<T>> callback){
        java.util.Objects.requireNonNull(callback);
        synchronized(this){if(!registered){waiting.add(callback);return this;}}
        callback.accept(this);
        return this;
    }
    void onRegister(){
        java.util.List<java.util.function.Consumer<Capability<T>>> callbacks;
        synchronized(this){if(registered)return;registered=true;callbacks=java.util.List.copyOf(waiting);waiting.clear();}
        RuntimeException failure=null;
        for(var callback:callbacks)try{callback.accept(this);}catch(RuntimeException ex){if(failure==null)failure=ex;else failure.addSuppressed(ex);}
        if(failure!=null)throw failure;
    }
    public String getName() { return name; }
    public boolean isRegistered() { return registered; }
    public <R> LazyOptional<R> orEmpty(Capability<R> requested, LazyOptional<T> supplied) {
        return this == requested ? supplied.cast() : LazyOptional.empty();
    }
}
