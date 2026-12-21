package mc.unity.plugins;

import java.util.*;
import io.papermc.paper.datacomponent.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;

final class StackComponents {
    private StackComponents() {}
    static net.minecraft.core.component.DataComponentType<?> type(DataComponentType key) {
        return BuiltInRegistries.DATA_COMPONENT_TYPE.getOptional(Identifier.parse(key.getKey().toString())).orElseThrow();
    }
    static Set<DataComponentType> keys(ItemStack stack) {
        var result = new LinkedHashSet<DataComponentType>();
        for (var key : stack.getComponents().keySet()) {
            var id = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(key);
            if (id != null) result.add(Registry.DATA_COMPONENT_TYPE.getOrThrow(NamespacedKey.fromString(id.toString())));
        }
        return Collections.unmodifiableSet(result);
    }
    private static boolean scalar(Object value) {
        return value instanceof Integer || value instanceof Float || value instanceof Boolean || value instanceof String;
    }
    @SuppressWarnings("unchecked")
    static <T> T get(ItemStack stack, DataComponentType.Valued<T> key) {
        Object value = stack.get(type(key));
        if (value == null || scalar(value)) return (T)value;
        if (value instanceof net.minecraft.network.chat.Component text) return (T)Host.active().adventure(text);
        if (value instanceof Identifier id) return (T)NamespacedKey.fromString(id.toString());
        if (value instanceof net.minecraft.world.item.component.ItemLore lore)
            return (T)new io.papermc.paper.datacomponent.item.ItemLore(){
                public List<net.kyori.adventure.text.Component> lines(){return lore.lines().stream().map(Host.active()::adventure).toList();}
                public List<net.kyori.adventure.text.Component> styledLines(){return lore.styledLines().stream().map(Host.active()::adventure).toList();}
            };
        throw Views.unsupported("ItemStack.getData", key.getKey().toString());
    }
    @SuppressWarnings({"unchecked","rawtypes"})
    static <T> void set(ItemStack stack, DataComponentType.Valued<T> key, T value) {
        Objects.requireNonNull(value);
        Object nativeValue = value;
        if (value instanceof net.kyori.adventure.text.Component text) nativeValue=Host.active().nativeReason(text);
        else if(value instanceof net.kyori.adventure.key.Key id) nativeValue=Identifier.parse(id.asString());
        else if(value instanceof io.papermc.paper.datacomponent.item.ItemLore lore)
            nativeValue = new net.minecraft.world.item.component.ItemLore(lore.lines().stream().map(Host.active()::nativeReason).toList());
        else if (!scalar(value)) throw Views.unsupported("ItemStack.setData",key.getKey().toString());
        var type = (net.minecraft.core.component.DataComponentType)type(key);
        if (type.codec()!=null)
            type.codec().encodeStart(Host.active().game.registryAccess().createSerializationContext(NbtOps.INSTANCE),nativeValue).getOrThrow();
        stack.set(type, nativeValue);
    }
    @SuppressWarnings({"unchecked","rawtypes"})
    static void flag(ItemStack stack,DataComponentType.NonValued key) {
        stack.set((net.minecraft.core.component.DataComponentType)type(key),net.minecraft.util.Unit.INSTANCE);
    }
    static Map<String,Object> serialize(ItemStack stack) {
        var result=new LinkedHashMap<String,Object>();
        result.put("schema_version",1);
        result.put("DataVersion",net.minecraft.SharedConstants.getCurrentVersion().dataVersion().version());
        if(stack.isEmpty()){result.put("id","minecraft:air");return result;}
        var ops=Host.active().game.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var tag=(CompoundTag)ItemStack.CODEC.encodeStart(ops,stack).getOrThrow();
        result.put("id",tag.getString("id").orElseThrow());
        tag.getInt("count").ifPresent(v->result.put("count",v));
        tag.getCompound("components").ifPresent(components->{
            var values=new LinkedHashMap<String,String>();
            components.forEach((key,value)->values.put(key,value.toString()));
            result.put("components",values);
        });
        return result;
    }
    static org.bukkit.inventory.ItemStack deserialize(Map<?,?> input) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        if (!(input.get("schema_version") instanceof Number version) || version.intValue()!=1)
            throw new IllegalArgumentException("Unknown item schema "+input.get("schema_version"));
        var tag=new CompoundTag();
        tag.putString("id",Objects.toString(input.get("id")));
        if ("minecraft:air".equals(input.get("id"))) return new BlockViews.Stack(ItemStack.EMPTY);
        if(input.get("count") instanceof Number count)tag.putInt("count",count.intValue());
        if(input.get("components") instanceof Map<?,?> data){
            var components=new CompoundTag();var parser=TagParser.create(NbtOps.INSTANCE);
            for(var entry:data.entrySet())components.put(entry.getKey().toString(),parser.parseFully(entry.getValue().toString()));
            tag.put("components",components);
        }
        var ops=Host.active().game.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        return new BlockViews.Stack(ItemStack.CODEC.parse(ops,tag).getOrThrow());
    }
}
