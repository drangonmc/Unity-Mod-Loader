package qa.review70;

import com.google.gson.Gson;
import io.netty.buffer.Unpooled;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.*;
import net.minecraft.network.*;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.flag.FeatureFlags;
import net.neoforged.neoforge.common.*;
import net.neoforged.neoforge.common.conditions.*;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.common.world.poi.PoiStateSet;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;
import net.neoforged.neoforge.network.negotiation.*;
import net.neoforged.neoforge.network.payload.ModdedNetworkQueryComponent;

/** Link once against the pinned official SDK, then run the identical bytecode on both implementations. */
public final class NeoApiCases {
    private static final Map<String, Object> results = new TreeMap<>();
    private static void check(String key, Object observed, Object expected) {
        if (!Objects.equals(observed, expected)) throw new AssertionError(key + " observed " + observed + ", expected " + expected);
        if (results.put(key, observed) != null) throw new AssertionError(key);
    }

    private static void types() {
        var defaults = new FluidType(FluidType.Properties.create());
        check("defaults.motion", defaults.motionScale(null), 0.014D);
        check("defaults.viscosity", defaults.getViscosity(), 1000);
        check("defaults.temperature", defaults.getTemperature(), 300);
        check("defaults.density", defaults.getDensity(), 1000);
        check("defaults.noLight", defaults.getLightLevel(), 0);
        check("defaults.rarity", defaults.getRarity(), Rarity.COMMON);
        check("defaults.fall", defaults.getFallDistanceModifier(null), 0.5F);
        check("defaults.extinguish", defaults.canExtinguish(null), false);
        check("defaults.canPush", defaults.canPushEntity(null), true);
        check("defaults.path", defaults.getBlockPathType(null, null, BlockPos.ZERO, null, false), PathType.WATER);
        check("defaults.adjacent", defaults.getAdjacentBlockPathType(null, null, BlockPos.ZERO, null, null), PathType.WATER_BORDER);
        var key = SoundAction.get("sample:fill");
        check("sound.identity", key == SoundAction.get("sample:fill"), true);
        check("sound.name", key.name(), "sample:fill");
        var props = FluidType.Properties.create().descriptionId("fluid.sample.mist")
                .density(-5).viscosity(37).temperature(502).lightLevel(8)
                .motionScale(0.05D).canPushEntity(false).canSwim(false).canDrown(false)
                .fallDistanceModifier(0.25F).canExtinguish(true).canHydrate(true)
                .canConvertToSource(true).supportsBoating(true).isWaterLike(true)
                .rarity(Rarity.EPIC).sound(key, SoundEvents.BUCKET_FILL).pathType(PathType.LAVA)
                .adjacentPathType(null).addDripstoneDripping(0.5F, ParticleTypes.DRIPPING_WATER,
                    Blocks.WATER_CAULDRON, SoundEvents.POINTED_DRIPSTONE_DRIP_WATER_INTO_CAULDRON);
        var mist = new FluidType(props);
        props.viscosity(101).temperature(999).sound(key, SoundEvents.BUCKET_EMPTY);
        check("fluid.description", mist.getDescriptionId(), "fluid.sample.mist");
        check("fluid.viscosity", mist.getViscosity(), 37);
        check("fluid.temperature", mist.getTemperature(), 502);
        check("fluid.density", mist.getDensity(), -5);
        check("fluid.gas", mist.isLighterThanAir(), true);
        check("fluid.light", mist.getLightLevel(), 8);
        check("fluid.motion", mist.motionScale(null), 0.05D);
        check("fluid.push", mist.canPushEntity(null), false);
        check("fluid.swim", mist.canSwim(null), false);
        check("fluid.drown", mist.canDrownIn(null), false);
        check("fluid.fall", mist.getFallDistanceModifier(null), 0.25F);
        check("fluid.convert", mist.canConvertToSource(FluidStack.EMPTY), true);
        check("fluid.hydrate", mist.canHydrate(FluidStack.EMPTY), true);
        check("fluid.boat", mist.supportsBoating(null), true);
        check("fluid.waterLike", mist.getIsWaterLike(), true);
        check("fluid.rarity", mist.getRarity(FluidStack.EMPTY), Rarity.EPIC);
        check("fluid.soundCopy", mist.getSound(key) == SoundEvents.BUCKET_FILL, true);
        check("drip.particle", mist.getDripInfo().dripParticle() == ParticleTypes.DRIPPING_WATER, true);
        check("drip.chance", mist.getDripInfo().chance(), .5F);
        check("drip.cauldron", mist.getDripInfo().filledCauldron() == Blocks.WATER_CAULDRON, true);
        check("drip.sound", mist.getSound(SoundActions.CAULDRON_DRIP) == SoundEvents.POINTED_DRIPSTONE_DRIP_WATER_INTO_CAULDRON, true);
    }

