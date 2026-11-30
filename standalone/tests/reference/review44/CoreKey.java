package qa.unity44.mixin;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Pseudo
@Mixin(targets="xaero.common.core.XaeroMinimapCore",remap=false)
abstract class CoreKey {
    @Inject(method="onToggleKeyIsDown",at=@At("HEAD"))
    private static void check(CallbackInfoReturnable<Boolean> ci){qa.unity44.MapObservation.core();}
}
