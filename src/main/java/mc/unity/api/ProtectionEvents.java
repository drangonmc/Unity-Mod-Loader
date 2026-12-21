package mc.unity.api;

import java.util.List;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;

/** Server-side pre-mutation decisions for standard world interactions. */
public interface ProtectionEvents {
    default boolean burn(ServerLevel level,BlockPos pos,BlockPos source){return true;}
    default boolean ignite(ServerLevel level,BlockPos pos,BlockPos source,Entity actor,String cause){return true;}
    default BlockState spread(ServerLevel level,BlockPos pos,BlockPos source,BlockState next){return next;}
    default boolean flow(ServerLevel level,BlockPos source,Direction face){return true;}
    default boolean pistonListening(boolean extend){return false;}
    default boolean piston(ServerLevel level,BlockPos source,Direction face,boolean extend,List<BlockPos> affected){return true;}
    default boolean changeBlock(Entity actor,BlockPos pos,BlockState next){return true;}
    default boolean hangingPlace(BlockAttachedEntity entity,UseOnContext ctx){return true;}
    default boolean hangingBreak(BlockAttachedEntity entity,DamageSource source,String cause){return true;}
    default boolean dropItem(ServerPlayer player,ItemEntity item){return true;}
}
