/* Portions copyright NeoForged and contributors. SPDX-License-Identifier: LGPL-2.1-only */
package net.neoforged.neoforge.registries;
import mc.unity.core.ExtraRegistries;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.crafting.FluidIngredientType;
import net.minecraft.core.Registry;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.resources.*;
import net.neoforged.neoforge.attachment.AttachmentType;
public final class NeoForgeRegistries {
    public static void unityModify(){mc.unity.runtime.Platforms.modEvent(new ModifyRegistriesEvent());}

    public static final Registry<EntityDataSerializer<?>> ENTITY_DATA_SERIALIZERS=ExtraRegistries.create(Keys.ENTITY_DATA_SERIALIZERS);
    public static final class Keys {
        public static final ResourceKey<Registry<EntityDataSerializer<?>>> ENTITY_DATA_SERIALIZERS=ResourceKey.createRegistryKey(Identifier.parse("neoforge:entity_data_serializers"));
        public static final ResourceKey<Registry<FluidType>> FLUID_TYPES = ResourceKey.createRegistryKey(Identifier.parse("neoforge:fluid_type"));
        public static final ResourceKey<Registry<FluidIngredientType<?>>> FLUID_INGREDIENT_TYPES = ResourceKey.createRegistryKey(Identifier.parse("neoforge:fluid_ingredient_type"));
        public static final ResourceKey<Registry<com.mojang.serialization.MapCodec<? extends net.neoforged.neoforge.common.conditions.ICondition>>> CONDITION_CODECS=ResourceKey.createRegistryKey(Identifier.parse("neoforge:condition_codecs"));
        public static final ResourceKey<Registry<net.neoforged.neoforge.common.world.BiomeModifier>> BIOME_MODIFIERS =
            ResourceKey.createRegistryKey(Identifier.parse("neoforge:biome_modifier"));
        public static final ResourceKey<Registry<com.mojang.serialization.MapCodec<? extends net.neoforged.neoforge.common.world.BiomeModifier>>> BIOME_MODIFIER_SERIALIZERS =
            ResourceKey.createRegistryKey(Identifier.parse("neoforge:biome_modifier_serializers"));
        public static final ResourceKey<Registry<com.mojang.serialization.MapCodec<
            ? extends net.neoforged.neoforge.common.loot.IGlobalLootModifier>>>
            GLOBAL_LOOT_MODIFIER_SERIALIZERS =
                ResourceKey.createRegistryKey(Identifier.parse("neoforge:global_loot_modifier_serializers"));
        public static final ResourceKey<Registry<AttachmentType<?>>> ATTACHMENT_TYPES =
            ResourceKey.createRegistryKey(Identifier.parse("neoforge:attachment_types"));
    }
    public static final Registry<AttachmentType<?>> ATTACHMENT_TYPES =
        ExtraRegistries.create(Keys.ATTACHMENT_TYPES);
    public static volatile Registry<
        com.mojang.serialization.MapCodec<? extends net.neoforged.neoforge.common.loot.IGlobalLootModifier>>
        GLOBAL_LOOT_MODIFIER_SERIALIZERS = mc.unity.adapter.common.LootModifiers.NEO;
    public static final Registry<com.mojang.serialization.MapCodec<? extends net.neoforged.neoforge.common.conditions.ICondition>> CONDITION_SERIALIZERS=ExtraRegistries.create(Keys.CONDITION_CODECS);
    public static final Registry<com.mojang.serialization.MapCodec<? extends net.neoforged.neoforge.common.world.BiomeModifier>> BIOME_MODIFIER_SERIALIZERS=ExtraRegistries.create(Keys.BIOME_MODIFIER_SERIALIZERS);
    public static final Registry<FluidType> FLUID_TYPES = ExtraRegistries.create(Keys.FLUID_TYPES);
    public static final Registry<FluidIngredientType<?>> FLUID_INGREDIENT_TYPES = ExtraRegistries.create(Keys.FLUID_INGREDIENT_TYPES);
    public static void initialize() {
        if (CONDITION_SERIALIZERS.containsKey(Identifier.parse("neoforge:true"))) return;
        Registry.register(CONDITION_SERIALIZERS,Identifier.parse("neoforge:true"),
                com.mojang.serialization.MapCodec.unit(net.neoforged.neoforge.common.conditions.AlwaysCondition.INSTANCE));
        Registry.register(CONDITION_SERIALIZERS,Identifier.parse("neoforge:false"),
                com.mojang.serialization.MapCodec.unit(net.neoforged.neoforge.common.conditions.NeverCondition.INSTANCE));
        Registry.register(CONDITION_SERIALIZERS,Identifier.parse("neoforge:item_exists"),
                Identifier.CODEC.fieldOf("item").xmap(net.neoforged.neoforge.common.conditions.NeoForgeConditions::itemRegistered,
                    condition -> ((net.neoforged.neoforge.common.conditions.RegisteredCondition<?>)condition).registryKey().identifier()));
    }
}
