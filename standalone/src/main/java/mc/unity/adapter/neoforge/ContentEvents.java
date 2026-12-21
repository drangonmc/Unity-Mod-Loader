package mc.unity.adapter.neoforge;

import java.lang.invoke.*;
import java.util.*;
import com.mojang.datafixers.util.Pair;
import net.minecraft.core.*;
import net.minecraft.core.component.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import mc.unity.runtime.Platforms;

public final class ContentEvents {
    private static Map<Item,ModifyDefaultComponentsEvent.Initializer> items=Map.of();
    private static List<Pair<ModifyDefaultComponentsEvent.ItemWithComponentsPredicate,ModifyDefaultComponentsEvent.Initializer>> tests=List.of();
    private static final VarHandle INSTANCES;
    private static final MethodHandle SUPPLIER;
    static {
        try{var lookup=MethodHandles.privateLookupIn(AttributeSupplier.class,MethodHandles.lookup());INSTANCES=lookup.findVarHandle(AttributeSupplier.class,"instances",Map.class);SUPPLIER=lookup.findConstructor(AttributeSupplier.class,MethodType.methodType(void.class,Map.class));}
        catch(ReflectiveOperationException e){throw new ExceptionInInitializerError(e);}
    }
    public static void components(){
        var changes=new IdentityHashMap<Item,ModifyDefaultComponentsEvent.Initializer>();
        var match=new ArrayList<Pair<ModifyDefaultComponentsEvent.ItemWithComponentsPredicate,ModifyDefaultComponentsEvent.Initializer>>();
        Platforms.modEvent(new ModifyDefaultComponentsEvent(changes,match));items=Map.copyOf(changes);tests=List.copyOf(match);
    }
    public static Map<ResourceKey<?>,DataComponentMap.Builder> apply(Map<ResourceKey<?>,DataComponentMap.Builder> builders,HolderLookup.Provider context){
        if(items.isEmpty()&&tests.isEmpty())return builders;
        var registry=context.lookupOrThrow(Registries.ITEM);
        builders.forEach((key,builder)->key.cast(Registries.ITEM).ifPresent(itemKey->{
            var item=registry.getOrThrow(itemKey).value();
            var change=items.get(item);if(change!=null)change.run(builder,context,item);
            for(var row:tests)if(row.getFirst().test(item,builder.build()))row.getSecond().run(builder,context,item);
        }));
        return builders;
    }
    @SuppressWarnings("unchecked")
    public static void attributes(Map<EntityType<? extends LivingEntity>,AttributeSupplier> values){
        var additions=new LinkedHashMap<EntityType<? extends LivingEntity>,AttributeSupplier.Builder>();
        Platforms.modEvent(new EntityAttributeModificationEvent(additions));
        additions.forEach((type,builder)->{
            var base=values.get(type);if(base==null)base=DefaultAttributes.getSupplier(type);
            var merged=new HashMap<Holder<Attribute>,AttributeInstance>();
            if(base!=null)merged.putAll((Map<Holder<Attribute>,AttributeInstance>)INSTANCES.get(base));
            merged.putAll((Map<Holder<Attribute>,AttributeInstance>)INSTANCES.get(builder.build()));
            try{values.put(type,(AttributeSupplier)SUPPLIER.invoke((Map<?,?>)merged));}
            catch(RuntimeException|Error failure){throw failure;}catch(Throwable failure){throw new IllegalStateException(failure);}
        });
    }
    public static void clear(){items=Map.of();tests=List.of();}
}
