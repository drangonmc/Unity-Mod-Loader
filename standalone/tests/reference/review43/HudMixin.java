package qa.unity42.mixin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.gui.Hud;
import qa.unity43.HudTrace;
@Mixin(Hud.class)
abstract class HudMixin {
    @Inject(method="extractRenderState",at=@At("HEAD")) private void begin(CallbackInfo ci){HudTrace.begin();}
    @Inject(method="extractRenderState",at=@At("RETURN")) private void end(CallbackInfo ci){HudTrace.end();}
    @Inject(method="extractItemHotbar",at=@At("HEAD")) private void items(CallbackInfo ci){HudTrace.mark("item");}
    @Inject(method="extractPlayerHealth",at=@At("HEAD")) private void hp(CallbackInfo ci){HudTrace.mark("health");}
}
