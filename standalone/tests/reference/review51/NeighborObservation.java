package qa.unity51.review.mixin;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.*;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(targets="net.minecraft.world.level.redstone.CollectingNeighborUpdater$MultiNeighborUpdate")
public abstract class NeighborObservation {
    @Shadow @Final private BlockPos sourcePos;
    @Shadow @Final private Direction skipDirection;
    @Shadow public abstract void forEachUpdatedPos(Consumer<BlockPos> consumer);
    @Inject(method="runNext",at=@At("HEAD"))
    private void collect(Level level,CallbackInfoReturnable<Boolean> callback){
        if(!sourcePos.equals(qa.unity51.Review.source))return;
        var targets=new ArrayList<BlockPos>();forEachUpdatedPos(targets::add);
        qa.unity51.Review.directions(sourcePos,skipDirection,targets);
    }
}
