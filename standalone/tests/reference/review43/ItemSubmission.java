package qa.unity42.mixin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import qa.unity42.Observation;

@Mixin(GuiGraphicsExtractor.class)
abstract class ItemSubmission {
    @Inject(method="item(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;III)V",at=@At("HEAD"))
    private void observe(LivingEntity entity,Level level,ItemStack item,int x,int y,int seed,CallbackInfo ci){
        Observation.observe(item);
    }
}
