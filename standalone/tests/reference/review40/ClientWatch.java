package qa.unity34;
import net.minecraftforge.api.distmarker.*;
import net.minecraftforge.client.event.*;
@OnlyIn(Dist.CLIENT)
public final class ClientWatch {
    private static boolean seen, pending;
    static void register(){
        InputEvent.Key.BUS.addListener(e->{if(e.getKey()==301)System.out.println("U40 KEY "+e.getAction()+" "+e.getModifiers());});
        ScreenEvent.Render.Pre.BUS.addListener((java.util.function.Predicate<ScreenEvent.Render.Pre>)e->{
            if(!seen && e.getScreen() instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen){
                seen=true;pending=true;System.out.println("U40 SCREEN cancelled");return true;
            }
            return false;
        });
        ScreenEvent.Render.Post.BUS.addListener(e->{if(pending){pending=false;System.out.println("U40 SCREEN post after cancellation");}});
    }
}
