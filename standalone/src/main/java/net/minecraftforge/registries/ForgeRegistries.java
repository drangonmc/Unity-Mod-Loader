package net.minecraftforge.registries;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

public final class ForgeRegistries {
    private ForgeRegistries() {}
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
    public static final class Keys {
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
        for(var candidate:java.util.List.of(BLOCKS,ITEMS,BLOCK_ENTITY_TYPES,MENU_TYPES,SOUND_EVENTS,ENTITY_TYPES,RECIPE_SERIALIZERS,PARTICLE_TYPES,MOB_EFFECTS,FLUIDS,ATTRIBUTES))if(candidate.getRegistryKey().equals(registry.key()))return (IForgeRegistry<T>)candidate;
        return new View<>(registry);
    }
    static final class View<T> extends ForgeRegistry<T> {View(Registry<T> registry){ super(registry); }}
    public static final IForgeRegistry<net.minecraft.core.particles.ParticleType<?>> PARTICLE_TYPES=new View<>(BuiltInRegistries.PARTICLE_TYPE);
    public static final IForgeRegistry<net.minecraft.world.effect.MobEffect> MOB_EFFECTS=new View<>(BuiltInRegistries.MOB_EFFECT);
}
