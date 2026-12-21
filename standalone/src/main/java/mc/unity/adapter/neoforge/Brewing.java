package mc.unity.adapter.neoforge;
import java.util.*;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.neoforged.neoforge.common.brewing.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.brewing.RegisterBrewingRecipesEvent;
public final class Brewing {
    public static final BrewingRecipeRegistry EMPTY=new BrewingRecipeRegistry(List.of());
    private static final ThreadLocal<RegistryAccess> access=new ThreadLocal<>();
    public static BrewingRecipeRegistry registry(List<IBrewingRecipe> recipes){return recipes.isEmpty()?EMPTY:new BrewingRecipeRegistry(List.copyOf(recipes));}
    public static void register(PotionBrewing.Builder b){var world=access.get();NeoForge.EVENT_BUS.post(new RegisterBrewingRecipesEvent(b,world==null?RegistryAccess.EMPTY:world));}
    public interface Inputs { boolean isInput(net.minecraft.world.item.ItemStack stack); }
    public interface SlotContext { void unityBrewing(PotionBrewing brewing); }
    public static boolean accepts(boolean vanilla, net.minecraft.world.item.ItemStack stack, PotionBrewing brewing) {
        return vanilla || brewing != null && ((Inputs)(Object)brewing).isInput(stack);
    }
    public static boolean bottle(net.minecraft.world.item.ItemStack stack, Object vanillaBottle,
                                 net.minecraft.world.level.block.entity.BlockEntity stand) {
        return accepts(stack.is((net.minecraft.world.item.Item)vanillaBottle),stack,
                stand.getLevel()==null ? null : stand.getLevel().potionBrewing());
    }
    public static PotionBrewing bootstrap(FeatureFlagSet flags,RegistryAccess world){
        var previous=access.get();access.set(world);
        try{return PotionBrewing.bootstrap(flags);}finally{if(previous==null)access.remove();else access.set(previous);}
    }
}
