/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 * Modified by Unity for the Minecraft 26.2 client adapter.
 */
package net.neoforged.neoforge.client;

import com.mojang.datafixers.util.Either;
import java.util.*;
import mc.unity.client.TooltipBridge;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.screens.inventory.tooltip.*;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Tooltip entry points used by author screens outside the vanilla item-tooltip path. */
public final class ClientHooks {
    public static float getFieldOfViewModifier(net.minecraft.world.entity.player.Player player,float modifier,float scale){
        if(!mc.unity.adapter.neoforge.NeoBus.clientEvent(net.neoforged.neoforge.client.event.ComputeFovModifierEvent.class))
            return net.minecraft.util.Mth.lerp(scale,1.0f,modifier);
        return NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ComputeFovModifierEvent(player,modifier,scale)).getNewFovModifier();
    }
    public static void copyModelProperties(net.minecraft.client.model.HumanoidModel<?> original, net.minecraft.client.model.HumanoidModel<?> replacement) {
        copyModelPartProperties(original.head, replacement.head);
        copyModelPartProperties(original.hat, replacement.hat);
        copyModelPartProperties(original.body, replacement.body);
        copyModelPartProperties(original.rightArm, replacement.rightArm);
        copyModelPartProperties(original.leftArm, replacement.leftArm);
        copyModelPartProperties(original.rightLeg, replacement.rightLeg);
        copyModelPartProperties(original.leftLeg, replacement.leftLeg);
    }
    private static void copyModelPartProperties(net.minecraft.client.model.geom.ModelPart original, net.minecraft.client.model.geom.ModelPart replacement) {
        replacement.visible = original.visible;
        replacement.x = original.x;
        replacement.y = original.y;
        replacement.z = original.z;
        replacement.xRot = original.xRot;
        replacement.yRot = original.yRot;
        replacement.zRot = original.zRot;
        replacement.xScale = original.xScale;
        replacement.yScale = original.yScale;
        replacement.zScale = original.zScale;
    }
    public static Map<net.minecraft.world.level.material.Fluid,net.minecraft.client.renderer.block.FluidModel> gatherFluidModels(Map<net.minecraft.world.level.material.Fluid,net.minecraft.client.renderer.block.FluidModel> originals,net.minecraft.client.resources.model.sprite.MaterialBaker materials){
        var models=new HashMap<>(originals);
        mc.unity.runtime.Platforms.clientModEvent(new net.neoforged.neoforge.client.event.RegisterFluidModelsEvent(models,materials));
        return Map.copyOf(models);
    }
    public static int worldFluidColor(net.minecraft.client.color.block.BlockTintSource tint,net.minecraft.world.level.block.state.BlockState block,
                                      net.minecraft.client.renderer.block.BlockAndTintGetter level,net.minecraft.core.BlockPos pos,net.minecraft.world.level.material.FluidState fluid){
        return tint instanceof net.neoforged.neoforge.client.fluid.FluidTintSource source ? source.colorInWorld(fluid,block,level,pos) : tint.colorInWorld(block,level,pos);
    }
    public static Font getTooltipFont(ItemStack stack,Font fallbackFont){
        return mc.unity.client.PresentationExtensions.tooltipFont(fallbackFont,stack);
    }
    public static List<ClientTooltipComponent> gatherTooltipComponents(ItemStack stack,List<? extends FormattedText> text,int x,int w,int h,Font font){
        return gatherTooltipComponents(stack,text,Optional.empty(),x,w,h,font);
    }
    public static List<ClientTooltipComponent> gatherTooltipComponents(ItemStack stack,List<? extends FormattedText> text,Optional<TooltipComponent> image,int x,int w,int h,Font font){
        var elements=new ArrayList<Either<FormattedText,TooltipComponent>>();
        text.forEach(line->elements.add(Either.left(line)));
        image.ifPresent(component->elements.add(elements.isEmpty()?0:1,Either.right(component)));
        return gatherTooltipComponentsFromElements(stack,elements,x,w,h,font);
    }
    public static List<ClientTooltipComponent> gatherTooltipComponentsFromElements(ItemStack stack,List<Either<FormattedText,TooltipComponent>> elements,int x,int w,int h,Font font){
        return TooltipBridge.gatherTooltipComponentsFromElements(stack,elements,x,w,h,getTooltipFont(stack,font));
    }
    public static RenderTooltipEvent.Pre onRenderTooltipPre(ItemStack stack,GuiGraphicsExtractor gui,int x,int y,int w,int h,List<ClientTooltipComponent> lines,Font font,ClientTooltipPositioner positioner){
        return NeoForge.EVENT_BUS.post(new RenderTooltipEvent.Pre(stack,gui,x,y,w,h,getTooltipFont(stack,font),lines,positioner));
    }
    public static RenderTooltipEvent.Texture onRenderTooltipTexture(ItemStack stack,GuiGraphicsExtractor gui,int x,int y,Font font,List<ClientTooltipComponent> lines,Identifier style){
        return NeoForge.EVENT_BUS.post(new RenderTooltipEvent.Texture(stack,gui,x,y,font,lines,style));
    }
}

