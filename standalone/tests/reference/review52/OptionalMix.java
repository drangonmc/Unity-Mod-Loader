package qa.unity52.optional;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
@Mixin(targets="de.siphalor.amecs.key_modifiers.impl.Optional52Target",remap=false)
public class OptionalMix {
    @Unique private static Runnable unity52Task(){return ()->System.nanoTime();}
    @Redirect(method="install",at=@At(value="INVOKE",target="Ljava/lang/System;nanoTime()J"),require=0)
    private static long optionalTimer(){unity52Task().run();return 0;}
}
