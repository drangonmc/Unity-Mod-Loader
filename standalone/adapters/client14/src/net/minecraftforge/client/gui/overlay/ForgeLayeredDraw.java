package net.minecraftforge.client.gui.overlay;

import java.util.*;
import java.util.function.BooleanSupplier;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;

/** Each native anchor retains its vanilla draw call. Mod layers run on the same extractor and stratum. */
public final class ForgeLayeredDraw implements ForgeLayer {
    private static Identifier id(String path) { return Identifier.withDefaultNamespace(path); }
    public static final Identifier VANILLA_ROOT=id("vanilla_root"), PRE_SLEEP_STACK=id("pre_sleep_phase"),
        POST_SLEEP_STACK=id("post_sleep_phase"), HOTBAR_AND_DECOS=id("hotbar"), CAMERA_OVERLAY=id("camera_overlay"),
        CROSSHAIR=id("crosshair"), POTION_EFFECTS=id("potion_effects"), BOSS_OVERLAY=id("boss_overlay"),
        SLEEP_OVERLAY=id("sleep_overlay"), DEMO_OVERLAY=id("demo"), SCOREBOARD=id("scoreboard"),
        HOTBAR_MESSAGE=id("hotbar_message"), TITLE_OVERLAY=id("title"), CHAT_OVERLAY=id("chat_overlay"), TAB_LIST=id("tab_list");

