/* Portions of tooltip wrapping are copyright Forge Development LLC and contributors, LGPL-2.1-only. */
package mc.unity.client;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Stream;
import com.mojang.datafixers.util.Either;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.screens.inventory.tooltip.*;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;
import mc.unity.adapter.neoforge.NeoBus;
import mc.unity.runtime.Platforms;

public final class TooltipBridge {
    private static final ThreadLocal<ItemStack> current=new ThreadLocal<>();
    private static volatile Map<Class<? extends TooltipComponent>,Function<TooltipComponent,ClientTooltipComponent>> factories=Map.of();
    public static void initialize(){
        var registered=new HashMap<Class<? extends TooltipComponent>,Function<TooltipComponent,ClientTooltipComponent>>();
        Platforms.clientModEvent(new RegisterClientTooltipComponentFactoriesEvent(registered));
        var forge = new net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent(registered);
        ((mc.unity.adapter.forge.CommandBus<net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent>)
            net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent.BUS).dispatch(forge);
        factories=Map.copyOf(registered);
    }
    public static void clear(){current.remove();factories=Map.of();((mc.unity.adapter.forge.CommandBus<?>)net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent.BUS).clear();}
    public static ClientTooltipComponent component(TooltipComponent source){
        var factory=factories.get(source.getClass());return factory==null?null:Objects.requireNonNull(factory.apply(source));
    }
    static void scoped(ItemStack stack,Runnable action){
        var old=current.get();current.set(stack);
        try{action.run();}finally{if(old==null)current.remove();else current.set(old);}
    }
    public static Runnable capture(Runnable draw){
        var stack=current.get();return stack==null?draw:()->scoped(stack,draw);
    }
    public static void schedule(GuiGraphicsExtractor gui,Font font,List<Component> text,Optional<TooltipComponent> image,int x,int y,Identifier style,ItemStack stack){
        scoped(stack,()->gui.setTooltipForNextFrame(PresentationExtensions.tooltipFont(font,stack),text,image,x,y,style));
    }
    private static ItemStack stack(){var item=current.get();return item==null?ItemStack.EMPTY:item;}
    public static List<ClientTooltipComponent> gather(GuiGraphicsExtractor gui,Font font,List<? extends FormattedText> text,Optional<TooltipComponent> image,int x){
        if(!NeoBus.clientEvent(RenderTooltipEvent.GatherComponents.class) &&
            !net.minecraftforge.client.event.RenderTooltipEvent.GatherComponents.BUS.hasListeners())return null;
        var elements=new ArrayList<Either<FormattedText,TooltipComponent>>();
        for(var value:text)elements.add(Either.left(value));
        image.ifPresent(item->elements.add(elements.isEmpty()?0:1,Either.right(item)));
        return gatherTooltipComponentsFromElements(stack(),elements,x,gui.guiWidth(),gui.guiHeight(),font);
    }
    public record Layout(boolean isCanceled,Font getFont,int getX,int getY,Identifier style){}
    public static Layout pre(GuiGraphicsExtractor gui,Font font,List<ClientTooltipComponent> lines,int x,int y,
                             ClientTooltipPositioner positioner,Identifier style){
        if(lines.isEmpty())return null;
        var parent=net.minecraftforge.client.event.RenderTooltipEvent.BUS;
        var forge=net.minecraftforge.client.event.RenderTooltipEvent.Pre.BUS;
        boolean neo=NeoBus.clientEvent(RenderTooltipEvent.class)||NeoBus.clientEvent(RenderTooltipEvent.Pre.class);
        if(!neo && !parent.hasListeners() && !forge.hasListeners())return null;
        boolean denied=false;
        if(parent.hasListeners() || forge.hasListeners()){
            var event=new net.minecraftforge.client.event.RenderTooltipEvent.Pre(stack(),gui,x,y,gui.guiWidth(),gui.guiHeight(),font,lines,positioner,style);
            parent.post(event);
            denied=forge.post(event);
            font=event.getFont();x=event.getX();y=event.getY();style=event.getBackground();
        }
        if(neo){
            var event=new RenderTooltipEvent.Pre(stack(),gui,x,y,gui.guiWidth(),gui.guiHeight(),font,lines,positioner);
            event.setCanceled(denied);
            NeoForge.EVENT_BUS.post(event);
            denied|=event.isCanceled();
            font=event.getFont();x=event.getX();y=event.getY();
        }
        return new Layout(denied,font,x,y,style);
    }
    public static void background(GuiGraphicsExtractor gui,int x,int y,int width,int height,Identifier style,Font font,List<ClientTooltipComponent> lines){
        if(NeoBus.clientEvent(RenderTooltipEvent.class)||NeoBus.clientEvent(RenderTooltipEvent.Texture.class))
            style=NeoForge.EVENT_BUS.post(new RenderTooltipEvent.Texture(stack(),gui,x,y,font,lines,style)).getTexture();
        TooltipRenderUtil.extractTooltipBackground(gui,x,y,width,height,style);
    }
    public static List<ClientTooltipComponent> gatherTooltipComponentsFromElements(ItemStack stack, List<Either<FormattedText, TooltipComponent>> elements, int mouseX, int screenWidth, int screenHeight, Font fallbackFont) {
        Font font = fallbackFont;

        int width=-1;
        var forge=net.minecraftforge.client.event.RenderTooltipEvent.GatherComponents.BUS;
        if(forge.hasListeners()){
            var gathered=new net.minecraftforge.client.event.RenderTooltipEvent.GatherComponents(stack,screenWidth,screenHeight,elements,width);
            if(forge.post(gathered))return List.of();
            width=gathered.getMaxWidth();
        }
        var event = new RenderTooltipEvent.GatherComponents(stack, screenWidth, screenHeight, elements, width);
        NeoForge.EVENT_BUS.post(event);
        if (event.isCanceled()) return List.of();

        // text wrapping
        int tooltipTextWidth = event.getTooltipElements().stream()
                .mapToInt(either -> either.map(font::width, component -> 0))
                .max()
                .orElse(0);

        boolean needsWrap = false;

        int tooltipX = mouseX + 12;
        if (tooltipX + tooltipTextWidth + 4 > screenWidth) {
            tooltipX = mouseX - 16 - tooltipTextWidth;
            if (tooltipX < 4) // if the tooltip doesn't fit on the screen
            {
                if (mouseX > screenWidth / 2)
                    tooltipTextWidth = mouseX - 12 - 8;
                else
                    tooltipTextWidth = screenWidth - 16 - mouseX;
                needsWrap = true;
            }
        }

        if (event.getMaxWidth() > 0 && tooltipTextWidth > event.getMaxWidth()) {
            tooltipTextWidth = event.getMaxWidth();
            needsWrap = true;
        }

        int tooltipTextWidthF = tooltipTextWidth;
        if (needsWrap) {
            return event.getTooltipElements().stream()
                    .flatMap(either -> either.map(
                            text -> splitLine(text, font, tooltipTextWidthF),
                            component -> Stream.of(ClientTooltipComponent.create(component))))
                    .toList();
        }
        return event.getTooltipElements().stream()
                .map(either -> either.map(
                        text -> ClientTooltipComponent.create(text instanceof Component ? ((Component) text).getVisualOrderText() : Language.getInstance().getVisualOrder(text)),
                        ClientTooltipComponent::create))
                .toList();
    }

    private static Stream<ClientTooltipComponent> splitLine(FormattedText text, Font font, int maxWidth) {
        if (text instanceof Component component && component.getString().isEmpty()) {
            return Stream.of(component.getVisualOrderText()).map(ClientTooltipComponent::create);
        }
        return font.split(text, maxWidth).stream().map(ClientTooltipComponent::create);
    }

}
