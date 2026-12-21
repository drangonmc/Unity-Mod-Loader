package mc.unity.adapter.neoforge;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.common.*;
public final class ToolAbilities {
    public static ItemStack stack(ItemInstance instance){
        if(instance instanceof ItemStack s)return s;
        if(instance instanceof ItemStackTemplate template)return template.create();
        return new ItemStack(instance.typeHolder(),instance.count());
    }
    public static boolean test(ItemStack stack,net.minecraftforge.common.ToolAction action){return switch(action.name()){
            case "axe_dig" -> stack.is(net.minecraft.tags.ItemTags.AXES);
            case "pickaxe_dig" -> stack.is(net.minecraft.tags.ItemTags.PICKAXES);
            case "hoe_dig" -> stack.is(net.minecraft.tags.ItemTags.HOES);
            case "shovel_dig" -> stack.is(net.minecraft.tags.ItemTags.SHOVELS);
            case "sword_dig" -> stack.is(net.minecraft.tags.ItemTags.SWORDS);
            default -> test(stack,ItemAbility.get(action.name()));
        };}
    public static boolean test(ItemStack stack,ItemAbility ability) {
        if(ability==ItemAbilities.SWORD_SWEEP)return stack.is(net.minecraft.tags.ItemTags.SWORDS);
        var item=stack.getItem();
        return item instanceof AxeItem && ItemAbilities.DEFAULT_AXE_ACTIONS.contains(ability)
            || item instanceof ShovelItem && ItemAbilities.DEFAULT_SHOVEL_ACTIONS.contains(ability)
            || item instanceof HoeItem && ItemAbilities.DEFAULT_HOE_ACTIONS.contains(ability)
            || item instanceof ShearsItem && ItemAbilities.DEFAULT_SHEARS_ACTIONS.contains(ability)
            || item instanceof BrushItem && ItemAbilities.DEFAULT_BRUSH_ACTIONS.contains(ability)
            || item instanceof TridentItem && ItemAbilities.DEFAULT_TRIDENT_ACTIONS.contains(ability)
            || item instanceof FishingRodItem && ItemAbilities.DEFAULT_FISHING_ROD_ACTIONS.contains(ability)
            || item instanceof FlintAndSteelItem && ItemAbilities.DEFAULT_FLINT_ACTIONS.contains(ability)
            || item instanceof SpyglassItem && ItemAbilities.DEFAULT_SPYGLASS_ACTIONS.contains(ability)
            || item==Items.FIRE_CHARGE && ItemAbilities.DEFAULT_FIRECHARGE_ACTIONS.contains(ability);
    }
}
