/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.minecraftforge.fluids;

import com.google.common.collect.ImmutableMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.common.SoundActions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.common.SoundAction;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.jetbrains.annotations.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.material.Fluids;

public class FluidType {
    public static final int BUCKET_VOLUME=1000;
    private static Properties vanillaProperties(net.minecraft.world.level.material.Fluid fluid){
        var props=Properties.create();
        if(fluid==net.minecraft.world.level.material.Fluids.WATER)return props.descriptionId("block.minecraft.water")
                    .fallDistanceModifier(0F)
                    .canExtinguish(true)
                    .canConvertToSource(true)
                    .supportsBoating(true)
                    .sound(SoundActions.BUCKET_FILL, SoundEvents.BUCKET_FILL)
                    .sound(SoundActions.BUCKET_EMPTY, SoundEvents.BUCKET_EMPTY)
                    .sound(SoundActions.FLUID_VAPORIZE, SoundEvents.FIRE_EXTINGUISH)
                    .canHydrate(true);
        if(fluid==net.minecraft.world.level.material.Fluids.LAVA)return props.descriptionId("block.minecraft.lava")
                    .canSwim(false)
                    .canDrown(false)
                    .pathType(PathType.LAVA)
                    .adjacentPathType(null)
                    .sound(SoundActions.BUCKET_FILL, SoundEvents.BUCKET_FILL_LAVA)
                    .sound(SoundActions.BUCKET_EMPTY, SoundEvents.BUCKET_EMPTY_LAVA)
                    .lightLevel(15)
                    .density(3000)
                    .viscosity(6000)
                    .temperature(1300);
        if(fluid==net.minecraft.world.level.material.Fluids.EMPTY)return props.descriptionId("block.minecraft.air")
                    .motionScale(1D)
                    .canPushEntity(false)
                    .canSwim(false)
                    .canDrown(false)
                    .fallDistanceModifier(1F)
                    .pathType(null)
                    .adjacentPathType(null)
                    .density(0)
                    .temperature(0)
                    .viscosity(0);
        return props.descriptionId(net.minecraft.util.Util.makeDescriptionId("fluid_type",net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(fluid)));
    }
    public String getDescriptionId(){
        if(descriptionId==null){
            var registry=mc.unity.core.Content.registry(net.minecraft.resources.ResourceKey.<FluidType>createRegistryKey(net.minecraft.resources.Identifier.parse("forge:fluid_type")));
            descriptionId=net.minecraft.util.Util.makeDescriptionId("fluid_type",registry==null?null:registry.getKey(this));
        }
        return descriptionId;
    }
    private String descriptionId;
    private final double motionScale;
    private final boolean canPushEntity;
    private final boolean canSwim;
    private final boolean canDrown;
    private final float fallDistanceModifier;
    private final boolean canExtinguish;
    private final boolean canConvertToSource;
    private final boolean supportsBoating;
    @Nullable
    private final PathType pathType, adjacentPathType;
    private final boolean canHydrate;
    private final int lightLevel;
    private final int density;
    private final int temperature;
    private final int viscosity;
    private final Rarity rarity;

    /**
     * A map of actions performed to sound that should be played.
     */
    protected final Map<SoundAction, SoundEvent> sounds;