    private static final class Entry {
        final Identifier id;
        final List<Entry> before=new ArrayList<>(), after=new ArrayList<>();
        BooleanSupplier visible=()->true;
        ForgeLayer draw;
        boolean replaced;
        Entry(Identifier id,ForgeLayer draw){this.id=id;this.draw=draw;}
        void run(GuiGraphicsExtractor graphics,DeltaTracker delta){
            for(var e:before)e.run(graphics,delta);
            if(visible.getAsBoolean() && draw!=null)draw.extract(graphics,delta);
            for(var e:after)e.run(graphics,delta);
        }
    }
    private final Identifier name;
    private final Map<Identifier,Entry> entries=new LinkedHashMap<>();
    private final Map<Identifier,ForgeLayeredDraw> stacks=new LinkedHashMap<>();
    private final List<Entry> sequence=new ArrayList<>();
    private boolean sealed;
    public ForgeLayeredDraw(Identifier name){this.name=Objects.requireNonNull(name);}
    public Identifier getName(){return name;}
    private Entry create(Identifier key,ForgeLayer layer){
        if(sealed)throw new IllegalStateException("HUD registration has finished");
        var entry=new Entry(key,layer);
        if(entries.putIfAbsent(key,entry)!=null)throw new IllegalArgumentException("Duplicate HUD layer "+key);
        return entry;
    }
    private Entry entry(Identifier key){return Objects.requireNonNull(entries.get(key),"Unknown HUD layer "+key+" in "+name);}
    public Optional<ForgeLayeredDraw> locateStack(Identifier target){
        if(name.equals(target))return Optional.of(this);
        for(var child:stacks.values()){var hit=child.locateStack(target);if(hit.isPresent())return hit;}
        return Optional.empty();
    }
    public ForgeLayeredDraw getChild(Identifier target){return stacks.get(target);}
    private ForgeLayeredDraw stack(Identifier target){return locateStack(target).orElseThrow(()->new IllegalArgumentException("Unknown HUD stack "+target));}
    public ForgeLayer getLayer(Identifier id){var entry=entries.get(id);return entry==null?null:entry.draw;}
    public ForgeLayeredDraw add(Identifier key,ForgeLayer layer){sequence.add(create(key,Objects.requireNonNull(layer)));return this;}
    public ForgeLayeredDraw add(Identifier stack,Identifier key,ForgeLayer layer){stack(stack).add(key,layer);return this;}
    public ForgeLayeredDraw addAbove(Identifier key,Identifier anchor,ForgeLayer layer){
        entry(anchor).after.addFirst(create(key,Objects.requireNonNull(layer)));return this;
    }
    public ForgeLayeredDraw addBelow(Identifier key,Identifier anchor,ForgeLayer layer){
        entry(anchor).before.add(create(key,Objects.requireNonNull(layer)));return this;
    }
    public ForgeLayeredDraw addAbove(Identifier stack,Identifier key,Identifier anchor,ForgeLayer layer){stack(stack).addAbove(key,anchor,layer);return this;}
    public ForgeLayeredDraw addBelow(Identifier stack,Identifier key,Identifier anchor,ForgeLayer layer){stack(stack).addBelow(key,anchor,layer);return this;}
    public ForgeLayeredDraw addConditionTo(Identifier key,BooleanSupplier condition){
        if(sealed)throw new IllegalStateException("HUD registration has finished");
        var node=entry(key);var previous=node.visible;node.visible=()->previous.getAsBoolean() && condition.getAsBoolean();return this;
    }
    public ForgeLayeredDraw addConditionTo(Identifier stack,Identifier key,BooleanSupplier condition){stack(stack).addConditionTo(key,condition);return this;}
    public ForgeLayeredDraw addWithCondition(Identifier key,ForgeLayer layer,BooleanSupplier condition){return add(key,layer).addConditionTo(key,condition);}
    public ForgeLayeredDraw addWithCondition(Identifier stack,Identifier key,ForgeLayer layer,BooleanSupplier condition){stack(stack).addWithCondition(key,layer,condition);return this;}
    public ForgeLayeredDraw replace(Identifier stack,Identifier key,ForgeLayer layer){
        var group=stack(stack);if(group.sealed)throw new IllegalStateException("HUD registration has finished");
        var node=group.entry(key);node.draw=Objects.requireNonNull(layer);node.replaced=true;return this;
    }
    private ForgeLayeredDraw child(Identifier key){var child=new ForgeLayeredDraw(key);stacks.put(key,child);sequence.add(create(key,child));return child;}
    private void anchors(Identifier... ids){for(var key:ids)sequence.add(create(key,null));}
    public void extract(GuiGraphicsExtractor graphics,DeltaTracker delta){for(var e:sequence)e.run(graphics,delta);}
    private static ForgeLayeredDraw current;
    private static final Map<Identifier,Entry> nativeLayers=new HashMap<>();
    public static void reset(){current=null;nativeLayers.clear();((mc.unity.adapter.forge.CommandBus<?>)AddGuiOverlayLayersEvent.BUS).clear();}
    private static void initialize(){
        var root=new ForgeLayeredDraw(VANILLA_ROOT);
        var pre=root.child(PRE_SLEEP_STACK);
        pre.anchors(CAMERA_OVERLAY,CROSSHAIR,HOTBAR_AND_DECOS,POTION_EFFECTS,BOSS_OVERLAY);
        root.anchors(SLEEP_OVERLAY);
        var post=root.child(POST_SLEEP_STACK);
        post.anchors(DEMO_OVERLAY,SCOREBOARD,HOTBAR_MESSAGE,TITLE_OVERLAY,CHAT_OVERLAY,TAB_LIST);
        for(var group:List.of(root,pre,post))nativeLayers.putAll(group.entries);
        AddGuiOverlayLayersEvent.BUS.post(new AddGuiOverlayLayersEvent(root));
        for(var group:List.of(root,pre,post)){
            // An appended user layer runs after the final vanilla anchor in that stack.
            Entry tail=null;
            for(var item:group.sequence){if(nativeLayers.containsValue(item))tail=item;else if(tail!=null)tail.after.add(item);}
            group.sealed=true;
        }
        current=root;
    }
    private static boolean preVisible=true, postVisible=true;
    public static boolean before(Identifier key,GuiGraphicsExtractor g,DeltaTracker t){
        if(key==CAMERA_OVERLAY)preVisible=begin(PRE_SLEEP_STACK,g,t);
        if(key==DEMO_OVERLAY)postVisible=begin(POST_SLEEP_STACK,g,t);
        if(key!=SLEEP_OVERLAY && (isPre(key)?!preVisible:!postVisible))return false;
        return begin(key,g,t);
    }
    private static boolean isPre(Identifier key){
        return key==CAMERA_OVERLAY || key==CROSSHAIR || key==HOTBAR_AND_DECOS || key==POTION_EFFECTS || key==BOSS_OVERLAY;
    }
    private static boolean begin(Identifier key,GuiGraphicsExtractor g,DeltaTracker t){
        if(current==null){if(!AddGuiOverlayLayersEvent.BUS.hasListeners())return true;initialize();}
        var e=nativeLayers.get(key);for(var layer:e.before)layer.run(g,t);
        if(!e.visible.getAsBoolean())return false;
        if(e.replaced){e.draw.extract(g,t);return false;}
        return true;
    }
    public static void after(Identifier key,GuiGraphicsExtractor g,DeltaTracker t){
        if(current==null)return;
        if(key==SLEEP_OVERLAY || (isPre(key)?preVisible:postVisible))
            for(var layer:nativeLayers.get(key).after)layer.run(g,t);
        if(key==BOSS_OVERLAY || key==TAB_LIST)
            for(var layer:nativeLayers.get(key==BOSS_OVERLAY?PRE_SLEEP_STACK:POST_SLEEP_STACK).after)layer.run(g,t);
    }
}
