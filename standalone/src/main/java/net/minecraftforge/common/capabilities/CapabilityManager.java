package net.minecraftforge.common.capabilities;

import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.Identifier;

public final class CapabilityManager {
    private static boolean injected;
    private static final java.util.List<Capability<?>> pending=new java.util.ArrayList<>();
    private static void discovered(Capability<?> cap){
        synchronized(CapabilityManager.class){if(!injected){pending.add(cap);return;}}
        cap.onRegister();
    }
    public static void injectCapabilities(){
        java.util.List<Capability<?>> ready;
        synchronized(CapabilityManager.class){injected=true;ready=java.util.List.copyOf(pending);pending.clear();}
        ready.forEach(Capability::onRegister);
    }
    public static synchronized void clear(){pending.clear();injected=false;families=cache();}
    private static final class Family {
        final Capability<?> base;
        final ConcurrentHashMap<Identifier,Capability<?>> named=new ConcurrentHashMap<>();
        Family(Class<?> type){
            String name=type.getName().replace('.','/');
            base=switch(name){
                case "net/minecraftforge/items/IItemHandler" -> ForgeCapabilities.ITEM_HANDLER;
                case "net/minecraftforge/fluids/capability/IFluidHandler" -> ForgeCapabilities.FLUID_HANDLER;
                case "net/minecraftforge/fluids/capability/IFluidHandlerItem" -> ForgeCapabilities.FLUID_HANDLER_ITEM;
                case "net/minecraftforge/energy/IEnergyStorage" -> ForgeCapabilities.ENERGY;
                default -> new Capability<>(name,false);
            };
            if(!base.isRegistered() && type.isAnnotationPresent(AutoRegisterCapability.class))discovered(base);
        }
    }
    private static volatile ClassValue<Family> families=cache();
    private static ClassValue<Family> cache(){return new ClassValue<>(){
        @Override protected Family computeValue(Class<?> type){return new Family(type);}
    };}
    public static <T> Capability<T> get(CapabilityToken<T> token){return get(token,(Identifier)null);}
    public static <T> Capability<T> get(CapabilityToken<T> token,String namespace,String path){
        return get(token,Identifier.fromNamespaceAndPath(namespace,path));
    }
    @SuppressWarnings("unchecked") public static <T> Capability<T> get(CapabilityToken<T> token,Identifier id){
        var family=families.get(token.target());
        if(id==null)return (Capability<T>)family.base;
        return (Capability<T>)family.named.computeIfAbsent(id,key->{
            var named=new Capability<T>(family.base.getName()+"#"+key,false);
            family.base.addListener(ready->named.onRegister());
            return named;
        });
    }
}
