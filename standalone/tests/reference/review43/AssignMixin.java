package qa.unity42.mixin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.gui.Gui;
@Mixin(Gui.class)
abstract class AssignMixin {
    @Inject(method="setScreen",at=@At(value="FIELD",target="Lnet/minecraft/client/gui/Gui;screen:Lnet/minecraft/client/gui/screens/Screen;",opcode=181,shift=At.Shift.AFTER))
    private void observe(CallbackInfo ci){qa.unity43.HudTrace.assigned++;}
}
