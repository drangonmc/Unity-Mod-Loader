package qa.resources.fluid;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.*;
import net.minecraft.resources.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.material.*;
import net.minecraftforge.fluids.FluidType;

@net.minecraftforge.fml.common.Mod("fluidwitness")
public class FluidWitness {
    static final Identifier ID=Identifier.parse("fluidwitness:sample");
    static final Source SOURCE=new Source();
    public FluidWitness(){
        Registry.register(BuiltInRegistries.FLUID,ID,SOURCE);
        Registry.register(BuiltInRegistries.BLOCK,ID,new Pool(BlockBehaviour.Properties.of().noCollision().setId(ResourceKey.create(Registries.BLOCK,ID))));
    }
    public static final class Source extends WaterFluid.Source {
        private FluidType type;
        public FluidType getFluidType(){if(type==null)type=new Visual();return type;}
    }
    static final class Visual extends FluidType {
        Visual(){super(Properties.create());}
        public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions> register){
            register.accept(new ClientVisual());
        }
    }
    static final class ClientVisual implements net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions {
        private boolean first=true;
        public Identifier getRenderOverlayTexture(net.minecraft.client.Minecraft mc){return Identifier.withDefaultNamespace("textures/misc/underwater.png");}
        public void renderOverlay(net.minecraft.client.Minecraft mc,com.mojang.blaze3d.vertex.PoseStack pose,net.minecraft.client.renderer.SubmitNodeCollector collector){
            if(first){first=false;System.out.println("RESOURCE FORGE overlay");}
            net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions.super.renderOverlay(mc,pose,collector);
        }
    }
    static final class Pool extends Block {
        Pool(BlockBehaviour.Properties properties){super(properties);}
        protected FluidState getFluidState(BlockState ignored){return SOURCE.defaultFluidState();}
    }
}
