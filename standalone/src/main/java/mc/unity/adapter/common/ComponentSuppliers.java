package mc.unity.adapter.common;

import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentType;

/** Deferred component types use the same getter as directly registered types. */
public interface ComponentSuppliers {
    default <T> T get(Supplier<? extends DataComponentType<? extends T>> type){
        return ((DataComponentGetter)this).get(type.get());
    }
    default <T> T getOrDefault(Supplier<? extends DataComponentType<? extends T>> type,T value){
        return ((DataComponentGetter)this).getOrDefault(type.get(),value);
    }
    default boolean has(Supplier<? extends DataComponentType<?>> type){return get(type)!=null;}
    default boolean has(DataComponentType<?> type){return ((DataComponentGetter)this).get(type)!=null;}
}
