package qa.review62;
import net.minecraft.core.BlockPos;
public final class ReplacedBreak {
    public boolean destroyBlock(BlockPos pos) { return pos.getY() > 0; }

    public static void main(String[] args) throws Exception {
        byte[] bytes;
        try(var in=ReplacedBreak.class.getResourceAsStream("ReplacedBreak.class")) { bytes=in.readAllBytes(); }
        var patch=Class.forName("mc.unity.bootstrap.HarvestPatches").getDeclaredMethod("afterMixins",byte[].class);
        patch.setAccessible(true);
        byte[] output=(byte[])patch.invoke(null,bytes);
        if (!java.util.Arrays.equals(bytes,output)) throw new AssertionError("Replacement bytecode changed");
        System.out.println("REVIEW_REPLACEMENT_PRESERVED");
    }
}
