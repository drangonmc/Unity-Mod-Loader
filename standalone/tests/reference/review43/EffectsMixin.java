package qa.unity42.mixin;
import net.minecraft.client.gui.screens.inventory.EffectsInInventory;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(EffectsInInventory.class)
abstract class EffectsMixin {
    @Inject(method="extractEffects",at=@At("HEAD"))
    private void geometry(GuiGraphicsExtractor g,java.util.Collection<?> active,int x,int spacing,int mouseX,int mouseY,int width,CallbackInfo ci){
        if(qa.unity43.HudTrace.measureEffects){qa.unity43.HudTrace.effectX=x;qa.unity43.HudTrace.effectWidth=width;qa.unity43.HudTrace.effectDraws++;}
    }
}
