package qa.unity42.mixin;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Pseudo
@Mixin(targets="de.maxhenkel.voicechat.intercompatibility.ForgeClientCompatibilityManager",remap=false)
abstract class VoiceHudMixin {
    @Inject(method="lambda$onAddGuiOverlayLayers$0",at=@At("HEAD"))
    private void observe(CallbackInfo ci){qa.unity43.HudTrace.mark("voice");}
}
