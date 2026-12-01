package qa.unity46.tint.mixin;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.block.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ModelBlockRenderer.class)
public class TintWitness {
    @Unique private static final Set<Integer> unitySeen=ConcurrentHashMap.newKeySet();
    @Inject(method="computeTintColor",at=@At("RETURN"))
    private void unityObserve(BlockAndTintGetter view,BlockState state,BlockPos pos,int index,CallbackInfoReturnable<Integer> result){
        if(pos.getZ()!=55 || pos.getX()<834 || pos.getX()>842 || index!=0)return;
        int expected=state.is(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.parse("minecraft:yellow_concrete")))?0xffff0080:state.is(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.parse("minecraft:purple_concrete")))?0xff00ff20:0;
        if(expected!=0 && result.getReturnValueI()==expected && unitySeen.add(expected))
            System.out.println("U46 WORLD TINT "+Integer.toHexString(expected)+" "+pos.toShortString());
    }
}

