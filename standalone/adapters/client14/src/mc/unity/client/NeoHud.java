package mc.unity.client;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraftforge.client.gui.overlay.*;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.*;
import mc.unity.adapter.neoforge.NeoBus;
import mc.unity.runtime.Platforms;
import static net.neoforged.neoforge.client.gui.VanillaGuiLayers.*;

public final class NeoHud {
    private static final class Slot {
        final List<GuiLayer> before=new ArrayList<>(), after=new ArrayList<>();
        final GuiLayer original=(g,t)->{if(current==null)throw new IllegalStateException("Native layer outside extraction");current.run();};
        GuiLayer layer=original;
        void draw(GuiGraphicsExtractor g,DeltaTracker t,Runnable vanilla){
            var previous=current;current=vanilla;
            try{for(var l:before)l.render(g,t);layer.render(g,t);for(var l:after)l.render(g,t);}
            finally{current=previous;}
        }
        boolean changed(){return !before.isEmpty() || !after.isEmpty() || layer!=original;}
    }
    private static Runnable current;
    private static final Map<Identifier,Slot> small=new HashMap<>();
    private record Target(ForgeLayeredDraw group,Identifier id,Identifier alternate){}
    public static void clear(){small.clear();current=null;}
    public static void register(ForgeLayeredDraw root,ForgeLayeredDraw pre,ForgeLayeredDraw bar,ForgeLayeredDraw post){
        clear();
        boolean base=NeoBus.clientEvent(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.class);
        boolean before=base||NeoBus.clientEvent(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre.class);
        boolean after=base||NeoBus.clientEvent(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Post.class);
        if(!mc.unity.runtime.Platforms.mayHaveClientModListener(RegisterGuiLayersEvent.class)&&!before&&!after)return;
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
            GuiLayer render=entry.layer();
            if(before||after)render=(g,t)->{
                var bus=net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
                if(before && bus.post(new net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre(g,t,entry.name(),entry.layer())).isCanceled())return;
                entry.layer().render(g,t);
                if(after)bus.post(new net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Post(g,t,entry.name(),entry.layer()));
            };
            var slot=slots.get(entry.name());
            if(slot==null){pending.add(render);continue;}
            slot.before.addAll(pending);pending.clear();slot.layer=render;last=slot;
        }
        if(last!=null)last.after.addAll(pending);
        for(var e:targets.entrySet()){
            var slot=slots.get(e.getKey());if(!slot.changed())continue;
            var target=e.getValue();if(target==null){small.put(e.getKey(),slot);continue;}
            install(target.group,target.id,slot,target.alternate==null?null:false);
            if(target.alternate!=null)install(target.group,target.alternate,slot,true);
        }
    }
    private static void install(ForgeLayeredDraw group,Identifier key,Slot slot,Boolean spectator){
        var nativeDraw=group.getLayer(key);
        group.replace(group.getName(),key,(g,t)->{
            if(spectator==null || Minecraft.getInstance().gameMode.isSpectator()==spectator)
                slot.draw(g,t,()->nativeDraw.extract(g,t));
        });
    }
    public static boolean hasHealth(Identifier id){return small.containsKey(id);}
    public static void health(Identifier id,GuiGraphicsExtractor g,Runnable operation){
        var slot=small.get(id);
        if(slot==null)operation.run();else slot.draw(g,Minecraft.getInstance().getDeltaTracker(),operation);
    }
}
