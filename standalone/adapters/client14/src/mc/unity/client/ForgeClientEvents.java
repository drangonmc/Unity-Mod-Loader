package mc.unity.client;
import java.util.*;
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
    private static final Map<Object,ModelBakery> bakeries=Collections.synchronizedMap(new IdentityHashMap<>());
    public static void blockColors(net.minecraft.client.color.block.BlockColors colors){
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
        if(start){var bus=TickEvent.RenderTickEvent.Pre.BUS;if(bus.hasListeners())bus.post(new TickEvent.RenderTickEvent.Pre(timer));}
        else {var bus=TickEvent.RenderTickEvent.Post.BUS;if(bus.hasListeners())bus.post(new TickEvent.RenderTickEvent.Post(timer));}
    }
    public static void texture(TextureAtlas atlas){var bus=TextureStitchEvent.Post.BUS;if(bus.hasListeners())bus.post(new TextureStitchEvent.Post(atlas));}
    public static CompletableFuture<?> remember(CompletableFuture<?> future,ModelBakery bakery){
        if(!ModelEvent.BakingCompleted.BUS.hasListeners())return future;
        return future.thenApply(prepared->{bakeries.put(prepared,bakery);return prepared;});
    }
    public static void baked(ModelManager manager,Object prepared){
        var bakery=bakeries.remove(prepared);
        if(bakery!=null)ModelEvent.BakingCompleted.BUS.post(new ModelEvent.BakingCompleted(manager,bakery));
    }
    public static String outgoing(String text){
        var bus=ClientChatEvent.BUS;if(!bus.hasListeners())return text;
        var event=new ClientChatEvent(text);return bus.post(event)?null:event.getMessage();
    }
    public static Component received(Component text,ChatType.Bound bound,PlayerChatMessage signed){
        var base=ClientChatReceivedEvent.BUS;
        var players=ClientChatReceivedEvent.Player.BUS;
        if(!base.hasListeners() && (signed==null||!players.hasListeners()))return text;
        ClientChatReceivedEvent event=signed==null?new ClientChatReceivedEvent(bound,text,net.minecraft.util.Util.NIL_UUID):
            new ClientChatReceivedEvent.Player(bound,text,signed,signed.sender());
        boolean cancelled=signed==null?base.post(event):players.post(event);
        return cancelled?null:event.getMessage();
    }
    public static int boss(GuiGraphicsExtractor graphics,LerpingBossEvent boss,int x,int y,int increment){
        var bus=CustomizeGuiOverlayEvent.BossEventProgress.BUS;if(!bus.hasListeners())return increment;
        var mc=Minecraft.getInstance();
        var event=new CustomizeGuiOverlayEvent.BossEventProgress(mc.getWindow(),graphics,mc.getDeltaTracker().getGameTimeDeltaTicks(),boss,x,y,increment);
        return bus.post(event)?Integer.MIN_VALUE:event.getIncrement();
    }
    public static void clear(){
        bakeries.clear();
        for(var bus:List.of(TickEvent.RenderTickEvent.Pre.BUS,TickEvent.RenderTickEvent.Post.BUS,TextureStitchEvent.Post.BUS,ModelEvent.BakingCompleted.BUS))
            ((mc.unity.adapter.forge.CommandBus<?>)bus).clear();
        for(var bus:List.of(ClientChatEvent.BUS,ClientChatReceivedEvent.BUS,CustomizeGuiOverlayEvent.BossEventProgress.BUS))
            ((mc.unity.adapter.forge.CancelBus<?>)bus).clear();
    }
}
