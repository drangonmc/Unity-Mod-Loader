package qa.unity51.light.mixin;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(ChatComponent.class)
public class ChatMatrix {
    @Inject(method="extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V",at=@At("HEAD"))
    private void observe(GuiGraphicsExtractor gui,Font font,int ticks,int x,int y,ChatComponent.DisplayMode mode,boolean focused,CallbackInfo info){
        qa.unity51.light.Screens.check(gui);
    }
}
