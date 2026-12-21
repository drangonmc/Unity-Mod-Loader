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
        var block=state.getBlock();
        if (block instanceof SpawnerBlock) return 15 + random.nextInt(15) + random.nextInt(15);
        if (silk>0) return 0;
        if (block instanceof RedStoneOreBlock) return 1 + random.nextInt(5);
        if (block instanceof SculkSensorBlock || block instanceof SculkShriekerBlock) return 5;
        try {
            if (block instanceof DropExperienceBlock) return ((IntProvider)ORE.get(block)).sample(random);
            if (block instanceof SculkCatalystBlock) return ((IntProvider)CATALYST.get(block)).sample(random);
        } catch (IllegalAccessException e) {throw new IllegalStateException(e);}
        return 0;
    }
    public static int neoVanilla(BlockState state,net.minecraft.world.level.LevelAccessor level){
        return vanilla(state,level.getRandom(),0);
    }
    public static int sample(Player player, net.minecraft.world.level.Level level, BlockPos pos, BlockState state) {
        if (!(level instanceof ServerLevel server) || state==null || !player.hasCorrectToolForDrops(state)) return 0;
        return amount(state,server,pos,server.getBlockEntity(pos),player,player.getMainHandItem());
    }
    public static int amount(BlockState state,ServerLevel level,BlockPos pos,net.minecraft.world.level.block.entity.BlockEntity be,
                             net.minecraft.world.entity.Entity breaker,net.minecraft.world.item.ItemStack tool) {
        if (mc.unity.adapter.common.Mining.forgeBlock(state)) return forgeAmount(state,level,pos,tool);
        int raw=((net.neoforged.neoforge.common.extensions.IBlockStateExtension)state).getExpDrop(level,pos,be,breaker,tool);
        return EnchantmentHelper.processBlockExperience(level,tool,raw);
    }
    public static int forgeAmount(BlockState state,ServerLevel level,BlockPos pos,net.minecraft.world.item.ItemStack tool) {
        var lookup=level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        int fortune=EnchantmentHelper.getItemEnchantmentLevel(lookup.getOrThrow(Enchantments.FORTUNE),tool);
        int silk=EnchantmentHelper.getItemEnchantmentLevel(lookup.getOrThrow(Enchantments.SILK_TOUCH),tool);
        return ((net.minecraftforge.common.extensions.IForgeBlockState)state).getExpDrop(level,level.getRandom(),pos,fortune,silk);
    }
    public static void afterBreak(BlockState state,ServerLevel level,BlockPos pos,net.minecraft.world.item.ItemStack stack,
                                  boolean drop,net.minecraft.world.level.block.entity.BlockEntity be,net.minecraft.world.entity.Entity breaker) {
        int xp=drop && !Actions.replaceXP(level,pos) ? amount(state,level,pos,be,breaker,stack) : 0;
        state.spawnAfterBreak(level,pos,stack,false);
        if(xp>0)award(state.getBlock(),level,pos,xp);
    }
    public static void award(Block block, ServerLevel level, BlockPos pos, int amount) {
        if (amount > 0)
            block.popExperience(level, pos, amount);
    }
}
