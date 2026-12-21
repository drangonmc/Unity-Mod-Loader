package qa.unity51;

import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

@net.neoforged.fml.common.Mod("unity53jei")
public class NeoObserver {
    private static void once(String value) {if(recorded.add(value))System.out.println("PURITY EXT "+value);}
    public NeoObserver(net.neoforged.bus.api.IEventBus modBus) {
        modBus.addListener(net.neoforged.neoforge.client.event.RegisterRangeSelectItemModelPropertyEvent.class,event->{
            var id=net.minecraft.resources.Identifier.parse("witness:range_sample");
            var extension=com.mojang.serialization.MapCodec.unit(new net.minecraft.client.renderer.item.properties.numeric.Damage(false));
            event.register(id,extension);
            var json=new com.google.gson.JsonObject();json.addProperty("property",id.toString());
            var decoded=net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperties.MAP_CODEC.codec().parse(com.mojang.serialization.JsonOps.INSTANCE,json).getOrThrow();
            if(!(decoded instanceof net.minecraft.client.renderer.item.properties.numeric.Damage))throw new AssertionError("range model property did not decode");
            once("range-property-codec");
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ComputeFovModifierEvent.class,event->{if(checkFov)event.setNewFovModifier(.625f);});
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientTickEvent.Post.class,event->{
            var p=net.minecraft.client.Minecraft.getInstance().player;
            if(p==null || recorded.contains("fov-return"))return;
            checkFov=true;
            try{if(p.getFieldOfViewModifier(false,1.0f)!=.625f)throw new AssertionError("FOV result");once("fov-return");}
            finally{checkFov=false;}
        });
        modBus.addListener(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent.class,e->{
            e.registerItem(new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions(){
                public net.minecraft.client.gui.Font getFont(net.minecraft.world.item.ItemStack stack,FontContext ctx){
                    if(ctx==FontContext.SELECTED_ITEM_NAME)once("selected-item-font");return null;}
            },net.minecraft.world.item.Items.DIAMOND);
            e.registerMobEffect(new net.neoforged.neoforge.client.extensions.common.IClientMobEffectExtensions(){
                public boolean isVisibleInGui(net.minecraft.world.effect.MobEffectInstance effect){once("effect-hud");return false;}
            },net.minecraft.world.effect.MobEffects.SPEED.value());
            e.registerFluidType(new net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions(){
                public void renderOverlay(net.minecraft.client.Minecraft mc,com.mojang.blaze3d.vertex.PoseStack pose,net.minecraft.client.renderer.SubmitNodeCollector collector){once("eye-fluid");}
            },waterType());
        });

        NeoForge.EVENT_BUS.addListener(ScreenEvent.Render.Pre.class,event->{
            active=event.getScreen();count=0;
        });
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Render.Foreground.class,event->{
            var screen=event.getScreen();
            if(screen==active)count++;
            String name=screen.getClass().getName();
            if(recorded.add(name))System.out.println("UNITY FOREGROUND "+name);
        });
        NeoForge.EVENT_BUS.addListener(ScreenEvent.Render.Post.class,event->{
            var screen=event.getScreen();
            if(screen==active && (screen instanceof net.minecraft.client.gui.screens.inventory.CraftingScreen ||
                    screen.getClass().getName().equals("mezz.jei.gui.recipes.RecipesGui"))){
                if(count!=1)throw new AssertionError("Expected one foreground per completed frame, observed "+count+" for "+screen.getClass());
                int frames=observed.merge(screen.getClass(),1,Integer::sum);
                if(frames==3)System.out.println("PURITY FRAME "+screen.getClass().getName()+" completed=3 foreground=3");
            }
            active=null;
        });
    }
    private static net.minecraft.client.gui.screens.Screen active;
    private static int count;
    private static boolean checkFov;
    private static final java.util.Map<Class<?>,Integer> observed=new java.util.HashMap<>();
    private static net.neoforged.neoforge.fluids.FluidType waterType() {
        try {
            // Compile the observer against vanilla declarations and select the NeoForge return descriptor.
            return (net.neoforged.neoforge.fluids.FluidType)java.lang.invoke.MethodHandles.publicLookup().findVirtual(
                net.minecraft.world.level.material.Fluid.class,"getFluidType",java.lang.invoke.MethodType.methodType(net.neoforged.neoforge.fluids.FluidType.class)).invoke(net.minecraft.world.level.material.Fluids.LAVA);
        } catch(Throwable failure){throw new AssertionError(failure);}
    }
    private static final java.util.Set<String> recorded=new java.util.HashSet<>();
}
