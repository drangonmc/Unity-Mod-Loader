package qa.unity42.mixin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.gui.components.spectator.SpectatorGui;
@Mixin(SpectatorGui.class)
abstract class SpectatorMixin {
    @Inject(method="extractHotbar",at=@At("HEAD")) private void mark(CallbackInfo ci){qa.unity43.HudTrace.mark("spectator");}
}
