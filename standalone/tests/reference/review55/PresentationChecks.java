package qa.target54;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.client.renderer.item.properties.select.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.SkullBlock;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.*;

public class PresentationChecks {
    static final Identifier KEY=Identifier.parse("nativeevents:select_probe");
    static final Map<String,Font> fonts=new HashMap<>();
    static final Set<String> results=new HashSet<>();
    static boolean checked, opened;
    static final SkullBlock.Type HEAD=()->"witness_skull";
    static void mark(String text){if(results.add(text))System.out.println("U55 "+text);}
    static Font font(String key){
        return fonts.computeIfAbsent(key,k->{
            try {
                var field=Font.class.getDeclaredField("provider");field.setAccessible(true);
                return new Font((Font.Provider)field.get(Minecraft.getInstance().font)){
                    public int width(String v){mark(k);return super.width(v);}
                    public int width(FormattedText v){mark(k);return super.width(v);}
                    public int width(FormattedCharSequence v){mark(k);return super.width(v);}
                };
            }catch(ReflectiveOperationException e){throw new IllegalStateException(e);}
        });
    }
    static boolean done(){return results.containsAll(List.of("FONT NEO ITEM_COUNT","FONT NEO TOOLTIP","FONT FORGE ITEM_COUNT","FONT FORGE TOOLTIP"));}
    public static void install(IEventBus mod){
        var game=NeoForge.EVENT_BUS;
        mod.addListener(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent.class,e->
            e.registerItem(new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions(){
                public Font getFont(ItemStack stack,FontContext ctx){return font("FONT NEO "+ctx);}
            },Items.DIAMOND));
        mod.addListener(RegisterSelectItemModelPropertyEvent.class,e->{
            var fresh=SelectItemModelProperty.Type.create(com.mojang.serialization.MapCodec.unit(new DisplayContext()),ItemDisplayContext.CODEC);
            e.register(KEY,fresh);
            if(SelectItemModelProperties.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,new com.google.gson.JsonPrimitive(KEY.toString())).getOrThrow()!=fresh)
                throw new AssertionError("select property decode");
            mark("SELECT MODEL");
        });
        mod.addListener(net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent.class,e->{
            try{
                var textures=(java.util.Map<?,?>)e.getAtlas().getClass().getMethod("getTextures").invoke(e.getAtlas());
                if(textures.isEmpty())throw new AssertionError("atlas sprite map is empty");
                try{textures.clear();throw new AssertionError("atlas map is mutable");}catch(UnsupportedOperationException expected){}
                mark("ATLAS READY");
            }catch(ReflectiveOperationException error){throw new AssertionError(error);}
        });
        mod.addListener(RegisterBlockModelsEvent.class,e->{
            try{
                Object builder=e.getBuilder();
                var build=builder.getClass().getMethod("build");
                var models=(Map<?,?>)build.invoke(builder);
                var template=(net.minecraft.client.renderer.block.model.BlockModel.Unbaked)models.values().iterator().next();
                var block=BuiltInRegistries.BLOCK.getValue(CommonChecks.ID);
                e.getClass().getMethod("register",net.minecraft.client.renderer.block.model.BlockModel.Unbaked.class,net.minecraft.world.level.block.Block.class).invoke(e,template,block);
                Object rendered=((Map<?,?>)build.invoke(builder)).get(block.defaultBlockState());
                if(!(rendered instanceof net.minecraft.client.renderer.block.model.CompositeBlockModel.Unbaked composite)
                        || composite.custom()!=template)throw new AssertionError("custom model missing from vanilla composite");
                mark("BLOCK MODEL EVENT");
            }catch(ReflectiveOperationException failure){throw new IllegalStateException(failure);}
        });
        mod.addListener(net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent.class,e->{
            if(e.getParameters()==null || e.getParameters().holders()==null || e.getFlags()!=e.getParameters().enabledFeatures() || e.hasPermissions()!=e.getParameters().hasPermissions())throw new AssertionError("creative parameters");
            mark("CREATIVE PARAMETERS");
        });
        mod.addListener(EntityRenderersEvent.CreateSkullModels.class,e->e.registerSkullModel(HEAD,ModelLayers.SKELETON_SKULL,Identifier.parse("minecraft:textures/entity/skeleton/skeleton.png")));
        mod.addListener(RegisterEntitySpectatorShadersEvent.class,e->e.register(EntityTypes.PIG,Identifier.withDefaultNamespace("creeper")));
        game.addListener(net.neoforged.neoforge.client.event.lifecycle.ClientStartedEvent.class,e->mark("CLIENT STARTED"));
        game.addListener(MovementInputUpdateEvent.class,e->{if(e.getInput()!=Minecraft.getInstance().player.input)throw new AssertionError("input");mark("MOVEMENT INPUT");});
        game.addListener(ClientPlayerNetworkEvent.Clone.class,e->{if(e.getOldPlayer()==e.getNewPlayer() || e.getNewPlayer()==null)throw new AssertionError("clone");mark("CLONE");});
        game.addListener(ClientTickEvent.Post.class,e->{
            var mc=Minecraft.getInstance();if(mc.player==null||mc.level==null || !ClientMod.seen.contains("RELOAD COMPLETE"))return;
            if(!checked){
                var pig=new net.minecraft.world.entity.animal.pig.Pig(EntityTypes.PIG,mc.level);
                mc.gameRenderer.checkEntityPostEffect(pig);
                if(!Identifier.withDefaultNamespace("creeper").equals(mc.gameRenderer.currentPostEffect()))throw new AssertionError("spectator shader");
                mc.gameRenderer.checkEntityPostEffect(mc.player);
                if(SkullBlockRenderer.createModel(mc.getEntityModels(),HEAD)==null)throw new AssertionError("skull model");
                net.minecraft.world.item.CreativeModeTabs.tryRebuildTabContents(mc.level.enabledFeatures(),true,mc.level.registryAccess());
                checked=true;mark("SHADER AND SKULL");
            }
            if(!opened && mc.gui.screen()==null){opened=true;mc.gui.setScreen(new InventoryScreen(mc.player));}
            if(done() && mc.gui.screen() instanceof InventoryScreen){mc.player.closeContainer();mc.gui.setScreen(null);mark("FONT FRAMES COMPLETE");}
        });
        game.addListener(ScreenEvent.Render.Foreground.class,e->{
            if(!(e.getScreen() instanceof InventoryScreen)||done())return;
            boolean neo=!results.contains("FONT NEO TOOLTIP")||!results.contains("FONT NEO ITEM_COUNT");
            var item=neo?Items.DIAMOND:BuiltInRegistries.ITEM.getValue(CommonChecks.ID);
            var stack=new ItemStack(item,9);var gui=e.getGuiGraphics();var vanilla=Minecraft.getInstance().font;
            gui.itemDecorations(vanilla,stack,16,16);
            gui.setTooltipForNextFrame(vanilla,stack,44,44);
        });
    }
}
