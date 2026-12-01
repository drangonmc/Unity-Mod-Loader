package qa.unity45;

import com.mojang.datafixers.util.Either;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.*;
import net.fabricmc.fabric.api.client.rendering.v1.ClientTooltipComponentCallback;

public final class TooltipContract {
    public record NeoImage() implements TooltipComponent {}
    public record FabricImage() implements TooltipComponent {}
    private static String mode="";
    private static int gather,pre,texture,neoDraw,fabricDraw;
    private static final class Picture implements ClientTooltipComponent {
        private final boolean fabric;
        Picture(boolean fabric){this.fabric=fabric;}
        public int getHeight(Font f){return 4;}
        public int getWidth(Font f){return 9;}
        @Override public void extractImage(Font f,int x,int y,int width,int height,GuiGraphicsExtractor g){
            g.fill(x,y,x+8,y+3,fabric?0xff00aaff:0xffff9900);
            if(fabric)fabricDraw++;else neoDraw++;
        }
    }
    public static void install(IEventBus mod,IEventBus game){
        net.fabricmc.fabric.api.client.rendering.v1.BlockTintsFactory factory=(state,level,pos,out)->out.add(0xff123456);
        net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry.register(factory,net.minecraft.world.level.block.Blocks.STRUCTURE_VOID);
        mod.addListener(RegisterClientTooltipComponentFactoriesEvent.class,e->e.register(NeoImage.class,x->new Picture(false)));
        ClientTooltipComponentCallback.EVENT.register(component->component instanceof FabricImage?new Picture(true):null);
        game.addListener(ScreenEvent.Render.Pre.class,e->{
            if(!mode.isEmpty())e.getGuiGraphics().setTooltipForNextFrame(Minecraft.getInstance().font,new ItemStack(Items.ECHO_SHARD),57,39);
        });
        game.addListener(RenderTooltipEvent.GatherComponents.class,e->{
            if(mode.isEmpty() || !e.getItemStack().is(Items.ECHO_SHARD))return;
            gather++;
            if(mode.equals("cancelGather")){e.setCanceled(true);return;}
            e.getTooltipElements().add(Either.right(new NeoImage()));
            e.getTooltipElements().add(Either.right(new FabricImage()));
            e.setMaxWidth(100);
        });
        game.addListener(RenderTooltipEvent.Pre.class,e->{
            if(mode.isEmpty() || !e.getItemStack().is(Items.ECHO_SHARD))return;
            pre++;e.setX(57);e.setY(39);if(mode.equals("cancelPre"))e.setCanceled(true);
        });
        game.addListener(RenderTooltipEvent.Texture.class,e->{
            if(!mode.isEmpty() && e.getItemStack().is(Items.ECHO_SHARD))texture++;
        });
    }
    public static void start(String which){
        var state=net.minecraft.world.level.block.Blocks.STRUCTURE_VOID.defaultBlockState();
        var factory=net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry.getFactory(state);
        var colors=new it.unimi.dsi.fastutil.ints.IntArrayList();
        factory.collect(state,net.minecraft.client.renderer.block.BlockAndTintGetter.EMPTY,net.minecraft.core.BlockPos.ZERO,colors);
        if(colors.size()!=1||colors.getInt(0)!=0xff123456)throw new AssertionError("Missing Fabric block tint factory");
        gather=pre=texture=neoDraw=fabricDraw=0;mode=which;}
    public static int[] stop(){mode="";return new int[]{gather,pre,texture,neoDraw,fabricDraw};}
}

