package mc.unity.client;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraftforge.client.gui.overlay.*;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.gui.*;
import mc.unity.adapter.neoforge.NeoBus;
import mc.unity.runtime.Platforms;
import static net.neoforged.neoforge.client.gui.VanillaGuiLayers.*;

public final class NeoHud {
    private static final class Slot {
        final List<GuiLayer> before=new ArrayList<>(), after=new ArrayList<>();
        final GuiLayer original=(g,t)->{if(current==null)throw new IllegalStateException("Native layer outside extraction");current.run();};
        GuiLayer layer=original;
        boolean replaced;
        void draw(GuiGraphicsExtractor g,DeltaTracker t,Runnable vanilla){
            var previous=current;current=vanilla;
            try{for(var l:before)l.render(g,t);layer.render(g,t);for(var l:after)l.render(g,t);}
            finally{current=previous;}
        }
        boolean changed(){return !before.isEmpty() || !after.isEmpty() || replaced || hasLayerEvents();}
    }
    private static Runnable current;
    private static final Map<Identifier,Slot> small=new HashMap<>();
    private record Target(ForgeLayeredDraw group,Identifier id,Identifier alternate){}
    public static void clear(){small.clear();current=null;}
    public static void register(ForgeLayeredDraw root,ForgeLayeredDraw pre,ForgeLayeredDraw bar,ForgeLayeredDraw post){
        clear();
        var targets=new LinkedHashMap<Identifier,Target>();
        targets.put(CAMERA_OVERLAYS,new Target(pre,ForgeLayeredDraw.CAMERA_OVERLAY,null));
        targets.put(CROSSHAIR,new Target(pre,ForgeLayeredDraw.CROSSHAIR,null));
        targets.put(AFTER_CAMERA_DECORATIONS,new Target(pre,ForgeLayeredDraw.CHANGE_STRATUM,null));
        targets.put(HOTBAR,new Target(bar,ForgeLayeredDraw.ITEM_HOTBAR,ForgeLayeredDraw.SPECTATOR_HOTBAR));
        targets.put(PLAYER_HEALTH,null);targets.put(ARMOR_LEVEL,null);targets.put(FOOD_LEVEL,null);
        targets.put(VEHICLE_HEALTH,new Target(bar,ForgeLayeredDraw.VEHICLE_HEALTH,null));targets.put(AIR_LEVEL,null);
        targets.put(CONTEXTUAL_INFO_BAR_BACKGROUND,new Target(bar,ForgeLayeredDraw.BACKGROUND,null));
        targets.put(EXPERIENCE_LEVEL,new Target(bar,ForgeLayeredDraw.EXPERIENCE_LEVEL,null));
        targets.put(CONTEXTUAL_INFO_BAR,new Target(bar,ForgeLayeredDraw.CONTEXTUAL_INFO,null));
        targets.put(SELECTED_ITEM_NAME,new Target(bar,ForgeLayeredDraw.SELECTED_ITEM_NAME,null));
        targets.put(SPECTATOR_TOOLTIP,new Target(bar,ForgeLayeredDraw.SPECTATOR_ACTION,null));
        targets.put(EFFECTS,new Target(pre,ForgeLayeredDraw.POTION_EFFECTS,null));targets.put(BOSS_OVERLAY,new Target(pre,ForgeLayeredDraw.BOSS_OVERLAY,null));
        targets.put(SLEEP_OVERLAY,new Target(root,ForgeLayeredDraw.SLEEP_OVERLAY,null));
        targets.put(DEMO_OVERLAY,new Target(post,ForgeLayeredDraw.DEMO_OVERLAY,null));targets.put(SCOREBOARD_SIDEBAR,new Target(post,ForgeLayeredDraw.SCOREBOARD,null));
        targets.put(OVERLAY_MESSAGE,new Target(post,ForgeLayeredDraw.HOTBAR_MESSAGE,null));targets.put(TITLE,new Target(post,ForgeLayeredDraw.TITLE_OVERLAY,null));
        targets.put(CHAT,new Target(post,ForgeLayeredDraw.CHAT_OVERLAY,null));targets.put(TAB_LIST,new Target(post,ForgeLayeredDraw.TAB_LIST,null));
        targets.put(SUBTITLE_OVERLAY,new Target(post,ForgeLayeredDraw.SUBTITLE_OVERLAY,null));
        var slots=new HashMap<Identifier,Slot>();var layers=new ArrayList<GuiLayerManager.NamedLayer>();
        for(var id:targets.keySet()){var slot=new Slot();slots.put(id,slot);layers.add(new GuiLayerManager.NamedLayer(id,slot.original));}
        Platforms.clientModEvent(new RegisterGuiLayersEvent(layers));
        var pending=new ArrayList<GuiLayer>();Slot last=null;
        for(var entry:layers){
            GuiLayer render=(g,t)->{
                if (listening(RenderGuiLayerEvent.Pre.class) &&
                    NeoForge.EVENT_BUS.post(new RenderGuiLayerEvent.Pre(g,t,entry.name(),entry.layer())).isCanceled())return;
                entry.layer().render(g,t);
                if(listening(RenderGuiLayerEvent.Post.class))
                    NeoForge.EVENT_BUS.post(new RenderGuiLayerEvent.Post(g,t,entry.name(),entry.layer()));
            };
            var slot=slots.get(entry.name());
            if(slot==null){pending.add(render);continue;}
            slot.before.addAll(pending);pending.clear();slot.replaced=entry.layer()!=slot.original;slot.layer=render;last=slot;
        }
        if(last!=null)last.after.addAll(pending);
        for(var e:targets.entrySet()){
            var slot=slots.get(e.getKey());
            var target=e.getValue();if(target==null){small.put(e.getKey(),slot);continue;}
            install(target.group,target.id,slot,target.alternate==null?null:false);
            if(target.alternate!=null)install(target.group,target.alternate,slot,true);
        }
        var nativeHealth=bar.getLayer(ForgeLayeredDraw.HEALTH_BAR);
        bar.unityDecorate(ForgeLayeredDraw.HEALTH_BAR,NeoHud::needsHealth,(g,t)->{
            var previous=drawn;
            drawn=new HashSet<>();
            try {
                if(nativeHealth!=null)nativeHealth.extract(g,t);
                // Some player modes skip the whole health pass, and a mount can replace food.
                // Dispatch remaining anchors with an empty native draw so adjacent layers still run.
                for(var id:HEALTH_ORDER)if(!drawn.contains(id) && hasHealth(id))health(id,g,EMPTY);
            } finally {drawn=previous;}
        });
    }
    private static final List<Identifier> HEALTH_ORDER=List.of(PLAYER_HEALTH,ARMOR_LEVEL,FOOD_LEVEL,AIR_LEVEL);
    private static final Runnable EMPTY=()->{};
    private static Set<Identifier> drawn;
    private static boolean needsHealth(){
        for(var id:HEALTH_ORDER)if(hasHealth(id))return true;
        return false;
    }
    private static boolean listening(Class<?> type) {
        return NeoBus.clientEvent(RenderGuiLayerEvent.class) || NeoBus.clientEvent(type);
    }
    private static boolean hasLayerEvents(){
        return listening(RenderGuiLayerEvent.Pre.class) || NeoBus.clientEvent(RenderGuiLayerEvent.Post.class);
    }
    private static void install(ForgeLayeredDraw group,Identifier key,Slot slot,Boolean spectator){
        var nativeDraw=group.getLayer(key);
        group.unityDecorate(key,slot::changed,(g,t)->{
            var mode=Minecraft.getInstance().gameMode;
            if(spectator!=null && (mode==null || mode.isSpectator()!=spectator))return;
            slot.draw(g,t,nativeDraw==null?EMPTY:()->nativeDraw.extract(g,t));
        });
    }
    public static boolean hasHealth(Identifier id){
        var slot=small.get(id);
        return slot!=null && slot.changed();
    }
    public static void health(Identifier id,GuiGraphicsExtractor g,Runnable operation){
        if(drawn!=null)drawn.add(id);
        var slot=small.get(id);
        if(slot==null)operation.run();else slot.draw(g,Minecraft.getInstance().getDeltaTracker(),operation);
    }
}
