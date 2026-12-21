package mc.unity.adapter.ecology;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import mc.unity.adapter.neoforge.ConditionalData;
import mc.unity.adapter.neoforge.NeoBiomes;
import mc.unity.core.WorldRegistries;
import net.neoforged.neoforge.common.world.BiomeModifier;

/** Both modifier registries are applied by phase to the same world-owned biome builder. */
public final class BiomeRules {
    private BiomeRules() {}

    public static void install() {
        WorldRegistries.add(NeoBiomes.FORGE_MODIFIERS, new Codec<BiomeModifier>() {
            @Override
            public <T> DataResult<Pair<BiomeModifier, T>> decode(DynamicOps<T> ops, T input) {
                try {
                    if (!ConditionalData.biomeEnabled(ops, input))
                        return DataResult.success(Pair.of(NeoBiomes.inactive(), ops.empty()));
                } catch (RuntimeException malformed) {
                    return DataResult.error(() -> "Invalid Forge biome modifier conditions: " + malformed.getMessage());
                }
                return BiomeModifier.DIRECT_CODEC.decode(ops, convert(ops, input, "forge:", "neoforge:"));
            }

            @Override
            public <T> DataResult<T> encode(BiomeModifier modifier, DynamicOps<T> ops, T prefix) {
                return BiomeModifier.DIRECT_CODEC.encode(modifier, ops, prefix)
                    .map(value -> convert(ops, value, "neoforge:", "forge:"));
            }
        }, null, false);
    }

    private static <T> T convert(DynamicOps<T> ops, T input, String from, String to) {
        var type = ops.get(input, "type").flatMap(ops::getStringValue).result();
        if (type.isEmpty() || !type.get().startsWith(from)) return input;
        return ops.set(ops.remove(input, "type"), "type", ops.createString(to + type.get().substring(from.length())));
    }
}
