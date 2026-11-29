package net.minecraftforge.common.capabilities;

import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.Identifier;

public final class CapabilityManager {
    private static final class Family {
        final Capability<?> base;
        final ConcurrentHashMap<Identifier,Capability<?>> named=new ConcurrentHashMap<>();
        Family(Class<?> type){
            String name=type.getName().replace('.','/');
            base=switch(name){
                case "net/minecraftforge/items/IItemHandler" -> ForgeCapabilities.ITEM_HANDLER;
                case "net/minecraftforge/fluids/capability/IFluidHandler" -> ForgeCapabilities.FLUID_HANDLER;
                case "net/minecraftforge/energy/IEnergyStorage" -> ForgeCapabilities.ENERGY;
                default -> new Capability<>(name,type.isAnnotationPresent(AutoRegisterCapability.class));
            };
        }
    }
    private static final ClassValue<Family> families=new ClassValue<>(){
        @Override protected Family computeValue(Class<?> type){return new Family(type);}
    };
    public static <T> Capability<T> get(CapabilityToken<T> token){return get(token,(Identifier)null);}
    public static <T> Capability<T> get(CapabilityToken<T> token,String namespace,String path){
        return get(token,Identifier.fromNamespaceAndPath(namespace,path));
    }
    @SuppressWarnings("unchecked") public static <T> Capability<T> get(CapabilityToken<T> token,Identifier id){
        var family=families.get(token.target());
        if(id==null)return (Capability<T>)family.base;
        return (Capability<T>)family.named.computeIfAbsent(id,key->new Capability<>(family.base.getName()+"#"+key,family.base.isRegistered()));
    }
}
