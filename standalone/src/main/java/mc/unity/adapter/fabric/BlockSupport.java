package mc.unity.adapter.fabric;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.Set;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Read the same registered block identities as Fabric's BlockEntityType accessor. */
public final class BlockSupport {
    private static final VarHandle VALID_BLOCKS;
    static {
        try {
            var lookup = MethodHandles.privateLookupIn(BlockEntityType.class, MethodHandles.lookup());
            VALID_BLOCKS = lookup.findVarHandle(BlockEntityType.class, "validBlocks", Set.class);
        } catch (ReflectiveOperationException missing) {
            throw new ExceptionInInitializerError(missing);
        }
    }

    private BlockSupport() {}

    @SuppressWarnings("unchecked")
    public static Set<Block> validBlocks(BlockEntityType<?> type) {
        return java.util.Collections.unmodifiableSet((Set<Block>) VALID_BLOCKS.get(type));
    }
}
