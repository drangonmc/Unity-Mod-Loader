package qa.unity43;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class ScreenChecks {
    static TestScreen displayed,blocked;static boolean cancelInit,cancelRender,cancelIme,handleIme;static int imePre,imePost,imeBody;static int removed,init,initAfter,renderPre,renderAfter,draw,atStart;
    static final class TestScreen extends Screen {
        TestScreen(String s){super(Component.literal(s));}
        protected void init(){init++;addRenderableWidget(Button.builder(Component.literal("sentinel"),b->{}).build());}
        public void removed(){removed++;super.removed();}
        public void extractRenderState(GuiGraphicsExtractor g,int x,int y,float delta){draw++;super.extractRenderState(g,x,y,delta);}
        public boolean preeditUpdated(net.minecraft.client.input.PreeditEvent e){imeBody++;return handleIme;}
        void rebuild(){rebuildWidgets();}
    }
    public static void install(){
        var bus=NeoForge.EVENT_BUS;
        bus.addListener(ScreenEvent.RenderInventoryMobEffects.class,e->{if(HudTrace.measureEffects){
            HudTrace.effectPre++;
            if(HudTrace.vetoEffects)e.setCanceled(true);
            else{e.setCompact(true);e.setHorizontalOffset(21);}
        }});
        bus.addListener(ScreenEvent.Preedit.Pre.class,e->{if(e.getScreen()==displayed){imePre++;if(cancelIme)e.setCanceled(true);}});
        bus.addListener(ScreenEvent.Preedit.Post.class,e->{if(e.getScreen()==displayed)imePost++;});
        bus.addListener(ScreenEvent.Opening.class,e->{if(blocked!=null && e.getNewScreen()==blocked)e.setCanceled(true);});
        bus.addListener(ScreenEvent.Init.Pre.class,e->{if(e.getScreen()==displayed && cancelInit)e.setCanceled(true);});
        bus.addListener(ScreenEvent.Init.Post.class,e->{if(e.getScreen()==displayed)initAfter++;});
        bus.addListener(ScreenEvent.Render.Pre.class,e->{if(e.getScreen()==displayed && cancelRender){renderPre++;e.setCanceled(true);}});
        bus.addListener(ScreenEvent.Render.Post.class,e->{if(e.getScreen()==displayed && cancelRender)renderAfter++;});
    }
    public static void start(){
        var gui=Minecraft.getInstance().gui;
        gui.setScreen(null);int calls=HudTrace.assigned;gui.setScreen(null);
        if(HudTrace.assigned!=calls+1)throw new AssertionError("null → null skipped vanilla assignment");
        displayed=new TestScreen("Unity 43");blocked=new TestScreen("blocked");gui.setScreen(displayed);
        calls=HudTrace.assigned;gui.setScreen(blocked);if(gui.screen()!=displayed || HudTrace.assigned!=calls)throw new AssertionError("Opening veto");
        int oldRemoved=removed;gui.setScreen(displayed);
        if(removed!=oldRemoved+1 || HudTrace.assigned!=calls+1)throw new AssertionError("Same instance skipped reinitialization");
        var sentinel=displayed.children().getFirst();int previous=init,after=initAfter;cancelInit=true;displayed.rebuild();cancelInit=false;
        if(displayed.children().getFirst()!=sentinel || init!=previous || initAfter!=after)throw new AssertionError("Cancelled rebuild changed widgets or posted completion");
        imePre=imePost=imeBody=0;
        cancelIme=true;net.minecraft.client.KeyboardHandler.submitPreeditEvent(displayed,null);cancelIme=false;
        handleIme=true;net.minecraft.client.KeyboardHandler.submitPreeditEvent(displayed,null);handleIme=false;
        net.minecraft.client.KeyboardHandler.submitPreeditEvent(displayed,null);
        if(imePre!=3 || imeBody!=2 || imePost!=1)throw new AssertionError("IME states "+imePre+"/"+imeBody+"/"+imePost);
        cancelRender=true;renderPre=0;renderAfter=0;atStart=draw;
    }
    public static String finish(){
        try{if(renderPre==0 || renderAfter!=0 || atStart!=draw)throw new AssertionError("Cancelled draw "+renderPre+"/"+renderAfter+"/"+(draw-atStart));
            return "assignments, reopen, preserved widget; IME 3/2/1; cancelled frames="+renderPre+", draws=0, post=0";
        }finally{cancelInit=false;cancelRender=false;Minecraft.getInstance().gui.setScreen(null);displayed=null;blocked=null;}
    }
}
