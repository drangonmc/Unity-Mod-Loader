package net.neoforged.neoforge.fluids;

import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.core.registries.BuiltInRegistries;
import java.util.*;

public class FluidType {
    public static final int BUCKET_VOLUME=1000;
    private static final Map<Fluid,FluidType> types=new IdentityHashMap<>();
    private final Fluid fluid;
    private FluidType(Fluid fluid){this.fluid=fluid;}
    public static synchronized FluidType of(Fluid liquid) {
        Fluid source=liquid instanceof net.minecraft.world.level.material.FlowingFluid f?f.getSource():liquid;
        return types.computeIfAbsent(source,FluidType::new);
    }
    public int getViscosity(){return fluid==Fluids.EMPTY?0:fluid==Fluids.LAVA?6000:1000;}
    public int getViscosity(FluidStack stack){return getViscosity();}
    public int getViscosity(net.minecraft.world.level.material.FluidState state,net.minecraft.world.level.BlockAndLightGetter level,net.minecraft.core.BlockPos pos){return getViscosity();}
    public boolean isLighterThanAir(){return false;}
    public String getDescriptionId(){return BuiltInRegistries.FLUID.getKey(fluid).toLanguageKey("block");}
    public String getDescriptionId(FluidStack stack){return getDescriptionId();}
    public Component getDescription(FluidStack stack){return Component.translatable(getDescriptionId(stack));}
}
