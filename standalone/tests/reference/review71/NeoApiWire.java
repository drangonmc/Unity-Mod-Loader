package qa.review71;

import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.common.conditions.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.*;
import net.neoforged.neoforge.network.negotiation.*;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Probe the real, frozen server registries after all built-ins and mod entries exist. */
public final class NeoApiWire {
    public static String verify(RegistryAccess access) {
        var types = NeoForgeRegistries.FLUID_TYPES;
        var ingredients = NeoForgeRegistries.FLUID_INGREDIENT_TYPES;
        var conditions = NeoForgeRegistries.CONDITION_SERIALIZERS;
        if (types.size() < 3 || ingredients.size() < 6 || conditions.size() < 9)
            throw new AssertionError("Incomplete NeoForge registries");
        var water = new FluidStack(Fluids.WATER, 1000);
        var lava = new FluidStack(Fluids.LAVA, 1000);
        if (water.getFluidType() != NeoForgeMod.WATER_TYPE.value() || lava.getFluidType() != NeoForgeMod.LAVA_TYPE.value()
                || water.getFluidType().getViscosity() != 1000 || lava.getFluidType().getViscosity() != 6000)
            throw new AssertionError("Fluid type mismatch");
        var payload = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
        int length;
        try {
            var simple = SizedFluidIngredient.of(Fluids.WATER, 500);
            SizedFluidIngredient.STREAM_CODEC.encode(payload, simple);
            length = payload.readableBytes();
            payload.markReaderIndex();
            if (payload.readVarInt() != ingredients.getId(simple.ingredient().getType()))
                throw new AssertionError("Wrong fluid ingredient registry ID");
            payload.resetReaderIndex();
            var decoded = SizedFluidIngredient.STREAM_CODEC.decode(payload);
            if (payload.isReadable() || decoded.amount() != 500 || !decoded.test(water) || decoded.test(lava)
                    || decoded.test(water.copyWithAmount(499))) throw new AssertionError("Fluid ingredient round trip");
        } finally {
            payload.release();
        }
        var ctx = new ConditionContext(List.of(), access, access, FeatureFlags.VANILLA_SET);
        var rule = NeoForgeConditions.and(NeoForgeConditions.itemRegistered("minecraft:apple"),
                NeoForgeConditions.not(NeoForgeConditions.never()));
        var ops = access.createSerializationContext(JsonOps.INSTANCE);
        var encoded = ICondition.CODEC.encodeStart(ops, rule).getOrThrow();
        if (!ICondition.CODEC.parse(ops, encoded).getOrThrow().test(ctx)) throw new AssertionError("Condition round trip");
        var channel = new NegotiableNetworkComponent(Identifier.parse("minecraft:sample"), "1", Optional.of(PacketFlow.CLIENTBOUND), false);
        var negotiated = NetworkComponentNegotiator.negotiate(List.of(channel), List.of(channel));
        if (!negotiated.success() || negotiated.components().size() != 1) throw new AssertionError("Negotiation");
        return "fluidTypes=" + types.size() + " ingredients=" + ingredients.size() + " conditions=" + conditions.size()
            + " bytes=" + length + " conditionRoundTrip=true negotiated=true";
    }
}
