/* Copyright Forge Development LLC and contributors. SPDX-License-Identifier: LGPL-2.1-only */
package net.minecraftforge.registries;

import net.minecraft.commands.synchronization.ArgumentTypeInfo;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.entity.ai.sensing.SensorType;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.stats.StatType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

public final class ForgeRegistries {
    private ForgeRegistries() {}
    public static volatile DeferredRegister.RegistryHolder<com.mojang.serialization.MapCodec<? extends net.minecraftforge.common.crafting.conditions.ICondition>> CONDITION_SERIALIZERS;
    public static synchronized void installConditions(){
        if(CONDITION_SERIALIZERS!=null && mc.unity.core.Content.registry(Keys.CONDITION_SERIALIZERS)==((ForgeRegistry<?>)CONDITION_SERIALIZERS.get()).registry)return;
        var r=mc.unity.core.ExtraRegistries.create(Keys.CONDITION_SERIALIZERS);
        CONDITION_SERIALIZERS=new DeferredRegister.RegistryHolder<>(new View<>(r));
        Registry.register(r,Identifier.parse("forge:and"),net.minecraftforge.common.crafting.conditions.AndCondition.CODEC);
        Registry.register(r,Identifier.parse("forge:false"),net.minecraftforge.common.crafting.conditions.FalseCondition.CODEC);
        Registry.register(r,Identifier.parse("forge:item_exists"),net.minecraftforge.common.crafting.conditions.ItemExistsCondition.CODEC);
        Registry.register(r,Identifier.parse("forge:mod_loaded"),net.minecraftforge.common.crafting.conditions.ModLoadedCondition.CODEC);
        Registry.register(r,Identifier.parse("forge:not"),net.minecraftforge.common.crafting.conditions.NotCondition.CODEC);
        Registry.register(r,Identifier.parse("forge:or"),net.minecraftforge.common.crafting.conditions.OrCondition.CODEC);
        Registry.register(r,Identifier.parse("forge:true"),net.minecraftforge.common.crafting.conditions.TrueCondition.CODEC);
        Registry.register(r,Identifier.parse("forge:tag_empty"),net.minecraftforge.common.crafting.conditions.TagEmptyCondition.CODEC);
    }
    public static void clearSession(){for(var v:standard())((ForgeRegistry<?>)v).clearDefaults();}
    private static java.util.List<IForgeRegistry<?>> standard(){
        return java.util.List.of(BLOCKS,ITEMS,BLOCK_ENTITY_TYPES,MENU_TYPES,SOUND_EVENTS,ENTITY_TYPES,RECIPE_SERIALIZERS,PARTICLE_TYPES,MOB_EFFECTS,FLUIDS,ATTRIBUTES,POTIONS,STAT_TYPES,COMMAND_ARGUMENT_TYPES,RECIPE_TYPES,VILLAGER_PROFESSIONS,POI_TYPES,MEMORY_MODULE_TYPES,SENSOR_TYPES,ACTIVITIES,CHUNK_STATUS);
    }
    public static final IForgeRegistry<Block> BLOCKS = new View<>(BuiltInRegistries.BLOCK);
    public static final IForgeRegistry<Item> ITEMS = new View<>(BuiltInRegistries.ITEM);
    public static final IForgeRegistry<net.minecraft.world.level.block.entity.BlockEntityType<?>>
        BLOCK_ENTITY_TYPES = new View<>(BuiltInRegistries.BLOCK_ENTITY_TYPE);
    public static final IForgeRegistry<net.minecraft.world.inventory.MenuType<?>> MENU_TYPES =
        new View<>(BuiltInRegistries.MENU);
    public static final IForgeRegistry<net.minecraft.sounds.SoundEvent> SOUND_EVENTS = new View<>(BuiltInRegistries.SOUND_EVENT);
    public static final IForgeRegistry<net.minecraft.world.entity.EntityType<?>> ENTITY_TYPES = new View<>(BuiltInRegistries.ENTITY_TYPE);
    public static final IForgeRegistry<net.minecraft.world.item.crafting.RecipeSerializer<?>> RECIPE_SERIALIZERS = new View<>(BuiltInRegistries.RECIPE_SERIALIZER);
    public static final IForgeRegistry<net.minecraft.world.level.material.Fluid> FLUIDS = new View<>(BuiltInRegistries.FLUID);
    public static final IForgeRegistry<net.minecraft.world.entity.ai.attributes.Attribute> ATTRIBUTES = new View<>(BuiltInRegistries.ATTRIBUTE);
    public static final IForgeRegistry<Potion> POTIONS=new View<>(BuiltInRegistries.POTION);
    public static final IForgeRegistry<StatType<?>> STAT_TYPES=new View<>(BuiltInRegistries.STAT_TYPE);
    public static final IForgeRegistry<ArgumentTypeInfo<?, ?>> COMMAND_ARGUMENT_TYPES=new View<>(BuiltInRegistries.COMMAND_ARGUMENT_TYPE);
    public static final IForgeRegistry<RecipeType<?>> RECIPE_TYPES=new View<>(BuiltInRegistries.RECIPE_TYPE);
    public static final IForgeRegistry<VillagerProfession> VILLAGER_PROFESSIONS=new View<>(BuiltInRegistries.VILLAGER_PROFESSION);
    public static final IForgeRegistry<PoiType> POI_TYPES=new View<>(BuiltInRegistries.POINT_OF_INTEREST_TYPE);
    public static final IForgeRegistry<MemoryModuleType<?>> MEMORY_MODULE_TYPES=new View<>(BuiltInRegistries.MEMORY_MODULE_TYPE);
    public static final IForgeRegistry<SensorType<?>> SENSOR_TYPES=new View<>(BuiltInRegistries.SENSOR_TYPE);
    public static final IForgeRegistry<Activity> ACTIVITIES=new View<>(BuiltInRegistries.ACTIVITY);
    public static final IForgeRegistry<ChunkStatus> CHUNK_STATUS=new View<>(BuiltInRegistries.CHUNK_STATUS);
    public static final class Keys {
        public static final ResourceKey<Registry<Block>> BLOCKS=net.minecraft.core.registries.Registries.BLOCK;
        public static final ResourceKey<Registry<Item>> ITEMS=net.minecraft.core.registries.Registries.ITEM;
        public static final ResourceKey<Registry<MobEffect>> MOB_EFFECTS=net.minecraft.core.registries.Registries.MOB_EFFECT;
        public static final ResourceKey<Registry<Potion>> POTIONS=net.minecraft.core.registries.Registries.POTION;
        public static final ResourceKey<Registry<StatType<?>>> STAT_TYPES=net.minecraft.core.registries.Registries.STAT_TYPE;
        public static final ResourceKey<Registry<ArgumentTypeInfo<?, ?>>> COMMAND_ARGUMENT_TYPES=net.minecraft.core.registries.Registries.COMMAND_ARGUMENT_TYPE;
        public static final ResourceKey<Registry<SoundEvent>> SOUND_EVENTS=net.minecraft.core.registries.Registries.SOUND_EVENT;
        public static final ResourceKey<Registry<EntityType<?>>> ENTITY_TYPES=net.minecraft.core.registries.Registries.ENTITY_TYPE;
        public static final ResourceKey<Registry<ParticleType<?>>> PARTICLE_TYPES=net.minecraft.core.registries.Registries.PARTICLE_TYPE;
        public static final ResourceKey<Registry<MenuType<?>>> MENU_TYPES=net.minecraft.core.registries.Registries.MENU;
        public static final ResourceKey<Registry<BlockEntityType<?>>> BLOCK_ENTITY_TYPES=net.minecraft.core.registries.Registries.BLOCK_ENTITY_TYPE;
        public static final ResourceKey<Registry<RecipeType<?>>> RECIPE_TYPES=net.minecraft.core.registries.Registries.RECIPE_TYPE;
        public static final ResourceKey<Registry<RecipeSerializer<?>>> RECIPE_SERIALIZERS=net.minecraft.core.registries.Registries.RECIPE_SERIALIZER;
        public static final ResourceKey<Registry<VillagerProfession>> VILLAGER_PROFESSIONS=net.minecraft.core.registries.Registries.VILLAGER_PROFESSION;
        public static final ResourceKey<Registry<PoiType>> POI_TYPES=net.minecraft.core.registries.Registries.POINT_OF_INTEREST_TYPE;
        public static final ResourceKey<Registry<MemoryModuleType<?>>> MEMORY_MODULE_TYPES=net.minecraft.core.registries.Registries.MEMORY_MODULE_TYPE;
        public static final ResourceKey<Registry<SensorType<?>>> SENSOR_TYPES=net.minecraft.core.registries.Registries.SENSOR_TYPE;
        public static final ResourceKey<Registry<Activity>> ACTIVITIES=net.minecraft.core.registries.Registries.ACTIVITY;
        public static final ResourceKey<Registry<ChunkStatus>> CHUNK_STATUS=net.minecraft.core.registries.Registries.CHUNK_STATUS;
        public static final ResourceKey<Registry<com.mojang.serialization.MapCodec<? extends net.minecraftforge.common.crafting.conditions.ICondition>>> CONDITION_SERIALIZERS=ResourceKey.createRegistryKey(Identifier.parse("forge:condition_codecs"));
        public static final ResourceKey<Registry<net.minecraft.world.level.material.Fluid>> FLUIDS=net.minecraft.core.registries.Registries.FLUID;
        public static final ResourceKey<Registry<net.minecraft.world.entity.ai.attributes.Attribute>> ATTRIBUTES=net.minecraft.core.registries.Registries.ATTRIBUTE;
        public static final ResourceKey<Registry<com.mojang.serialization.MapCodec<? extends net.minecraftforge.common.loot.IGlobalLootModifier>>> GLOBAL_LOOT_MODIFIER_SERIALIZERS=
            ResourceKey.createRegistryKey(Identifier.parse("forge:global_loot_modifier_serializers"));
    }
    public static volatile DeferredRegister.RegistryHolder<com.mojang.serialization.MapCodec<? extends net.minecraftforge.common.loot.IGlobalLootModifier>>
        GLOBAL_LOOT_MODIFIER_SERIALIZERS=new DeferredRegister.RegistryHolder<>(new View<>(mc.unity.adapter.common.LootModifiers.FORGE));
    public static void rebindLootModifiers() {
        GLOBAL_LOOT_MODIFIER_SERIALIZERS=new DeferredRegister.RegistryHolder<>(new View<>(mc.unity.adapter.common.LootModifiers.FORGE));
    }
    @SuppressWarnings("unchecked") static <T> IForgeRegistry<T> view(Registry<T> registry){
        for(var candidate:standard())if(candidate.getRegistryKey().equals(registry.key()))return (IForgeRegistry<T>)candidate;
        return new View<>(registry);
    }
    static final class View<T> extends ForgeRegistry<T> {View(Registry<T> registry){ super(registry); }}
    public static final IForgeRegistry<net.minecraft.core.particles.ParticleType<?>> PARTICLE_TYPES=new View<>(BuiltInRegistries.PARTICLE_TYPE);
    public static final IForgeRegistry<net.minecraft.world.effect.MobEffect> MOB_EFFECTS=new View<>(BuiltInRegistries.MOB_EFFECT);
}
