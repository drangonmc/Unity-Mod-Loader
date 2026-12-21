/*
 * Portions copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */
package net.minecraftforge.client;

import java.util.*;
import com.mojang.datafixers.util.Either;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.player.ClientInput;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import mc.unity.client.TooltipBridge;

public final class ForgeHooksClient {
    private ForgeHooksClient(){}
    public static void registerLayerDefinition(net.minecraft.client.model.geom.ModelLayerLocation id,
            java.util.function.Supplier<net.minecraft.client.model.geom.builders.LayerDefinition> supplier){
        mc.unity.client.ModelLayers.register(id,supplier);
    }
    public static void loadLayerDefinitions(com.google.common.collect.ImmutableMap.Builder<net.minecraft.client.model.geom.ModelLayerLocation,
            net.minecraft.client.model.geom.builders.LayerDefinition> builder){
        mc.unity.client.ModelLayers.bake(builder);
    }
    public static void onMovementInputUpdate(Player player,ClientInput input){
        if(MovementInputUpdateEvent.BUS.hasListeners())
            MovementInputUpdateEvent.BUS.post(new MovementInputUpdateEvent(player,input));
    }
    public static List<ClientTooltipComponent> gatherTooltipComponents(ItemStack stack,List<? extends FormattedText> text,
            int x,int width,int height,Font font){
        return gatherTooltipComponents(stack,text,Optional.empty(),x,width,height,font);
    }
    public static List<ClientTooltipComponent> gatherTooltipComponents(ItemStack stack,List<? extends FormattedText> text,
            Optional<TooltipComponent> image,int x,int width,int height,Font font){
        var elements=new ArrayList<Either<FormattedText,TooltipComponent>>();
        for(var line:text)elements.add(Either.left(line));
        image.ifPresent(component->elements.add(Math.min(1,elements.size()),Either.right(component)));
        return TooltipBridge.gatherTooltipComponentsFromElements(stack,elements,x,width,height,font);
    }
}
