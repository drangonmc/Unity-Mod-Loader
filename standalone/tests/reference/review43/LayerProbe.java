package qa.unity43.forge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;
import net.minecraftforge.client.gui.overlay.*;
import net.minecraft.resources.Identifier;
import qa.unity43.HudTrace;
import static net.minecraftforge.client.gui.overlay.ForgeLayeredDraw.*;
@Mod("unity43layers")
public final class LayerProbe {
    static Identifier id(String path){return Identifier.fromNamespaceAndPath("unity43layers",path);}
    public LayerProbe(){
        AddGuiOverlayLayersEvent.BUS.addListener((byte)-80,event->{
            var root=event.getLayeredDraw();var bar=root.locateStack(HOTBAR_AND_DECOS).orElseThrow();
            var child=new ForgeLayeredDraw(id("child"));var inner=new ForgeLayeredDraw(id("inside"));
            bar.addBelow(child.getName(),SPECTATOR_HOTBAR,child);
            root.add(child.getName(),inner.getName(),inner);
            if(root.locateStack(inner.getName()).orElseThrow()!=inner || bar.getChild(child.getName())!=child)throw new AssertionError("HUD child not attached");
            inner.add(id("a"),(g,d)->HudTrace.mark("A")).add(id("b"),(g,d)->HudTrace.mark("B")).add(id("c"),(g,d)->HudTrace.mark("C"));
            root.putBelow(inner.getName(),id("c"),id("a"));root.putAbove(inner.getName(),id("a"),id("b"));
            // Deliberately reorder the actual vanilla hotbar and health operations.
            root.putAbove(HOTBAR_AND_DECOS,ITEM_HOTBAR,HEALTH_BAR);
        });
    }
}
