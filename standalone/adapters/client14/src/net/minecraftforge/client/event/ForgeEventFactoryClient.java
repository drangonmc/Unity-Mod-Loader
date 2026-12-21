/*
 * Portions copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */
package net.minecraftforge.client.event;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

public final class ForgeEventFactoryClient {
    private ForgeEventFactoryClient(){}
    public static Screen onScreenOpening(Screen old,Screen screen){
        var event=new ScreenEvent.Opening(old,screen);
        return ScreenEvent.Opening.BUS.post(event)?null:event.getNewScreen();
    }
    public static void onScreenClose(Screen screen){ScreenEvent.Closing.BUS.post(new ScreenEvent.Closing(screen));}
    public static void onContainerRenderBackground(AbstractContainerScreen<?> screen,GuiGraphicsExtractor graphics,int x,int y){
        var bus=ContainerScreenEvent.Render.Background.BUS;
        if(bus.hasListeners())bus.post(new ContainerScreenEvent.Render.Background(screen,graphics,x,y));
    }
    public static void onContainerRenderForeground(AbstractContainerScreen<?> screen,GuiGraphicsExtractor graphics,int x,int y){
        var bus=ContainerScreenEvent.Render.Foreground.BUS;
        if(bus.hasListeners())bus.post(new ContainerScreenEvent.Render.Foreground(screen,graphics,x,y));
    }
}