    /**
     * Default constructor.
     *
     * @param properties the general properties of the fluid type
     */
    public FluidType(final Properties properties) {
        this.descriptionId = properties.descriptionId;
        this.motionScale = properties.motionScale;
        this.canPushEntity = properties.canPushEntity;
        this.canSwim = properties.canSwim;
        this.canDrown = properties.canDrown;
        this.fallDistanceModifier = properties.fallDistanceModifier;
        this.canExtinguish = properties.canExtinguish;
        this.canConvertToSource = properties.canConvertToSource;
        this.supportsBoating = properties.supportsBoating;
        this.pathType = properties.pathType;
        this.adjacentPathType = properties.adjacentPathType;
        this.sounds = ImmutableMap.copyOf(properties.sounds);
        this.canHydrate = properties.canHydrate;
        this.lightLevel = properties.lightLevel;
        this.density = properties.density;
        this.temperature = properties.temperature;
        this.viscosity = properties.viscosity;
        this.rarity = properties.rarity;

        if (FMLEnvironment.dist.isClient()) {
            initializeClient(propertiesExtension -> {
                if (propertiesExtension == this)
                    throw new IllegalStateException("A fluid must supply a separate client extension instance");
                renderProperties = java.util.Objects.requireNonNull(propertiesExtension);
            });
        }
    }
    private Object renderProperties;
    public Object getRenderPropertiesInternal(){return renderProperties;}
    public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions> register){}
    private static final java.util.Map<net.minecraft.world.level.material.Fluid,FluidType> vanilla=new java.util.IdentityHashMap<>();
    public static synchronized FluidType of(net.minecraft.world.level.material.Fluid input){
        var source=input instanceof net.minecraft.world.level.material.FlowingFluid f?f.getSource():input;
        return vanilla.computeIfAbsent(source,key->new FluidType(vanillaProperties(key)){
            @Override public PathType getBlockPathType(FluidState state,BlockGetter level,BlockPos pos,Mob mob,boolean canFluidLog){
                if(key==net.minecraft.world.level.material.Fluids.WATER && !canFluidLog)return null;
                return super.getBlockPathType(state,level,pos,mob,canFluidLog);
            }
            @Override public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions> register){
                boolean water=key==net.minecraft.world.level.material.Fluids.WATER,lava=key==net.minecraft.world.level.material.Fluids.LAVA;
                if(!water&&!lava)return;
                register.accept(new net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions(){
                    public int getTintColor(){return water?0xff3f76e4:0xffffffff;}
                    public net.minecraft.resources.Identifier getStillTexture(){return net.minecraft.resources.Identifier.withDefaultNamespace(water?"block/water_still":"block/lava_still");}
                    public net.minecraft.resources.Identifier getFlowingTexture(){return net.minecraft.resources.Identifier.withDefaultNamespace(water?"block/water_flow":"block/lava_flow");}
                    public net.minecraft.resources.Identifier getOverlayTexture(){return water?net.minecraft.resources.Identifier.withDefaultNamespace("block/water_overlay"):null;}
                });
            }
        });
    }
    public Component getDescription() {
        return Component.translatable(this.getDescriptionId());
    }
    public int getLightLevel() {
        return this.lightLevel;
    }
    public int getDensity() {
        return this.density;
    }
    public int getTemperature() {
        return this.temperature;
    }
    public int getViscosity() {
        return this.viscosity;
    }
    public Rarity getRarity() {
        return this.rarity;
    }
    public SoundEvent getSound(SoundAction action) {
        return this.sounds.get(action);
    }
    public double motionScale(Entity entity) {
        return this.motionScale;
    }
    public boolean canPushEntity(Entity entity) {
        return this.canPushEntity;
    }
    public boolean canSwim(Entity entity) {
        return this.canSwim;
    }
    public float getFallDistanceModifier(Entity entity) {
        return this.fallDistanceModifier;
    }
    public boolean canExtinguish(Entity entity) {
        return this.canExtinguish;
    }
    public boolean canDrownIn(LivingEntity entity) {
        return this.canDrown;
    }
    public boolean supportsBoating(AbstractBoat boat) {
        return this.supportsBoating;
    }
    public boolean supportsBoating(FluidState state, AbstractBoat boat) {
        return this.supportsBoating(boat);
    }
    public boolean canHydrate(Entity entity) {
        return this.canHydrate;
    }
    public SoundEvent getSound(Entity entity, SoundAction action) {
        return this.getSound(action);
    }
    public boolean canExtinguish(FluidState state, BlockGetter getter, BlockPos pos) {
        return this.canExtinguish;
    }
    public boolean canConvertToSource(FluidState state, LevelReader reader, BlockPos pos) {
        return this.canConvertToSource;
    }
    public PathType getBlockPathType(FluidState state, BlockGetter level, BlockPos pos, @Nullable Mob mob, boolean canFluidLog) {
        return this.pathType;
    }
    public PathType getAdjacentBlockPathType(FluidState state, BlockGetter level, BlockPos pos, @Nullable Mob mob, PathType originalType) {
        return this.adjacentPathType;
    }
    public SoundEvent getSound(@Nullable LivingEntity entity, BlockGetter getter, BlockPos pos, SoundAction action) {
        return this.getSound(action);
    }
    public boolean canHydrate(FluidState state, BlockGetter getter, BlockPos pos, BlockState source, BlockPos sourcePos) {
        return this.canHydrate;
    }
    public int getLightLevel(FluidState state, LevelReader getter, BlockPos pos) {
        return this.getLightLevel();
    }
    public int getDensity(FluidState state, LevelReader getter, BlockPos pos) {
        return this.getDensity();
    }
    public int getTemperature(FluidState state, LevelReader getter, BlockPos pos) {
        return this.getTemperature();
    }
    public int getViscosity(FluidState state, LevelReader getter, BlockPos pos) {
        return this.getViscosity();
    }
    public boolean canConvertToSource(FluidStack stack) {
        return this.canConvertToSource;
    }
    public SoundEvent getSound(FluidStack stack, SoundAction action) {
        return this.getSound(action);
    }
    public Component getDescription(FluidStack stack) {
        return Component.translatable(this.getDescriptionId(stack));
    }
    public String getDescriptionId(FluidStack stack) {
        return this.getDescriptionId();
    }
    public boolean canHydrate(FluidStack stack) {
        return this.canHydrate;
    }
    public int getLightLevel(FluidStack stack) {
        return this.getLightLevel();
    }
    public int getDensity(FluidStack stack) {
        return this.getDensity();
    }
    public int getTemperature(FluidStack stack) {
        return this.getTemperature();
    }
    public int getViscosity(FluidStack stack) {
        return this.getViscosity();
    }
    public Rarity getRarity(FluidStack stack) {
        return this.getRarity();
    }
    public final boolean isLighterThanAir() {
        return this.getDensity() <= 0;
    }
    public static FluidType resolve(Fluid fluid) {
        if (fluid instanceof mc.unity.adapter.forge.FluidTypeAccess access) return access.getFluidType();
        return of(fluid);
    }

    public boolean move(FluidState state, LivingEntity entity, Vec3 movementVector, double gravity) {
        return false;
    }

    public void setItemMovement(ItemEntity entity) {
        Vec3 vec3 = entity.getDeltaMovement();
        entity.setDeltaMovement(vec3.x * (double)0.99F, vec3.y + (double)(vec3.y < (double)0.06F ? 5.0E-4F : 0.0F), vec3.z * (double)0.99F);
    }

    public boolean shouldUpdateWhileBoating(FluidState state, AbstractBoat boat, Entity rider) {
        return !this.supportsBoating(state, boat);
    }

    public boolean canRideVehicleUnder(Entity vehicle, Entity rider) {
        if (this == of(Fluids.WATER)) return !vehicle.dismountsUnderwater();
        return true;
    }

    public final boolean isAir() {
        return this == of(Fluids.EMPTY);
    }

    public final boolean isVanilla() {
        return this == of(Fluids.LAVA) || this == of(Fluids.WATER);
    }

    public ItemStack getBucket(FluidStack stack) {
        return new ItemStack(stack.getFluid().getBucket());
    }

    public BlockState getBlockForFluidState(LevelReader getter, BlockPos pos, FluidState state) {
        return state.createLegacyBlock();
    }

    public FluidState getStateForPlacement(LevelReader getter, BlockPos pos, FluidStack stack) {
        return stack.getFluid().defaultFluidState();
    }

    public final boolean canBePlacedInLevel(LevelReader getter, BlockPos pos, FluidState state) {
        return !this.getBlockForFluidState(getter, pos, state).isAir();
    }

    public final boolean canBePlacedInLevel(LevelReader getter, BlockPos pos, FluidStack stack) {
        return this.canBePlacedInLevel(getter, pos, this.getStateForPlacement(getter, pos, stack));
    }

    public boolean isVaporizedOnPlacement(Level level, BlockPos pos, FluidStack stack) {
        if (level.environmentAttributes().getValue(EnvironmentAttributes.WATER_EVAPORATES, pos)) {
            return this == of(Fluids.WATER) || this.getStateForPlacement(level, pos, stack).is(FluidTags.WATER);
        }
        return false;
    }

    public void onVaporize(@Nullable LivingEntity entity, Level level, BlockPos pos, FluidStack stack) {
        SoundEvent sound = this.getSound(entity, level, pos, SoundActions.FLUID_VAPORIZE);
        level.playSound(entity, pos, sound != null ? sound : SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 2.6F + (level.getRandom().nextFloat() - level.getRandom().nextFloat()) * 0.8F);

        for (int l = 0; l < 8; ++l)
            level.addAlwaysVisibleParticle(ParticleTypes.LARGE_SMOKE, (double) pos.getX() + Math.random(), (double) pos.getY() + Math.random(), (double) pos.getZ() + Math.random(), 0.0D, 0.0D, 0.0D);
    }

    public static final class Properties {
        private String descriptionId;
        private double motionScale = 0.014D;
        private boolean canPushEntity = true;
        private boolean canSwim = true;
        private boolean canDrown = true;
        private float fallDistanceModifier = 0.5F;
        private boolean canExtinguish = false;
        private boolean canConvertToSource = false;
        private boolean supportsBoating = false;
        @Nullable
        private PathType pathType = PathType.WATER,
                 adjacentPathType = PathType.WATER_BORDER;
        private final Map<SoundAction, SoundEvent> sounds = new HashMap<>();
        private boolean canHydrate = false;
        private int lightLevel = 0,
                density = 1000,
                temperature = 300,
                viscosity = 1000;
        private Rarity rarity = Rarity.COMMON;

        private Properties() {}

        /**
         * Creates a new instance of the properties.
         *
         * @return the property holder instance
         */
        public static Properties create() {
            return new Properties();
        }

        /**
         * Sets the identifier representing the name of the fluid type.
         *
         * @param descriptionId  the identifier representing the name of the fluid type
         * @return the property holder instance
         */
        public Properties descriptionId(String descriptionId) {
            this.descriptionId = descriptionId;
            return this;
        }

        /**
         * Sets how much the velocity of the fluid should be scaled by.
         *
         * @param motionScale a scalar to multiply to the fluid velocity
         * @return the property holder instance
         */
        public Properties motionScale(double motionScale) {
            this.motionScale = motionScale;
            return this;
        }

        /**
         * Sets whether the fluid can push an entity.
         *
         * @param canPushEntity if the fluid can push an entity
         * @return the property holder instance
         */
        public Properties canPushEntity(boolean canPushEntity) {
            this.canPushEntity = canPushEntity;
            return this;
        }

        /**
         * Sets whether the fluid can be swum in.
         *
         * @param canSwim if the fluid can be swum in
         * @return the property holder instance
         */
        public Properties canSwim(boolean canSwim) {
            this.canSwim = canSwim;
            return this;
        }

        /**
         * Sets whether the fluid can drown something.
         *
         * @param canDrown if the fluid can drown something
         * @return the property holder instance
         */
        public Properties canDrown(boolean canDrown) {
            this.canDrown = canDrown;
            return this;
        }

        /**
         * Sets how much the fluid should scale the damage done when hitting
         * the ground per tick.
         *
         * @param fallDistanceModifier a scalar to multiply to the fall damage
         * @return the property holder instance
         */
        public Properties fallDistanceModifier(float fallDistanceModifier) {
            this.fallDistanceModifier = fallDistanceModifier;
            return this;
        }

        /**
         * Sets whether the fluid can extinguish.
         *
         * @param canExtinguish if the fluid can extinguish
         * @return the property holder instance
         */
        public Properties canExtinguish(boolean canExtinguish) {
            this.canExtinguish = canExtinguish;
            return this;
        }

        /**
         * Sets whether the fluid can create a source.
         *
         * @param canConvertToSource if the fluid can create a source
         * @return the property holder instance
         */
        public Properties canConvertToSource(boolean canConvertToSource) {
            this.canConvertToSource = canConvertToSource;
            return this;
        }

        /**
         * Sets whether the fluid supports boating.
         *
         * @param supportsBoating if the fluid supports boating
         * @return the property holder instance
         */
        public Properties supportsBoating(boolean supportsBoating) {
            this.supportsBoating = supportsBoating;
            return this;
        }

        /**
         * Sets the path type of this fluid.
         *
         * @param pathType the path type of this fluid
         * @return the property holder instance
         */
        public Properties pathType(@Nullable PathType pathType) {
            this.pathType = pathType;
            return this;
        }

        /**
         * Sets the path type of the adjacent fluid. Path types with a negative
         * malus are not traversable. Pathfinding will favor paths consisting of
         * a lower malus.
         *
         * @param adjacentPathType the path type of this fluid
         * @return the property holder instance
         */
        public Properties adjacentPathType(@Nullable PathType adjacentPathType) {
            this.adjacentPathType = adjacentPathType;
            return this;
        }

        /**
         * Sets a sound to play when a certain action is performed.
         *
         * @param action the action being performed
         * @param sound the sound to play when performing the action
         * @return the property holder instance
         */
        public Properties sound(SoundAction action, SoundEvent sound) {
            this.sounds.put(action, sound);
            return this;
        }

        /**
         * Sets whether the fluid can hydrate.
         *
         * <p>Hydration is an arbitrary word which depends on the implementation.
         *
         * @param canHydrate if the fluid can hydrate
         * @return the property holder instance
         */
        public Properties canHydrate(boolean canHydrate) {
            this.canHydrate = canHydrate;
            return this;
        }

        /**
         * Sets the light level emitted by the fluid.
         *
         * @param lightLevel the light level emitted by the fluid
         * @return the property holder instance
         * @throws IllegalArgumentException if light level is not between [0,15]
         */
        public Properties lightLevel(int lightLevel) {
            if (lightLevel < 0 || lightLevel > 15)
                throw new IllegalArgumentException("The light level should be between [0,15].");
            this.lightLevel = lightLevel;
            return this;
        }

        /**
         * Sets the density of the fluid.
         *
         * @param density the density of the fluid
         * @return the property holder instance
         */
        public Properties density(int density) {
            this.density = density;
            return this;
        }

        /**
         * Sets the temperature of the fluid.
         *
         * @param temperature the temperature of the fluid
         * @return the property holder instance
         */
        public Properties temperature(int temperature) {
            this.temperature = temperature;
            return this;
        }

        /**
         * Sets the viscosity, or thickness, of the fluid.
         *
         * @param viscosity the viscosity of the fluid
         * @return the property holder instance
         * @throws IllegalArgumentException if viscosity is negative
         */
        public Properties viscosity(int viscosity) {
            if (viscosity < 0)
                throw new IllegalArgumentException("The viscosity should never be negative.");
            this.viscosity = viscosity;
            return this;
        }

        /**
         * Sets the rarity of the fluid.
         *
         * @param rarity the rarity of the fluid
         * @return the property holder instance
         */
        public Properties rarity(Rarity rarity) {
            this.rarity = rarity;
            return this;
        }
    }
}
