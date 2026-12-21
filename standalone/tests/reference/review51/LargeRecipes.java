package qa.unity51.limit.mixin;
import java.util.*;
import net.minecraft.world.item.crafting.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(RecipeManager.class)
public class LargeRecipes {
    @Inject(method="getRecipes",at=@At("RETURN"),cancellable=true)
    private void sample(CallbackInfoReturnable<Collection<RecipeHolder<?>>> ci){
        if(Boolean.TRUE.equals(qa.unity51.limit.RecipeLimit.expand.get())){
            var sample=ci.getReturnValue().stream().filter(r->r.value().getSerializer()==SmeltingRecipe.SERIALIZER).findFirst().orElseThrow();
            ci.setReturnValue(Collections.nCopies(65537,sample));
        }
    }
}
