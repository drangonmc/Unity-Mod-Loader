package mc.unity.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.client.extensions.common.*;

public final class PresentationExtensions {
    private PresentationExtensions() {}
    public static Font selectedItemFont(Font vanilla, ItemStack stack) {
        var custom=IClientItemExtensions.of(stack).getFont(stack,IClientItemExtensions.FontContext.SELECTED_ITEM_NAME);
        return custom==null ? vanilla : custom;
    }
    public static boolean showIcon(MobEffectInstance effect) {
        return effect.showIcon() && IClientMobEffectExtensions.of(effect).isVisibleInGui(effect);
    }
    public static boolean eyeOverlay(LocalPlayer player, TagKey<Fluid> water, PoseStack pose, SubmitNodeCollector collector) {
        double eye=player.getEyeY()-0.1111111119389534;
        var pos=BlockPos.containing(player.getX(),eye,player.getZ());
        var level=player.level();
        var state=level.getFluidState(pos);
        if (!state.isEmpty() && eye<pos.getY()+state.getHeight(level,pos)) {
            var extension=IClientFluidTypeExtensions.of(state.getType());
            if(extension!=IClientFluidTypeExtensions.DEFAULT) {
                extension.renderOverlay(Minecraft.getInstance(),pose,collector);
                return false;
            }
        }
        return player.isEyeInFluid(water);
    }
}
