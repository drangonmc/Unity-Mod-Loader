package net.minecraft.world.level.block;
import mc.unity.core.Actions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.level.block.state.BlockState;
/** Vanilla XP providers for the built-in Forge BreakEvent contract on the pinned 26.2 runtime. */
public final class UnityBlockExperience {
    private static final java.lang.reflect.Field ORE = range(DropExperienceBlock.class),
                                                 CATALYST = range(SculkCatalystBlock.class);
    private static java.lang.reflect.Field range(Class<?> type) {
        try {
            var f = type.getDeclaredField("xpRange");
            if (f.getType() != IntProvider.class || java.lang.reflect.Modifier.isStatic(f.getModifiers()))
                throw new NoSuchFieldException(type.getName() + ".xpRange: IntProvider");
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }
    public static void verifyRuntime() { /* Initializing this class verifies both 26.2 fields. */ }
    public static int vanilla(BlockState state, net.minecraft.util.RandomSource random, int silk) {
        var block = state.getBlock();
        if (block instanceof SpawnerBlock)
            return 15 + random.nextInt(15) + random.nextInt(15);
        if (silk > 0)
            return 0;
        if (block instanceof RedStoneOreBlock)
            return 1 + random.nextInt(5);
        if (block instanceof SculkSensorBlock || block instanceof SculkShriekerBlock)
            return 5;
        try {
            if (block instanceof DropExperienceBlock)
                return ((IntProvider)ORE.get(block)).sample(random);
            if (block instanceof SculkCatalystBlock)
                return ((IntProvider)CATALYST.get(block)).sample(random);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
        return 0;
    }
    public static int neoVanilla(BlockState state, net.minecraft.world.level.LevelAccessor level) {
        return vanilla(state, level.getRandom(), 0);
    }
    private static final java.lang.invoke.MethodType FORGE_XP = java.lang.invoke.MethodType.methodType(
        int.class, BlockState.class, net.minecraft.world.level.LevelReader.class,
        net.minecraft.util.RandomSource.class, BlockPos.class, int.class, int.class);
    private static final java.lang.invoke.MethodType NEO_XP = java.lang.invoke.MethodType.methodType(
        int.class, BlockState.class, net.minecraft.world.level.LevelAccessor.class, BlockPos.class,
        net.minecraft.world.level.block.entity.BlockEntity.class, net.minecraft.world.entity.Entity.class,
        net.minecraft.world.item.ItemStack.class);
    private record Overrides(boolean forge, boolean neo) {}
    private static final ClassValue<Overrides> BLOCK_METHODS = overrides(false), STATE_METHODS =
                                                                                     overrides(true);

    private static ClassValue<Overrides> overrides(boolean state) {
        return new ClassValue<>() {
            @Override
            protected Overrides computeValue(Class<?> type) {
                return new Overrides(
                    implementsXp(type, state ? FORGE_XP.dropParameterTypes(0, 1) : FORGE_XP,
                                 state ? net.minecraftforge.common.extensions.IForgeBlockState.class
                                       : net.minecraftforge.common.extensions.IForgeBlock.class),
                    implementsXp(type, state ? NEO_XP.dropParameterTypes(0, 1) : NEO_XP,
                                 state ? net.neoforged.neoforge.common.extensions.IBlockStateExtension.class
                                       : net.neoforged.neoforge.common.extensions.IBlockExtension.class));
            }
        };
    }
    private static boolean implementsXp(Class<?> type, java.lang.invoke.MethodType signature,
                                        Class<?> fallback) {
        try {
            return type.getMethod("getExpDrop", signature.parameterArray()).getDeclaringClass() != fallback;
        } catch (NoSuchMethodException failure) {
            throw new IllegalStateException("Missing XP extension on " + type.getName(), failure);
        } catch (LinkageError optionalType) {
            // Reflection can resolve unrelated optional or client-only descriptors on the same class.
            // Walk the actual declaring hierarchy without linking those methods.
            return declaresXp(type, signature.descriptorString(), fallback, new java.util.HashSet<>());
        }
    }
    private static boolean declaresXp(Class<?> type, String descriptor, Class<?> fallback,
                                      java.util.Set<Class<?>> visited) {
        if (type == null || type == fallback || !visited.add(type))
            return false;
        String name = "/" + type.getName().replace('.', '/') + ".class";
        try (var in = type.getResourceAsStream(name)) {
            if (in != null && java.lang.classfile.ClassFile.of()
                                  .parse(in.readAllBytes())
                                  .methods()
                                  .stream()
                                  .anyMatch(m
                                            -> m.methodName().equalsString("getExpDrop") &&
                                                   m.methodType().equalsString(descriptor) &&
                                                   m.flags().has(java.lang.reflect.AccessFlag.PUBLIC) &&
                                                   !m.flags().has(java.lang.reflect.AccessFlag.STATIC) &&
                                                   !m.flags().has(java.lang.reflect.AccessFlag.ABSTRACT)))
                return true;
        } catch (java.io.IOException e) {
            throw new IllegalStateException(name, e);
        }
        if (declaresXp(type.getSuperclass(), descriptor, fallback, visited))
            return true;
        for (var parent : type.getInterfaces())
            if (declaresXp(parent, descriptor, fallback, visited))
                return true;
        return false;
    }
    private static boolean nativeFabric(BlockState state) {
        return mc.unity.adapter.common.Mining.ownerOf(state.getBlock().getClass()) ==
            mc.unity.adapter.Entry.Kind.FABRIC ||
            (!mc.unity.runtime.Platforms.hasForgeMods() && !mc.unity.runtime.Platforms.hasNeoMods());
    }
    public static boolean managed(BlockState state) {
        if (nativeFabric(state))
            return false;
        var value = state.getBlock();
        if (value instanceof DropExperienceBlock || value instanceof RedStoneOreBlock ||
            value instanceof SculkCatalystBlock || value instanceof SpawnerBlock ||
            value instanceof SculkSensorBlock || value instanceof SculkShriekerBlock)
            return true;
        var block = BLOCK_METHODS.get(state.getBlock().getClass());
        var view = STATE_METHODS.get(state.getClass());
        return mc.unity.adapter.common.Mining.forgeBlock(state) ? block.forge || view.forge
                                                                : block.neo || view.neo;
    }
    public static int sample(Player player, net.minecraft.world.level.Level level, BlockPos pos,
                             BlockState state) {
        if (!(level instanceof ServerLevel server) || state == null ||
            !((mc.unity.adapter.common.Mining.MiningState)state).canHarvestBlock(server, pos, player))
            return 0;
        if (nativeFabric(state)) {
            var block = state.getBlock();
            if (block instanceof SpawnerBlock)
                return vanilla(state, server.getRandom(), 0);
            if (!(block instanceof DropExperienceBlock || block instanceof RedStoneOreBlock ||
                  block instanceof SculkCatalystBlock || block instanceof SculkSensorBlock ||
                  block instanceof SculkShriekerBlock))
                return 0;
            return EnchantmentHelper.processBlockExperience(server, player.getMainHandItem(),
                                                            vanilla(state, server.getRandom(), 0));
        }
        return managed(state)
            ? amount(state, server, pos, server.getBlockEntity(pos), player, player.getMainHandItem())
            : 0;
    }
    public static int amount(BlockState state, ServerLevel level, BlockPos pos,
                             net.minecraft.world.level.block.entity.BlockEntity be,
                             net.minecraft.world.entity.Entity breaker,
                             net.minecraft.world.item.ItemStack tool) {
        if (mc.unity.adapter.common.Mining.forgeBlock(state))
            return forgeAmount(state, level, pos, tool);
        int raw = ((net.neoforged.neoforge.common.extensions.IBlockStateExtension)state)
                      .getExpDrop(level, pos, be, breaker, tool);
        return EnchantmentHelper.processBlockExperience(level, tool, raw);
    }
    public static int forgeAmount(BlockState state, ServerLevel level, BlockPos pos,
                                  net.minecraft.world.item.ItemStack tool) {
        var lookup = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        int fortune =
            EnchantmentHelper.getItemEnchantmentLevel(lookup.getOrThrow(Enchantments.FORTUNE), tool);
        int silk =
            EnchantmentHelper.getItemEnchantmentLevel(lookup.getOrThrow(Enchantments.SILK_TOUCH), tool);
        return ((net.minecraftforge.common.extensions.IForgeBlockState)state)
            .getExpDrop(level, level.getRandom(), pos, fortune, silk);
    }
    public static void afterBreak(BlockState state, ServerLevel level, BlockPos pos,
                                  net.minecraft.world.item.ItemStack stack, boolean drop,
                                  net.minecraft.world.level.block.entity.BlockEntity be,
                                  net.minecraft.world.entity.Entity breaker) {
        boolean overridden = Actions.replaceXP(level, pos);
        boolean platformXp = drop && !overridden && managed(state);
        int xp = platformXp ? amount(state, level, pos, be, breaker, stack) : 0;
        state.spawnAfterBreak(level, pos, stack, drop && !overridden && !platformXp);
        if (xp > 0)
            award(state.getBlock(), level, pos, xp);
    }
    public static void award(Block block, ServerLevel level, BlockPos pos, int amount) {
        if (amount > 0)
            block.popExperience(level, pos, amount);
    }
}
