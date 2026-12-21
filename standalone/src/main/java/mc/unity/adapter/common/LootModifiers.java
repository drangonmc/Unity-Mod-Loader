package mc.unity.adapter.common;

import com.google.gson.*;
import com.mojang.serialization.*;
import java.io.*;
import java.util.*;
import mc.unity.core.*;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.*;
import net.minecraft.resources.*;
import net.minecraft.server.packs.resources.*;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public final class LootModifiers {
    public static volatile Registry<MapCodec<? extends net.minecraftforge.common.loot.IGlobalLootModifier>>
        FORGE = ExtraRegistries.create(
            ResourceKey.createRegistryKey(Identifier.parse("forge:global_loot_modifier_serializers")));
    public static volatile Registry<MapCodec<? extends net.neoforged.neoforge.common.loot.IGlobalLootModifier>>
        NEO = ExtraRegistries.create(
            ResourceKey.createRegistryKey(Identifier.parse("neoforge:global_loot_modifier_serializers")));
    private record Rule(int priority, Drops.Modifier modifier) {}
    private record TableId(Identifier id, MapCodec<TableId> type) implements LootItemCondition {
        public boolean test(LootContext c) { return id.equals(Drops.queriedTable()); }
        public MapCodec<TableId> codec() { return type; }
    }
    private static final class TableCondition extends MapCodec<TableId> {
        private final MapCodec<Identifier> id = Identifier.CODEC.fieldOf("loot_table_id");
        public <T> java.util.stream.Stream<T> keys(DynamicOps<T> ops) { return id.keys(ops); }
        public <T> DataResult<TableId> decode(DynamicOps<T> ops, MapLike<T> map) {
            return id.decode(ops, map).map(k -> new TableId(k, this));
        }
        public <T> RecordBuilder<T> encode(TableId value, DynamicOps<T> ops, RecordBuilder<T> builder) {
            return id.encode(value.id, ops, builder);
        }
    }
    /** Dispatch through the current registry even when a previous session initialized the codec. */
    public static <T> Codec<T> current(java.util.function.Supplier<Codec<T>> supplier) {
        return new Codec<>() {
            @Override public <O> DataResult<com.mojang.datafixers.util.Pair<T,O>> decode(DynamicOps<O> ops, O input) {
                return supplier.get().decode(ops,input);
            }
            @Override public <O> DataResult<O> encode(T value, DynamicOps<O> ops, O prefix) {
                return supplier.get().encode(value,ops,prefix);
            }
        };
    }

    public static synchronized void install() {
        if (Content.registry(FORGE.key()) != FORGE) {
            FORGE = ExtraRegistries.create(net.minecraftforge.registries.ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS);
            net.minecraftforge.registries.ForgeRegistries.rebindLootModifiers();
        }
        if (Content.registry(NEO.key()) != NEO) {
            NEO = ExtraRegistries.create(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS);
            net.neoforged.neoforge.registries.NeoForgeRegistries.GLOBAL_LOOT_MODIFIER_SERIALIZERS=NEO;
        }
        var conditions=BuiltInRegistries.LOOT_CONDITION_TYPE;
        var ability=Identifier.parse("neoforge:can_item_perform_ability");
        if(!conditions.containsKey(ability))
            Registry.register(conditions,ability,net.neoforged.neoforge.common.loot.CanItemPerformAbility.CODEC);
        for(String platform : List.of("forge", "neoforge")) {
            var id=Identifier.fromNamespaceAndPath(platform, "loot_table_id");
            if (!conditions.containsKey(id))Registry.register(conditions,id,new TableCondition());
        }
        var add=Identifier.parse("neoforge:add_table");
        if(!NEO.containsKey(add))Registry.register(NEO,add,net.neoforged.neoforge.common.loot.AddTableLootModifier.CODEC);
        Events.SERVER_STOPPED.listen(server -> Drops.clear());
        Reloads.COLLECT.listen(
            reload
            -> reload.listeners().add((ResourceManagerReloadListener)manager -> load(reload, manager)));
    }
    private static void load(Reloads reload, ResourceManager manager) {
        var ops = reload.resources().fullRegistries().lookup().createSerializationContext(JsonOps.INSTANCE);
        var all = new ArrayList<Drops.Modifier>();
        for (String platform : List.of("forge", "neoforge")) {
            var ordered = new LinkedHashSet<Identifier>();
            var index =
                Identifier.fromNamespaceAndPath(platform, "loot_modifiers/global_loot_modifiers.json");
            for (var r : manager.getResourceStack(index))
                try (var in = r.openAsReader()) {
                    var json = JsonParser.parseReader(in).getAsJsonObject();
                    if (!mc.unity.adapter.neoforge.ConditionalData.allows(json,manager,"neoforge:conditions","forge:conditions")) continue;
                    var entries=new ArrayList<Identifier>();
                    for (var entry:json.getAsJsonArray("entries")) entries.add(Identifier.parse(entry.getAsString()));
                    if (json.has("replace") && json.get("replace").getAsBoolean())
                        ordered.clear();
                    for (var id : entries) {
                        ordered.remove(id);
                        ordered.add(id);
                    }
                } catch (RuntimeException | IOException e) {
                    System.getLogger("mc.unity").log(System.Logger.Level.WARNING,"Skipping invalid loot list "+index+" in "+r.sourcePackId(),e);
                }
            var rules = new ArrayList<Rule>();
            for (var id : ordered) {
                var path = id.withPath("loot_modifiers/" + id.getPath() + ".json");
                try (var in = manager.getResourceOrThrow(path).openAsReader()) {
                    var json = JsonParser.parseReader(in).getAsJsonObject();
                    if(!mc.unity.adapter.neoforge.ConditionalData.allows(json,manager,"neoforge:conditions","forge:conditions"))continue;
                    if (platform.equals("forge")) {
                        var rule =
                            net.minecraftforge.common.loot.IGlobalLootModifier.DIRECT_CODEC.parse(ops, json)
                                .getOrThrow();
                        rules.add(new Rule(0, rule::apply));
                    } else {
                        var rule = net.neoforged.neoforge.common.loot.IGlobalLootModifier.DIRECT_CODEC
                                       .parse(ops, json)
                                       .getOrThrow();
                        rules.add(new Rule(rule.priority(), (t, items, c) -> rule.apply(items, c)));
                    }
                } catch (IOException | RuntimeException e) {
                    System.getLogger("mc.unity").log(System.Logger.Level.WARNING,"Skipping invalid "+platform+" global loot modifier "+path,e);
                }
            }
            rules.sort(Comparator.comparingInt(Rule::priority).reversed());
            rules.forEach(r -> all.add(r.modifier));
        }
        var holder = reload.resources().fullRegistries();
        var names = new IdentityHashMap<LootTable, Identifier>();
        if (!all.isEmpty())
            holder.lookup()
                .lookupOrThrow(Registries.LOOT_TABLE)
                .listElements()
                .forEach(h -> names.put(h.value(), h.key().identifier()));
        Drops.publish(holder, new Drops.Rules(List.copyOf(all), Collections.unmodifiableMap(names)));
    }
}
