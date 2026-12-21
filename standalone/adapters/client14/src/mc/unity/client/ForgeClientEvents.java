package mc.unity.client;
import java.util.*;
import mc.unity.adapter.neoforge.NeoBus;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.resources.model.*;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.network.chat.*;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;

public final class ForgeClientEvents {
    private static final Map<Object,ModelBakery> bakeries=new com.google.common.collect.MapMaker().weakKeys().makeMap();
    public static void blockColors(net.minecraft.client.color.block.BlockColors colors){
        var bus=net.minecraftforge.client.event.RegisterColorHandlersEvent.Block.BUS;
        if(bus.hasListeners())bus.post(new net.minecraftforge.client.event.RegisterColorHandlersEvent.Block(colors));
        net.minecraftforge.client.ColorResolverManager.init();
        mc.unity.runtime.Platforms.clientModEvent(new net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.BlockTintSources(colors));
    }
    public static void itemColors(net.minecraft.util.ExtraCodecs.LateBoundIdMapper<net.minecraft.resources.Identifier,com.mojang.serialization.MapCodec<? extends net.minecraft.client.color.item.ItemTintSource>> codecs){
        mc.unity.runtime.Platforms.clientModEvent(new net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.ItemTintSources(codecs));
    }
    public static boolean wheel(net.minecraft.client.MouseHandler handler,double x,double y,org.joml.Vector2ic accumulated){
        var type=net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent.class;
        if(!mc.unity.adapter.neoforge.NeoBus.clientEvent(type) && !mc.unity.adapter.neoforge.NeoBus.clientEvent(net.neoforged.neoforge.client.event.InputEvent.class))return false;
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent(x,y,accumulated,handler.isLeftPressed(),handler.isMiddlePressed(),handler.isRightPressed(),handler.xpos(),handler.ypos())).isCanceled();
    }
    public static void renderTick(boolean start){
        var timer=Minecraft.getInstance().getDeltaTracker();
        var kind=start?net.neoforged.neoforge.client.event.RenderFrameEvent.Pre.class:net.neoforged.neoforge.client.event.RenderFrameEvent.Post.class;
        if(mc.unity.adapter.neoforge.NeoBus.clientEvent(kind)||mc.unity.adapter.neoforge.NeoBus.clientEvent(net.neoforged.neoforge.client.event.RenderFrameEvent.class))
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(start?new net.neoforged.neoforge.client.event.RenderFrameEvent.Pre(timer):new net.neoforged.neoforge.client.event.RenderFrameEvent.Post(timer));
        if(start){var bus=TickEvent.RenderTickEvent.Pre.BUS;if(bus.hasListeners())bus.post(new TickEvent.RenderTickEvent.Pre(timer));}
        else {var bus=TickEvent.RenderTickEvent.Post.BUS;if(bus.hasListeners())bus.post(new TickEvent.RenderTickEvent.Post(timer));}
    }
    public static void texture(TextureAtlas atlas){var bus=TextureStitchEvent.Post.BUS;if(bus.hasListeners())bus.post(new TextureStitchEvent.Post(atlas));}
    public static CompletableFuture<?> remember(CompletableFuture<?> future,ModelBakery bakery){
        // A language provider may supply its own event bus. Keep the pair for every reload.
        return future.thenApply(prepared->{bakeries.put(prepared,bakery);return prepared;});
    }
    public static void baked(ModelManager manager,Object prepared,ModelBakery.BakingResult result){
        var bakery=bakeries.remove(prepared);
        if(bakery==null)return;
        if(ModelEvent.BakingCompleted.BUS.hasListeners())ModelEvent.BakingCompleted.BUS.post(new ModelEvent.BakingCompleted(manager,bakery));
        mc.unity.runtime.Platforms.clientModEvent(new net.neoforged.neoforge.client.event.ModelEvent.BakingCompleted(manager,result,bakery));
    }
    public static String outgoing(String text){
        var bus=ClientChatEvent.BUS;boolean cancelled=false;
        if(bus.hasListeners()){var event=new ClientChatEvent(text);cancelled=bus.post(event);text=event.getMessage();}
        if(mc.unity.adapter.neoforge.NeoBus.clientEvent(net.neoforged.neoforge.client.event.ClientChatEvent.class)){
            var event=new net.neoforged.neoforge.client.event.ClientChatEvent(text);event.setCanceled(cancelled);
            return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled()?null:event.getMessage();
        }
        return cancelled?null:text;
    }
    public static Component received(Component text,ChatType.Bound bound,PlayerChatMessage signed){
        var base=ClientChatReceivedEvent.BUS;
        var players=ClientChatReceivedEvent.Player.BUS;
        boolean cancelled=false;
        if(base.hasListeners() || signed!=null && players.hasListeners()){
            ClientChatReceivedEvent event=signed==null?new ClientChatReceivedEvent(bound,text,net.minecraft.util.Util.NIL_UUID):
                new ClientChatReceivedEvent.Player(bound,text,signed,signed.sender());
            cancelled=signed==null?base.post(event):players.post(event);text=event.getMessage();
        }
        var cls=signed==null?net.neoforged.neoforge.client.event.ClientChatReceivedEvent.class:net.neoforged.neoforge.client.event.ClientChatReceivedEvent.Player.class;
        if(!mc.unity.adapter.neoforge.NeoBus.clientEvent(cls) && !mc.unity.adapter.neoforge.NeoBus.clientEvent(net.neoforged.neoforge.client.event.ClientChatReceivedEvent.class))return cancelled?null:text;
        net.neoforged.neoforge.client.event.ClientChatReceivedEvent event=signed==null?
            new net.neoforged.neoforge.client.event.ClientChatReceivedEvent(bound,text,net.minecraft.util.Util.NIL_UUID):
            new net.neoforged.neoforge.client.event.ClientChatReceivedEvent.Player(bound,text,signed,signed.sender());
        event.setCanceled(cancelled);net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);return event.isCanceled()?null:event.getMessage();
    }
    public static Component systemText(Component text,boolean overlay) {
        var type=net.neoforged.neoforge.client.event.ClientChatReceivedEvent.System.class;
        if(!mc.unity.adapter.neoforge.NeoBus.clientEvent(type) && !mc.unity.adapter.neoforge.NeoBus.clientEvent(net.neoforged.neoforge.client.event.ClientChatReceivedEvent.class))return text;
        var event=new net.neoforged.neoforge.client.event.ClientChatReceivedEvent.System(text,overlay);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);return event.isCanceled()?null:event.getMessage();
    }
    public static long boss(GuiGraphicsExtractor graphics,LerpingBossEvent boss,int x,int y,int increment){
        var bus=CustomizeGuiOverlayEvent.BossEventProgress.BUS;
        var type=net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent.BossEventProgress.class;
        boolean neo=mc.unity.adapter.neoforge.NeoBus.clientEvent(type)||mc.unity.adapter.neoforge.NeoBus.clientEvent(net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent.class);
        boolean cancelled=false;
        if(bus.hasListeners()||neo){
            var game=Minecraft.getInstance();
            if(bus.hasListeners()){
                var event=new CustomizeGuiOverlayEvent.BossEventProgress(game.getWindow(),graphics,game.getDeltaTracker().getGameTimeDeltaTicks(),boss,x,y,increment);
                cancelled=bus.post(event);increment=cancelled?0:event.getIncrement();
            }
            if(neo){
                var event=new net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent.BossEventProgress(game.getWindow(),graphics,game.getDeltaTracker(),boss,x,y,increment);
                event.setCanceled(cancelled);cancelled=net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event).isCanceled();increment=event.getIncrement();
            }
        }
        return Integer.toUnsignedLong(increment)|(cancelled?Long.MIN_VALUE:0);
    }
    public static void chatOverlay(net.minecraft.client.gui.components.ChatComponent chat,GuiGraphicsExtractor gui,net.minecraft.client.gui.Font font,int ticks,int x,int y,
            net.minecraft.client.gui.components.ChatComponent.DisplayMode mode,boolean focused,net.minecraft.client.DeltaTracker delta){
        var forge=CustomizeGuiOverlayEvent.Chat.BUS;
        boolean neo=NeoBus.clientEvent(net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent.Chat.class)
                || NeoBus.clientEvent(net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent.class);
        if(!forge.hasListeners() && !neo){
            chat.extractRenderState(gui,font,ticks,x,y,mode,focused);
            return;
        }
        int bottom=gui.guiHeight()-40;
        var window=Minecraft.getInstance().getWindow();
        int left=0, top=bottom;
        if(forge.hasListeners()){
            var event=new CustomizeGuiOverlayEvent.Chat(window,gui,delta.getGameTimeDeltaTicks(),left,top);
            forge.post(event);
            left=event.getPosX();
            top=event.getPosY();
        }
        if(neo){
            var event=net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                new net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent.Chat(window,gui,delta,left,top));
            left=event.getPosX();
            top=event.getPosY();
        }
        gui.pose().pushMatrix();
        try{
            gui.pose().translate(left,top-bottom);
            chat.extractRenderState(gui,font,ticks,x,y,mode,focused);
        }finally{gui.pose().popMatrix();}
    }
    public static void stopping(Minecraft client) {
        if(mc.unity.adapter.neoforge.NeoBus.clientEvent(net.neoforged.neoforge.client.event.lifecycle.ClientStoppingEvent.class))
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.lifecycle.ClientStoppingEvent(client));
    }
    public static boolean skipHand(net.minecraft.world.InteractionHand hand,com.mojang.blaze3d.vertex.PoseStack pose,
            net.minecraft.client.renderer.SubmitNodeCollector collector,int light,float partial,float pitch,float swing,float equip,
            net.minecraft.world.item.ItemStack stack){
        var bus=net.minecraftforge.client.event.RenderHandEvent.BUS;
        return bus.hasListeners() && bus.post(new net.minecraftforge.client.event.RenderHandEvent(hand,pose,collector,light,partial,pitch,swing,equip,stack));
    }
    public static void clear(){
        ((mc.unity.adapter.forge.CancelBus<?>)net.minecraftforge.client.event.RenderHandEvent.BUS).clear();
        bakeries.clear();
        ((mc.unity.adapter.forge.CommandBus<?>)net.minecraftforge.client.event.InputEvent.MouseButton.Post.BUS).clear();
        for(var bus:List.of(net.minecraftforge.client.event.InputEvent.MouseScrollingEvent.BUS,
                net.minecraftforge.client.event.ScreenEvent.KeyReleased.Pre.BUS,net.minecraftforge.client.event.ScreenEvent.KeyReleased.Post.BUS))
            ((mc.unity.adapter.forge.CancelBus<?>)bus).clearFamily();
        for(var bus:List.of(TickEvent.RenderTickEvent.Pre.BUS,TickEvent.RenderTickEvent.Post.BUS,TextureStitchEvent.Post.BUS,ModelEvent.ModifyBakingResult.BUS,ModelEvent.BakingCompleted.BUS,CustomizeGuiOverlayEvent.Chat.BUS))
            ((mc.unity.adapter.forge.CommandBus<?>)bus).clear();
        for(var bus:List.of(ClientChatEvent.BUS,ClientChatReceivedEvent.BUS,CustomizeGuiOverlayEvent.BossEventProgress.BUS))
            ((mc.unity.adapter.forge.CancelBus<?>)bus).clearFamily();
        for(var bus:List.of(net.minecraftforge.client.event.ScreenEvent.MouseButtonPressed.Pre.BUS,net.minecraftforge.client.event.ScreenEvent.MouseButtonReleased.Pre.BUS))((mc.unity.adapter.forge.CancelBus<?>)bus).clearFamily();
        for(var bus:List.of(net.minecraftforge.client.event.ScreenEvent.MouseButtonPressed.Post.BUS,net.minecraftforge.client.event.ScreenEvent.MouseButtonReleased.Post.BUS))((mc.unity.adapter.forge.CommandBus<?>)bus).clear();
        for(var bus:List.of(net.minecraftforge.client.event.ScreenEvent.KeyPressed.Pre.BUS,net.minecraftforge.client.event.ScreenEvent.KeyPressed.Post.BUS,net.minecraftforge.client.event.ScreenEvent.MouseDragged.Pre.BUS,net.minecraftforge.client.event.ScreenEvent.MouseScrolled.Pre.BUS))
            ((mc.unity.adapter.forge.CancelBus<?>)bus).clearFamily();
        for(var bus:List.of(net.minecraftforge.client.event.ScreenEvent.Closing.BUS,net.minecraftforge.client.event.ScreenEvent.MouseDragged.Post.BUS,net.minecraftforge.client.event.ScreenEvent.MouseScrolled.Post.BUS))
            ((mc.unity.adapter.forge.CommandBus<?>)bus).clear();
        TooltipBridge.clear();
        net.minecraftforge.client.ColorResolverManager.clear();
        ((mc.unity.adapter.forge.CommandBus<?>)net.minecraftforge.client.event.RegisterColorHandlersEvent.Block.BUS).clear();
        ((mc.unity.adapter.forge.CommandBus<?>)net.minecraftforge.client.event.RegisterColorHandlersEvent.ColorResolvers.BUS).clear();
        for(var bus:List.of(net.minecraftforge.client.event.MovementInputUpdateEvent.BUS,
                net.minecraftforge.client.event.ContainerScreenEvent.Render.Background.BUS,
                net.minecraftforge.client.event.ContainerScreenEvent.Render.Foreground.BUS,
                net.minecraftforge.client.event.RenderTooltipEvent.BUS))
            ((mc.unity.adapter.forge.CommandBus<?>)bus).clear();
        ((mc.unity.adapter.forge.CancelBus<?>)net.minecraftforge.client.event.RenderTooltipEvent.Pre.BUS).clearFamily();
        ((mc.unity.adapter.forge.CancelBus<?>)net.minecraftforge.client.event.RenderTooltipEvent.GatherComponents.BUS).clearFamily();
        
    }
}
