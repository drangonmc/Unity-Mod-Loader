package mc.unity.client;
import mc.unity.adapter.neoforge.NeoBus;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class ScreenInputs {
    static boolean listening(Class<?> type) {
        for (var family = type; family != null && ScreenEvent.class.isAssignableFrom(family); family = family.getSuperclass())
            if (NeoBus.clientEvent(family)) return true;
        return false;
    }
    private static final class Widgets {
        static final java.lang.invoke.VarHandle CHILDREN, RENDERABLES, NARRATABLES;
        static final java.lang.invoke.MethodHandle REMOVE;
        static {
            try {
                var lookup=java.lang.invoke.MethodHandles.privateLookupIn(Screen.class,java.lang.invoke.MethodHandles.lookup());
                CHILDREN=lookup.findVarHandle(Screen.class,"children",java.util.List.class);
                RENDERABLES=lookup.findVarHandle(Screen.class,"renderables",java.util.List.class);
                NARRATABLES=lookup.findVarHandle(Screen.class,"narratables",java.util.List.class);
                REMOVE=lookup.findVirtual(Screen.class,"removeWidget",java.lang.invoke.MethodType.methodType(void.class,net.minecraft.client.gui.components.events.GuiEventListener.class));
            }catch(ReflectiveOperationException failure){throw new ExceptionInInitializerError(failure);}
        }
        @SuppressWarnings("unchecked") static ScreenEvent.Init event(Screen screen,boolean pre) {
            java.util.List<net.minecraft.client.gui.components.events.GuiEventListener> children=(java.util.List<net.minecraft.client.gui.components.events.GuiEventListener>)CHILDREN.get(screen);
            java.util.function.Consumer<net.minecraft.client.gui.components.events.GuiEventListener> add=listener->{
                if(listener instanceof net.minecraft.client.gui.components.Renderable r)((java.util.List<net.minecraft.client.gui.components.Renderable>)RENDERABLES.get(screen)).add(r);
                if(listener instanceof net.minecraft.client.gui.narration.NarratableEntry n)((java.util.List<net.minecraft.client.gui.narration.NarratableEntry>)NARRATABLES.get(screen)).add(n);
                children.add(listener);
            };
            java.util.function.Consumer<net.minecraft.client.gui.components.events.GuiEventListener> remove=listener->{
                try{REMOVE.invokeExact(screen,listener);}catch(RuntimeException|Error failure){throw failure;}catch(Throwable failure){throw new IllegalStateException(failure);}
            };
            return pre?new ScreenEvent.Init.Pre(screen,children,add,remove):new ScreenEvent.Init.Post(screen,children,add,remove);
        }
    }
    public static boolean initPre(Screen s){
        var bus=net.minecraftforge.client.event.ScreenEvent.Init.Pre.BUS;boolean neo=listening(ScreenEvent.Init.Pre.class);
        if(!bus.hasListeners() && !neo)return false;
        var e=(ScreenEvent.Init.Pre)Widgets.event(s,true);
        boolean denied=bus.hasListeners() && bus.post(new net.minecraftforge.client.event.ScreenEvent.Init.Pre(s,e.getListenersList(),e::addListener,e::removeListener));
        if(!neo)return denied;e.setCanceled(denied);return NeoForge.EVENT_BUS.post(e).isCanceled();
    }
    public static void initPost(Screen s){
        var bus=net.minecraftforge.client.event.ScreenEvent.Init.Post.BUS;boolean neo=listening(ScreenEvent.Init.Post.class);
        if(!bus.hasListeners()&&!neo)return;
        var e=(ScreenEvent.Init.Post)Widgets.event(s,false);if(bus.hasListeners())bus.post(new net.minecraftforge.client.event.ScreenEvent.Init.Post(s,e.getListenersList(),e::addListener,e::removeListener));
        if(neo)NeoForge.EVENT_BUS.post(e);
    }
    public static boolean renderListening(){return listening(ScreenEvent.Render.Pre.class)||listening(ScreenEvent.Render.Post.class);}
    public static boolean renderPre(Screen s,net.minecraft.client.gui.GuiGraphicsExtractor g,int x,int y,float t,boolean denied) {
        if(!listening(ScreenEvent.Render.Pre.class))return denied;
        var e=new ScreenEvent.Render.Pre(s,g,x,y,t);e.setCanceled(denied);
        return NeoForge.EVENT_BUS.post(e).isCanceled();
    }
    public static void renderPost(Screen s,net.minecraft.client.gui.GuiGraphicsExtractor g,int x,int y,float t){
        if(listening(ScreenEvent.Render.Post.class))NeoForge.EVENT_BUS.post(new ScreenEvent.Render.Post(s,g,x,y,t));
    }
    public static void background(Screen s,net.minecraft.client.gui.GuiGraphicsExtractor g,int x,int y,float t){
        if(listening(ScreenEvent.Render.Background.class))NeoForge.EVENT_BUS.post(new ScreenEvent.Render.Background(s,g,x,y,t));
    }
    public static void foreground(Screen s,net.minecraft.client.gui.GuiGraphicsExtractor g,int x,int y,float t){
        if(listening(ScreenEvent.Render.Foreground.class))NeoForge.EVENT_BUS.post(new ScreenEvent.Render.Foreground(s,g,x,y,t));
    }
    public static boolean keyPre(Screen s,net.minecraft.client.input.KeyEvent key){var forge=net.minecraftforge.client.event.ScreenEvent.KeyPressed.Pre.BUS;
        return (forge.hasListeners() && forge.post(new net.minecraftforge.client.event.ScreenEvent.KeyPressed.Pre(s,key))) || listening(ScreenEvent.KeyPressed.Pre.class) && NeoForge.EVENT_BUS.post(new ScreenEvent.KeyPressed.Pre(s,key)).isCanceled();}
    public static boolean keyPost(Screen s,net.minecraft.client.input.KeyEvent key,boolean handled){var forge=net.minecraftforge.client.event.ScreenEvent.KeyPressed.Post.BUS;return handled || (forge.hasListeners() && forge.post(new net.minecraftforge.client.event.ScreenEvent.KeyPressed.Post(s,key))) || (listening(ScreenEvent.KeyPressed.Post.class) && NeoForge.EVENT_BUS.post(new ScreenEvent.KeyPressed.Post(s,key)).isCanceled());}
    public static boolean upPre(Screen s,net.minecraft.client.input.KeyEvent key){var forge=net.minecraftforge.client.event.ScreenEvent.KeyReleased.Pre.BUS;
        return (forge.hasListeners() && forge.post(new net.minecraftforge.client.event.ScreenEvent.KeyReleased.Pre(s,key))) || listening(ScreenEvent.KeyReleased.Pre.class) && NeoForge.EVENT_BUS.post(new ScreenEvent.KeyReleased.Pre(s,key)).isCanceled();}
    public static boolean upPost(Screen s,net.minecraft.client.input.KeyEvent key,boolean handled){var forge=net.minecraftforge.client.event.ScreenEvent.KeyReleased.Post.BUS;return handled || (forge.hasListeners() && forge.post(new net.minecraftforge.client.event.ScreenEvent.KeyReleased.Post(s,key))) || (listening(ScreenEvent.KeyReleased.Post.class) && NeoForge.EVENT_BUS.post(new ScreenEvent.KeyReleased.Post(s,key)).isCanceled());}
    public static boolean typedPre(Screen s,net.minecraft.client.input.CharacterEvent key){return listening(ScreenEvent.CharacterTyped.Pre.class) && NeoForge.EVENT_BUS.post(new ScreenEvent.CharacterTyped.Pre(s,key)).isCanceled();}
    public static boolean typedPost(Screen s,net.minecraft.client.input.CharacterEvent key,boolean handled){if(!handled && listening(ScreenEvent.CharacterTyped.Post.class))NeoForge.EVENT_BUS.post(new ScreenEvent.CharacterTyped.Post(s,key));return handled;}
    public static boolean openListening() { return net.minecraftforge.client.event.ScreenEvent.Closing.BUS.hasListeners() || net.minecraftforge.client.event.ScreenEvent.Opening.BUS.hasListeners() || listening(ScreenEvent.Opening.class) || listening(ScreenEvent.Closing.class); }
    public record Opening(boolean cancelled,Screen screen) {}
    public static Opening opening(Screen old, Screen next) {
        var forge=net.minecraftforge.client.event.ScreenEvent.Opening.BUS;
        if(next!=null && forge.hasListeners()){
            var e=new net.minecraftforge.client.event.ScreenEvent.Opening(old,next);
            if(forge.post(e))return new Opening(true,old);
            next=e.getNewScreen();
        }
        if (next != null && listening(ScreenEvent.Opening.class)) {
            var event = new ScreenEvent.Opening(old,next);
            if (NeoForge.EVENT_BUS.post(event).isCanceled()) return new Opening(true,old);
            next = event.getNewScreen();
        }
        if (old != null && old != next) {
            var closing=net.minecraftforge.client.event.ScreenEvent.Closing.BUS;
            if(closing.hasListeners())closing.post(new net.minecraftforge.client.event.ScreenEvent.Closing(old));
            if (listening(ScreenEvent.Closing.class)) NeoForge.EVENT_BUS.post(new ScreenEvent.Closing(old));
            old.removed();
        }
        return new Opening(false,next);
    }
    public static boolean clickPre(Screen screen, MouseButtonEvent mouse, boolean twice) {
        var forge=net.minecraftforge.client.event.ScreenEvent.MouseButtonPressed.Pre.BUS;
        if(forge.hasListeners() && forge.post(new net.minecraftforge.client.event.ScreenEvent.MouseButtonPressed.Pre(screen,mouse.x(),mouse.y(),mouse)))return true;
        return listening(ScreenEvent.MouseButtonPressed.Pre.class) && NeoForge.EVENT_BUS.post(new ScreenEvent.MouseButtonPressed.Pre(screen,mouse,twice)).isCanceled();
    }
    public static boolean clickPost(Screen screen, MouseButtonEvent mouse, boolean twice, boolean handled) {
        var forge=net.minecraftforge.client.event.ScreenEvent.MouseButtonPressed.Post.BUS;
        if(forge.hasListeners()){
            var event=new net.minecraftforge.client.event.ScreenEvent.MouseButtonPressed.Post(screen,mouse.x(),mouse.y(),mouse,handled,new net.minecraftforge.common.util.Result.Holder());
            forge.post(event);handled=switch(event.getResult()){case ALLOW->true;case DENY->false;default->handled;};
        }
        return listening(ScreenEvent.MouseButtonPressed.Post.class) ? NeoForge.EVENT_BUS.post(new ScreenEvent.MouseButtonPressed.Post(screen,mouse,twice,handled)).getClickResult() : handled;
    }
    public static boolean releasePre(Screen screen, MouseButtonEvent mouse) {
        var forge=net.minecraftforge.client.event.ScreenEvent.MouseButtonReleased.Pre.BUS;
        if(forge.hasListeners() && forge.post(new net.minecraftforge.client.event.ScreenEvent.MouseButtonReleased.Pre(screen,mouse.x(),mouse.y(),mouse.button())))return true;
        return listening(ScreenEvent.MouseButtonReleased.Pre.class) && NeoForge.EVENT_BUS.post(new ScreenEvent.MouseButtonReleased.Pre(screen,mouse)).isCanceled();
    }
    public static boolean releasePost(Screen screen, MouseButtonEvent mouse, boolean handled) {
        var forge=net.minecraftforge.client.event.ScreenEvent.MouseButtonReleased.Post.BUS;
        if(forge.hasListeners()){
            var event=new net.minecraftforge.client.event.ScreenEvent.MouseButtonReleased.Post(screen,mouse.x(),mouse.y(),mouse.button(),handled,new net.minecraftforge.common.util.Result.Holder());
            forge.post(event);handled=switch(event.getResult()){case ALLOW->true;case DENY->false;default->handled;};
        }
        return listening(ScreenEvent.MouseButtonReleased.Post.class) ? NeoForge.EVENT_BUS.post(new ScreenEvent.MouseButtonReleased.Post(screen,mouse,handled)).getReleaseResult() : handled;
    }
    public static boolean dragPre(Screen screen, MouseButtonEvent mouse,double dx,double dy) {
        var forge=net.minecraftforge.client.event.ScreenEvent.MouseDragged.Pre.BUS;
        if(forge.hasListeners() && forge.post(new net.minecraftforge.client.event.ScreenEvent.MouseDragged.Pre(screen,mouse.x(),mouse.y(),mouse.button(),dx,dy)))return true;
        return listening(ScreenEvent.MouseDragged.Pre.class) && NeoForge.EVENT_BUS.post(new ScreenEvent.MouseDragged.Pre(screen,mouse,dx,dy)).isCanceled();
    }
    public static boolean dragPost(Screen screen, MouseButtonEvent mouse,double dx,double dy,boolean handled) {
        var forge=net.minecraftforge.client.event.ScreenEvent.MouseDragged.Post.BUS;
        if(!handled && forge.hasListeners())forge.post(new net.minecraftforge.client.event.ScreenEvent.MouseDragged.Post(screen,mouse.x(),mouse.y(),mouse.button(),dx,dy));
        if (!handled && listening(ScreenEvent.MouseDragged.Post.class)) NeoForge.EVENT_BUS.post(new ScreenEvent.MouseDragged.Post(screen,mouse,dx,dy));
        return handled;
    }
    public static boolean scrollPre(Screen screen,double x,double y,double dx,double dy) {
        var forge=net.minecraftforge.client.event.ScreenEvent.MouseScrolled.Pre.BUS;
        if(forge.hasListeners() && forge.post(new net.minecraftforge.client.event.ScreenEvent.MouseScrolled.Pre(screen,x,y,dx,dy)))return true;
        return listening(ScreenEvent.MouseScrolled.Pre.class) && NeoForge.EVENT_BUS.post(new ScreenEvent.MouseScrolled.Pre(screen,x,y,dx,dy)).isCanceled();
    }
    public static boolean scrollPost(Screen screen,double x,double y,double dx,double dy,boolean handled) {
        var forge=net.minecraftforge.client.event.ScreenEvent.MouseScrolled.Post.BUS;
        if(!handled && forge.hasListeners())forge.post(new net.minecraftforge.client.event.ScreenEvent.MouseScrolled.Post(screen,x,y,dx,dy));
        if (!handled && listening(ScreenEvent.MouseScrolled.Post.class)) NeoForge.EVENT_BUS.post(new ScreenEvent.MouseScrolled.Post(screen,x,y,dx,dy));
        return handled;
    }
}
