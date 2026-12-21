package mc.unity.client;
import java.util.*;
import java.util.function.Consumer;
import com.mojang.datafixers.util.Either;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.screens.inventory.tooltip.*;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
public final class TooltipScreens {
    public interface Scheduler {void unitySchedule(Font font,List<ClientTooltipComponent> lines,int x,int y,ClientTooltipPositioner position,Identifier style,boolean focus);}
    public static void elements(GuiGraphicsExtractor gui, Font font,List<Either<FormattedText,TooltipComponent>> elements,int x,int y,ItemStack stack,Identifier style){
        TooltipBridge.scoped(stack,()->{
            var selected=PresentationExtensions.tooltipFont(font,stack);
            var lines=TooltipBridge.gatherTooltipComponentsFromElements(stack,elements,x,gui.guiWidth(),gui.guiHeight(),selected);
            ((Scheduler)gui).unitySchedule(selected,lines,x,y,DefaultTooltipPositioner.INSTANCE,style,false);
        });
    }
    public static void tooltip(GuiGraphicsExtractor gui,Font font,List<ClientTooltipComponent> lines,int x,int y,ClientTooltipPositioner position,Identifier style,ItemStack stack){
        TooltipBridge.scoped(stack,()->gui.tooltip(PresentationExtensions.tooltipFont(font,stack),lines,x,y,position,style));
    }
}
