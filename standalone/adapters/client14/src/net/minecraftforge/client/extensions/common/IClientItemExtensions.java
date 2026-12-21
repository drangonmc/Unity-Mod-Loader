package net.minecraftforge.client.extensions.common;
import java.lang.invoke.*;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.world.item.*;
import net.minecraft.client.model.*;
import net.minecraft.client.renderer.entity.state.*;
import net.minecraft.world.entity.EquipmentSlot;
public interface IClientItemExtensions {
    enum FontContext { ITEM_COUNT, TOOLTIP, SELECTED_ITEM_NAME }
    default net.minecraft.client.gui.Font getFont(ItemStack stack,FontContext context){return null;}
    IClientItemExtensions DEFAULT=new IClientItemExtensions(){};
    static IClientItemExtensions of(ItemStack stack){return of(stack.getItem());}
    static IClientItemExtensions of(Item item){return Cache.of(item);}
    default HumanoidModel<?> getHumanoidArmorModel(LivingEntityRenderState state,ItemStack stack,EquipmentSlot slot,HumanoidModel<?> original){return original;}
    default Model<?> getGenericArmorModel(HumanoidRenderState state,ItemStack stack,EquipmentSlot slot,HumanoidModel<?> original){return getHumanoidArmorModel(state,stack,slot,original);}
    final class Cache {
        private static final Map<Item,IClientItemExtensions> entries=new IdentityHashMap<>();
        private static final MethodHandle init;
        static{try{init=MethodHandles.publicLookup().findVirtual(Item.class,"initializeClient",MethodType.methodType(void.class,Consumer.class));}catch(ReflectiveOperationException e){throw new ExceptionInInitializerError(e);}}
        static synchronized IClientItemExtensions of(Item item){
            var prior=entries.get(item);if(prior!=null)return prior;
            entries.put(item,DEFAULT);
            try{Consumer<IClientItemExtensions> save=value->entries.put(item,Objects.requireNonNull(value));init.invokeExact(item,save);}
            catch(Throwable e){entries.remove(item);if(e instanceof Error fatal)throw fatal;throw new IllegalStateException(e);}
            return entries.get(item);
        }
    }
}
