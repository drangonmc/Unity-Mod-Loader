package qa.unity44.mixin;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Pseudo
@Mixin(targets="xaero.hud.minimap.render.MinimapPipRenderer",remap=false)
abstract class MapTexture {
    @Inject(method="renderToTexture(Lxaero/hud/minimap/render/MinimapPipRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V",at=@At(value="INVOKE",target="Lxaero/common/minimap/MinimapProcessor;onRender(IIIIDFIIFLxaero/lib/client/graphics/XaeroBufferProvider;II)V",shift=At.Shift.AFTER))
    private void drawn(CallbackInfo ci){qa.unity44.MapObservation.drawn();}
}
