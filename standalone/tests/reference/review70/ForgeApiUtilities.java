import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.gson.*;
import com.google.gson.reflect.TypeToken;
import io.netty.buffer.Unpooled;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.SharedConstants;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.Bootstrap;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.common.util.*;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** The same unmodified SDK-compiled program is executed on each class path. */
public final class ForgeApiUtilities {
    private static final Map<String, Object> values = new TreeMap<>();

    private static void check(String name, Object actual, Object expected) {
        if (!expected.equals(actual)) throw new AssertionError(name + " expected " + expected + " got " + actual);
        if (values.put(name, actual) != null) throw new AssertionError(name);
    }

    private static void nbt() {
        var id = UUID.fromString("12345678-1234-5678-1234-567812345678");
        var b = new INBTBuilder.Builder();
        var tag = b.put("uuid", id).put("value", "text").put("bool", true)
                .putByte("one", (byte) -11).putShort("two", (short) 200).putInt("four", 129)
                .putLong("eight", 15000000000L).putFloat("half", 0.5f).putDouble("pi", Math.PI)
                .putByteArray("bytes", (byte) 1, (byte) 3).putIntArray("ints", 17, -31)
                .putLongArray("longs", 12345678000L).tag("nested", b.nbt().putInt("key", 61).build()).build();
        check("nbt.uuid", UUIDUtil.uuidFromIntArray(tag.getIntArray("uuid").orElseThrow()), id);
        check("nbt.text", tag.getStringOr("value", ""), "text");
        check("nbt.bool", tag.getBooleanOr("bool", false), true);
        check("nbt.byte", tag.getByte("one").orElseThrow(), (byte) -11);
        check("nbt.short", tag.getShort("two").orElseThrow(), (short) 200);
        check("nbt.int", tag.getInt("four").orElseThrow(), 129);
        check("nbt.long", tag.getLong("eight").orElseThrow(), 15000000000L);
        check("nbt.float", tag.getFloat("half").orElseThrow(), 0.5f);
        check("nbt.double", tag.getDouble("pi").orElseThrow(), Math.PI);
        check("nbt.bytes", tag.getByteArray("bytes").orElseThrow()[1], (byte) 3);
        check("nbt.ints", tag.getIntArray("ints").orElseThrow()[1], -31);
        check("nbt.longs", tag.getLongArray("longs").orElseThrow()[0], 12345678000L);
        check("nbt.nested", tag.getCompoundOrEmpty("nested").getIntOr("key", 0), 61);
        var data = new JsonObject();
        check("json.absent", JsonUtils.readNBT(data, "tag") == null, true);
        data.addProperty("tag", "{foo:4}");
        check("json.snbt", JsonUtils.readNBT(data, "tag").getIntOr("foo", 0), 4);
        data.addProperty("tag", "not a compound");
        boolean rejected = false;
        try { JsonUtils.readNBT(data, "tag"); } catch (JsonSyntaxException invalid) { rejected = true; }
        check("json.rejected", rejected, true);
        var gson = new GsonBuilder()
            .registerTypeAdapter(ImmutableList.class, JsonUtils.ImmutableListTypeAdapter.INSTANCE)
            .registerTypeAdapter(ImmutableMap.class, JsonUtils.ImmutableMapTypeAdapter.INSTANCE).create();
        var list = new TypeToken<ImmutableList<Integer>>() {}.getType();
        var map = new TypeToken<ImmutableMap<String, Integer>>() {}.getType();
        check("json.list", gson.fromJson("[2,3]", list), ImmutableList.of(2,3));
        check("json.map", gson.fromJson("{\"b\":1}", map), ImmutableMap.of("b",1));
        check("json.listWrite", gson.toJson(ImmutableList.of(8,9), list), "[8,9]");
        check("json.mapWrite", gson.toJson(ImmutableMap.of("a",1), map), "{\"a\":1}");
    }

    private static void utility() {
        for (boolean concurrent : new boolean[]{false,true}) {
            var state = new AtomicInteger();
            ClearableLazy<Integer> lazy = concurrent ? ClearableLazy.concurrentOf(state::incrementAndGet) : ClearableLazy.of(state::incrementAndGet);
            check("lazy.initial." + concurrent, state.get(), 0);
            check("lazy.first." + concurrent, lazy.get(), 1);
            check("lazy.repeat." + concurrent, lazy.get(), 1);
            lazy.invalidate();
            check("lazy.invalidate." + concurrent, lazy.get(), 2);
        }
        var props = new SortedProperties();
        props.put("z", "last"); props.put("a", "first");
        check("properties.keys", List.copyOf(props.keySet()), List.of("a","z"));
        check("properties.enum", Collections.list(props.keys()), List.of("a","z"));
        check("properties.order", props.entrySet().iterator().next().getValue(), "first");
        var buf = new StringBuilder("a");
        new LogMessageAdapter(b -> b.append(12)).formatTo(buf);
        check("log.format", buf.toString(), "a12");
        var table = new TablePrinter<String>().header("field", String::toString).add("abc","longer");
        check("table.header", table.toString().contains("field"), true);
        check("table.row", table.toString().contains("longer"), true);
        table.clearRows();
        check("table.clear", table.toString().contains("longer"), false);
        byte[] data = {1,85,-1,42};
        var byteBuf = Unpooled.wrappedBuffer(data).readerIndex(2);
        try {
            check("hex.mark", HexDumper.dump(byteBuf), HexDumper.dump(data,2));
            check("hex.cursor", byteBuf.readerIndex(), 2);
            check("hex.array", HexDumper.dump(data).contains("01 55 FF 2A"), true);
        } finally { byteBuf.release(); }
        var sound = new ForgeSoundType(1, 1, () -> SoundEvents.WOOD_BREAK, () -> SoundEvents.WOOD_STEP,
                () -> SoundEvents.WOOD_PLACE, () -> SoundEvents.WOOD_HIT, () -> SoundEvents.WOOD_FALL);
        check("sound.lazy", sound.getBreakSound() == SoundEvents.WOOD_BREAK, true);
        check("sound.hits", sound.getHitSound() == SoundEvents.WOOD_HIT, true);
        check("sound.fall", sound.getFallSound() == SoundEvents.WOOD_FALL, true);
    }

    private static void transforms() {
        var rotation = TransformationHelper.quatFromXYZ(0, 0, 90, true);
        check("transform.rotate", Math.round(rotation.transform(new Vector3f(1, 0, 0)).y), 1);
        check("transform.linear", TransformationHelper.lerp(new Vector3f(), new Vector3f(4,0,0), 0.25f).x, 1.0f);
        var halfway = TransformationHelper.slerp(new Quaternionf(), rotation, 0.5f);
        check("transform.spherical", Math.round(halfway.transform(new Vector3f(1, 0, 0)).y*100), 71);
        check("transform.epsilon", TransformationHelper.epsilonEquals(new Vector4f(0), new Vector4f(0.001f), 0.01f), true);
        var matrix = TransformationHelper.Deserializer.parseMatrix(JsonParser.parseString("[[1,0,0,42],[0,1,0,0],[0,0,1,0]]"));
        check("transform.matrix", matrix.m30(), 42f);
        check("transform.origin", TransformationHelper.TransformOrigin.fromString("center").getSerializedName(), "center");
    }

    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        nbt();
        utility();
        transforms();
        Files.writeString(Path.of(args[0]), new Gson().toJson(values));
    }
}
