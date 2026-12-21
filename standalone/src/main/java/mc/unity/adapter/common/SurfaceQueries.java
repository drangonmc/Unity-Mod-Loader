package mc.unity.adapter.common;

import java.util.function.BiConsumer;
import mc.unity.core.Extensions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.neoforged.neoforge.common.extensions.IBlockStateExtension;

public final class SurfaceQueries {
    private SurfaceQueries() {}
    private static final ClassValue<Boolean> CUSTOM_LIGHT=new ClassValue<>(){
        @Override protected Boolean computeValue(Class<?> type){
            try {return type.getMethod("getLightEmission",BlockState.class,BlockGetter.class,BlockPos.class)
                    .getDeclaringClass()!=Extensions.BlockBehavior.class;}
            catch(NoSuchMethodException failure){throw new IllegalStateException(failure);}
        }
    };
    public static int light(BlockState state,BlockGetter level,BlockPos pos){
        return ((Extensions.StateBehavior)state).getLightEmission(level,pos);
    }
    public static int lightAt(BlockState state,LightChunkGetter chunks,long pos){
        if(state.getClass()==BlockState.class && !CUSTOM_LIGHT.get(state.getBlock().getClass()))return state.getLightEmission();
        return light(state,chunks.getLevel(),BlockPos.of(pos));
    }
    public static void sources(ChunkAccess chunk,BiConsumer<BlockPos,BlockState> accept){
        chunk.findBlocks(state->((IBlockStateExtension)state).hasDynamicLightEmission() ||
            state.getClass()!=BlockState.class || CUSTOM_LIGHT.get(state.getBlock().getClass()) || state.getLightEmission()!=0,
            (pos,state)->{if(light(state,chunk,pos)!=0)accept.accept(pos,state);});
    }
    public static boolean different(BlockGetter level,BlockPos pos,BlockState old,BlockState next){
        return old!=next && (next.getLightDampening()!=old.getLightDampening() ||
                light(next,level,pos)!=light(old,level,pos) || next.useShapeForLightOcclusion() || old.useShapeForLightOcclusion());
    }
    public static boolean legacyBookBypass(boolean vanilla){return vanilla && !mc.unity.runtime.Platforms.hasNeoMods();}
    public static boolean supportsDefault(ItemStack stack,net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment){
        return stack.is(net.minecraft.world.item.Items.ENCHANTED_BOOK) || enchantment.value().isSupportedItem(stack);
    }
    public static boolean supports(boolean vanilla,ItemStack stack,net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment){
        return !mc.unity.runtime.Platforms.hasNeoMods()?vanilla:
            ((net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object)stack).supportsEnchantment(enchantment);
    }
}
