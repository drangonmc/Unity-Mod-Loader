package qa.purity.mixin;

@org.spongepowered.asm.mixin.Mixin(targets="unused.library.ExampleWidget",remap=false)
abstract class OptionalMixin {
    @org.spongepowered.asm.mixin.injection.Inject(method="update", at=@org.spongepowered.asm.mixin.injection.At("HEAD"), require=0)
    private void observe(org.spongepowered.asm.mixin.injection.callback.CallbackInfo callback) {}
}
