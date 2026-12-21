package qa.unity51.light;
import java.util.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import org.joml.Matrix3x2f;

public class Screens implements ClientModInitializer {
    private static int step;
    private static Double original;
    private static Matrix3x2f expected;
    public void onInitializeClient(){
        var seen=new HashSet<String>();
        ScreenEvents.AFTER_INIT.register((mc,screen,w,h)->ScreenEvents.afterForeground(screen).register((s,g,x,y,t)->{
            var name=s.getClass().getSimpleName();
            if(seen.add(name))System.out.println("U51 FOREGROUND "+name);
        }));
        NeoForge.EVENT_BUS.addListener(CustomizeGuiOverlayEvent.Chat.class,e->{
            var mc=Minecraft.getInstance();if(mc.level==null)return;
            if(step==4){if(original!=null){mc.options.chatScale().set(original);original=null;}return;}
            if(original==null)original=mc.options.chatScale().get();
            double scale=new double[]{0,0,.5,1}[step];mc.options.chatScale().set(scale);
            int dx=step==0?0:5,dy=step==0?0:-20;
            expected=new Matrix3x2f(e.getGuiGraphics().pose()).translate(dx,dy);
            e.setPosX(e.getPosX()+dx);e.setPosY(e.getPosY()+dy);
        });
    }
    public static void check(GuiGraphicsExtractor graphics){
        if(expected==null)return;
        if(!expected.equals(graphics.pose(),.0001f) || !Float.isFinite(graphics.pose().m21()))throw new AssertionError("Non-finite or incorrect screen-space chat transform: "+graphics.pose());
        expected=null;System.out.println("U51 CHAT MATRIX "+(++step));
    }
}