    private static void codecs() {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var id = Identifier.parse("sample:inventory");
            var query = new ModdedNetworkQueryComponent(id, "2", Optional.of(PacketFlow.CLIENTBOUND), true);
            ModdedNetworkQueryComponent.STREAM_CODEC.encode(buffer, query);
            check("query.roundTrip", ModdedNetworkQueryComponent.STREAM_CODEC.decode(buffer).equals(query), true);
            var candidate = new NegotiableNetworkComponent(query);
            check("query.key", candidate.id().toString(), "sample:inventory");
            check("query.version", candidate.version(), "2");
            check("query.optional", candidate.optional(), true);
            check("query.flow", candidate.flow().orElseThrow(), PacketFlow.CLIENTBOUND);
            var missing = NetworkComponentNegotiator.negotiate(List.of(candidate), List.of());
            check("negotiation.optional", missing.success(), true);
            check("negotiation.omitted", missing.components().size(), 0);
            var bytes = new byte[] { -1, 0, 1, 2 };
            NeoForgeStreamCodecs.UNBOUNDED_BYTE_ARRAY.encode(buffer, bytes);
            check("codec.bytes", Arrays.equals(NeoForgeStreamCodecs.UNBOUNDED_BYTE_ARRAY.decode(buffer), bytes), true);
            var pos = new ChunkPos(-900, 303);
            NeoForgeStreamCodecs.CHUNK_POS.encode(buffer, pos);
            check("codec.chunk", NeoForgeStreamCodecs.CHUNK_POS.decode(buffer).equals(pos), true);
            NeoForgeStreamCodecs.registryKey().encode(buffer, Registries.FLUID);
            check("codec.registry", NeoForgeStreamCodecs.registryKey().decode(buffer).equals(Registries.FLUID), true);
            var calls = new AtomicInteger();
            var lazy = NeoForgeStreamCodecs.<FriendlyByteBuf,PacketFlow>lazy(() -> {
                calls.incrementAndGet();
                return NeoForgeStreamCodecs.enumCodec(PacketFlow.class);
            });
            check("codec.lazyBefore", calls.get(), 0);
            lazy.encode(buffer, PacketFlow.SERVERBOUND);
            check("codec.lazyValue", lazy.decode(buffer), PacketFlow.SERVERBOUND);
            check("codec.lazyOnce", calls.get(), 1);
            var unit = NeoForgeStreamCodecs.uncheckedUnit("fixed");
            unit.encode(buffer, "anything");
            check("codec.unit", unit.decode(buffer), "fixed");
            check("codec.trailing", buffer.readableBytes(), 0);
        } finally {
            buffer.release();
        }
    }

    private static void content() {
        var poi = new PoiStateSet(Set.of(Blocks.CHEST.defaultBlockState(), Blocks.BARREL.defaultBlockState()));
        check("poi.size", poi.size(), 2);
        check("poi.contents", poi.contains(Blocks.BARREL.defaultBlockState()), true);
        check("poi.excluded", poi.contains(Blocks.STONE.defaultBlockState()), false);
        var apples = SizedIngredient.of(Items.APPLE, 8);
        check("sized.amount", apples.count(), 8);
        check("sized.small", apples.test(new ItemStack(Items.APPLE, 7)), false);
        check("sized.exact", apples.test(new ItemStack(Items.APPLE, 8)), true);
        check("sized.surplus", apples.test(new ItemStack(Items.APPLE, 9)), true);
        check("conditions.always", NeoForgeConditions.always().test(ICondition.IContext.EMPTY), true);
        check("conditions.never", NeoForgeConditions.never().test(ICondition.IContext.EMPTY), false);
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var context = new ConditionContext(List.of(), registries, registries, FeatureFlags.VANILLA_SET);
        check("conditions.registered", NeoForgeConditions.itemRegistered("minecraft:apple").test(context), true);
        check("conditions.unknown", NeoForgeConditions.itemRegistered("sample:missing").test(context), false);
        check("conditions.feature", NeoForgeConditions.featureFlagsEnabled(FeatureFlags.VANILLA_SET).test(context), true);
    }

    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var apple = Items.APPLE.builtInRegistryHolder();
        if (!apple.areComponentsBound()) apple.bindComponents(DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, 64).build());
        types();
        codecs();
        content();
        Files.writeString(Path.of(args[0]), new Gson().toJson(results));
    }
}
