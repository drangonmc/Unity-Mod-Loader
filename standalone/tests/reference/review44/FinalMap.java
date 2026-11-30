package qa.unity44.mixin;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(GuiRenderState.class)
abstract class FinalMap {
    @Inject(method="addPicturesInPictureState",at=@At("HEAD"))
    private void inspect(PictureInPictureRenderState state,CallbackInfo ci){qa.unity44.MapObservation.submitted(state);}
}
