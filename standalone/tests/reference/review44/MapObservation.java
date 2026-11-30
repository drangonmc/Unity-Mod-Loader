package qa.unity44;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
public final class MapObservation {
    public static boolean active;
    public static int submitted,rendered,hooks,x,y,width,height;
    public static void start(){submitted=rendered=hooks=0;x=y=width=height=0;active=true;}
    public static void submitted(PictureInPictureRenderState s){
        if(!active || !s.getClass().getName().equals("xaero.hud.minimap.render.MinimapPipRenderState"))return;
        var b=s.bounds();if(b!=null){x=b.left();y=b.top();width=b.width();height=b.height();submitted++;}
    }
    public static void drawn(){if(active)rendered++;}
    public static void core(){
        if(active && StackWalker.getInstance().walk(s->s.anyMatch(f->f.getClassName().equals("net.minecraft.client.ToggleKeyMapping")&&f.getMethodName().equals("isDown"))))hooks++;
    }
}
