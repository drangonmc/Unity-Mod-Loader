package qa.unity42.screens;

import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod("unity42screens")
public class ScreenWitness {
    public static int initPre, initPost, renderPre, renderPost, background, foreground, blocked, released;
    public static int clientCommands, rawKeys, hudFrames;
    public ScreenWitness(net.neoforged.bus.api.IEventBus modBus) {
        modBus.addListener(net.neoforged.neoforge.client.event.RegisterGuiLayersEvent.class,e->{
            var id=net.minecraft.resources.Identifier.parse("unity43screens:hp_trace");
            e.registerAbove(net.neoforged.neoforge.client.gui.VanillaGuiLayers.PLAYER_HEALTH,id,(g,d)->qa.unity43.HudTrace.mark("neo-hearts"));
            e.wrapLayer(net.neoforged.neoforge.client.gui.VanillaGuiLayers.CROSSHAIR,original->(g,d)->{qa.unity43.HudTrace.mark("neo-cross");original.render(g,d);});
        });
        var game=NeoForge.EVENT_BUS;
        game.addListener(net.neoforged.neoforge.client.event.RegisterClientCommandsEvent.class,e->e.getDispatcher().register(net.minecraft.commands.Commands.literal("unity43local").executes(ctx->{clientCommands++;return 1;})));
        game.addListener(net.neoforged.neoforge.client.event.InputEvent.Key.class,e->rawKeys++);
        game.addListener(net.neoforged.neoforge.client.event.RenderGuiEvent.Post.class,e->hudFrames++);

        qa.unity43.ScreenChecks.install();
        var bus=NeoForge.EVENT_BUS;
        bus.addListener(ScreenEvent.Init.Pre.class,e->{if(keys(e))initPre++;});
        bus.addListener(ScreenEvent.Init.Post.class,e->{
            if(!keys(e))return;
            var button=Button.builder(Component.literal("witness"),unused->{}).build();
            e.addListener(button);
            if(!e.getListenersList().contains(button))throw new AssertionError("New listener is not visible");
            e.removeListener(button);
            if(e.getListenersList().contains(button))throw new AssertionError("Removed listener retained");
            initPost++;
        });
        bus.addListener(ScreenEvent.Render.Pre.class,e->{if(keys(e))renderPre++;});
        bus.addListener(ScreenEvent.Render.Post.class,e->{if(keys(e))renderPost++;});
        bus.addListener(ScreenEvent.Render.Background.class,e->{if(keys(e))background++;});
        bus.addListener(ScreenEvent.Render.Foreground.class,e->foreground++);
        bus.addListener(ScreenEvent.KeyPressed.Pre.class,e->{
            if(keys(e) && e.getKeyCode()==298){blocked++;e.setCanceled(true);}
        });
        bus.addListener(ScreenEvent.KeyPressed.Post.class,e->{
            if(keys(e) && e.getKeyCode()==298)throw new AssertionError("Cancelled key reached post");
        });
        bus.addListener(ScreenEvent.KeyReleased.Pre.class,e->{if(keys(e)&&e.getKeyCode()==298)released++;});
    }
    private static boolean keys(ScreenEvent event){return event.getScreen().getClass().getName().equals("com.blamejared.controlling.client.NewKeyBindsScreen");}
}
