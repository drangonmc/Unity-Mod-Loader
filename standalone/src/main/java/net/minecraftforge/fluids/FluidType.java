package net.minecraftforge.fluids;
import net.minecraft.world.entity.Entity;
public class FluidType {
    private final boolean swimmable;
    private Object renderProperties;
    public FluidType(Properties properties){
        swimmable=properties.swimmable;
        if(net.minecraftforge.fml.loading.FMLEnvironment.dist.isClient())
            initializeClient(value->renderProperties=java.util.Objects.requireNonNull(value));
    }
    public Object getRenderPropertiesInternal(){return renderProperties;}
    public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions> register){}
    private static final java.util.Map<net.minecraft.world.level.material.Fluid,FluidType> vanilla=new java.util.IdentityHashMap<>();
    public static synchronized FluidType of(net.minecraft.world.level.material.Fluid input){
        var source=input instanceof net.minecraft.world.level.material.FlowingFluid f?f.getSource():input;
        return vanilla.computeIfAbsent(source,key->new FluidType(Properties.create()){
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
    public boolean canSwim(Entity entity){return swimmable;}
    public static final class Properties {
        private boolean swimmable=true;
        public static Properties create(){return new Properties();}
        public Properties canSwim(boolean value){swimmable=value;return this;}
    }
}
