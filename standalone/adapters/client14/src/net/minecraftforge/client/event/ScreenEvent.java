package net.minecraftforge.client.event;
import mc.unity.adapter.forge.CancelBus;
import mc.unity.adapter.forge.CommandBus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.eventbus.api.bus.*;
import net.minecraftforge.eventbus.api.event.RecordEvent;
import net.minecraftforge.eventbus.api.event.characteristic.Cancellable;

public interface ScreenEvent {
    Screen getScreen();
    interface Render extends ScreenEvent {
        GuiGraphicsExtractor getGuiGraphics();
        int getMouseX(); int getMouseY(); float getPartialTick();
        record Pre(Screen getScreen,GuiGraphicsExtractor getGuiGraphics,int getMouseX,int getMouseY,float getPartialTick)
                implements Render,RecordEvent,Cancellable {
            public static final CancellableEventBus<Pre> BUS=new CancelBus<>(Pre.class);
        }
        record Post(Screen getScreen,GuiGraphicsExtractor getGuiGraphics,int getMouseX,int getMouseY,float getPartialTick)
                implements Render,RecordEvent {
            public static final EventBus<Post> BUS=new CommandBus<>();
        }
        static boolean listening(){return Pre.BUS.hasListeners() || Post.BUS.hasListeners() || mc.unity.client.ScreenInputs.renderListening();}
        static float partialTick(){return Minecraft.getInstance().getDeltaTracker().getRealtimeDeltaTicks();}
        static boolean before(Screen screen,GuiGraphicsExtractor graphics,int x,int y,float tick,float gameTick){
            graphics.pose().pushMatrix();
            try{
                boolean denied=Pre.BUS.hasListeners() && Pre.BUS.post(new Pre(screen,graphics,x,y,tick));
                return mc.unity.client.ScreenInputs.renderPre(screen,graphics,x,y,gameTick,denied);
            }catch(RuntimeException|Error failure){abort(graphics);throw failure;}
        }
        static void after(Screen screen,GuiGraphicsExtractor graphics,int x,int y,float tick,float gameTick){
            try{
                var bus=(CommandBus<Post>)Post.BUS;
                if(!bus.empty())bus.dispatch(new Post(screen,graphics,x,y,tick));
                mc.unity.client.ScreenInputs.renderPost(screen,graphics,x,y,gameTick);
            }finally{abort(graphics);}
        }
        static void abort(GuiGraphicsExtractor graphics){graphics.pose().popMatrix();}
        static void clear(){((CancelBus<?>)Pre.BUS).clear();((CommandBus<?>)Post.BUS).clear();}
    }
}
