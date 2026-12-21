package net.minecraftforge.client.gui.overlay;

import java.util.*;
import java.util.function.BooleanSupplier;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;

/** Each native anchor retains its vanilla draw call. Mod layers run on the same extractor and stratum. */
public final class ForgeLayeredDraw implements ForgeLayer {
    public enum LayerOffset { ABOVE, BELOW }
    private static Identifier id(String path) { return Identifier.withDefaultNamespace(path); }
    public static final Identifier VANILLA_ROOT=id("vanilla_root"), PRE_SLEEP_STACK=id("pre_sleep_phase"),
        POST_SLEEP_STACK=id("post_sleep_phase"), HOTBAR_AND_DECOS=id("hotbar"), CAMERA_OVERLAY=id("camera_overlay"),
        CROSSHAIR=id("crosshair"), POTION_EFFECTS=id("potion_effects"), BOSS_OVERLAY=id("boss_overlay"),
        SLEEP_OVERLAY=id("sleep_overlay"), DEMO_OVERLAY=id("demo"), SCOREBOARD=id("scoreboard"),
        HOTBAR_MESSAGE=id("hotbar_message"), TITLE_OVERLAY=id("title"), CHAT_OVERLAY=id("chat_overlay"), TAB_LIST=id("tab_list");

    public static final Identifier CHANGE_STRATUM=id("stratum_change");
    public static final Identifier ITEM_HOTBAR=id("item_hotbar");
    public static final Identifier SPECTATOR_HOTBAR=id("spectator_hotbar");
    public static final Identifier HEALTH_BAR=id("health_bar");
    public static final Identifier VEHICLE_HEALTH=id("vehicle_health");
    public static final Identifier BACKGROUND=id("background");
    public static final Identifier EXPERIENCE_LEVEL=id("experience_level");
    public static final Identifier CONTEXTUAL_INFO=id("contextual_info");
    public static final Identifier SELECTED_ITEM_NAME=id("selected_item_name");
    public static final Identifier SPECTATOR_ACTION=id("spectator_action");
    public static final Identifier DEBUG_OVERLAY=id("debug");
    public static final Identifier SUBTITLE_OVERLAY=id("subtitle");
    private static final BooleanSupplier ALWAYS=()->true;
    private static final class Entry {
        final Identifier key;
        ForgeLayer layer;
        int nativeIndex=-1;
        BooleanSupplier visible=ALWAYS;
        BooleanSupplier useDecorator;
        ForgeLayer decorator;
        Entry(Identifier key,ForgeLayer layer){this.key=key;this.layer=layer;}
    }
    private final Identifier name;
    private final List<Entry> order=new ArrayList<>();
    private final Map<Identifier,Entry> entries=new LinkedHashMap<>();
    private ForgeLayeredDraw parent;
    private boolean sealed;
    private record NativeCall(boolean bar,int index) {}
    private static final ThreadLocal<NativeCall> direct=new ThreadLocal<>();
    private static final class NativeAccess {
        static final java.lang.invoke.MethodHandle HOT;
        static{try{
            var hud=net.minecraft.client.gui.Hud.class;
            HOT=java.lang.invoke.MethodHandles.privateLookupIn(hud,java.lang.invoke.MethodHandles.lookup())
              .findVirtual(hud,"extractHotbarAndDecorations",java.lang.invoke.MethodType.methodType(void.class,GuiGraphicsExtractor.class,DeltaTracker.class));
        }catch(ReflectiveOperationException failure){throw new ExceptionInInitializerError(failure);}}
    }
    private void invokeNative(int nativeIndex,GuiGraphicsExtractor graphics,DeltaTracker tick){
        var old=direct.get();boolean bar=this==hotbar;direct.set(new NativeCall(bar,nativeIndex));
        try{
            var hud=net.minecraft.client.Minecraft.getInstance().gui.hud;
            if(bar)NativeAccess.HOT.invokeExact(hud,graphics,tick);else hud.extractRenderState(graphics,tick);
        }catch(RuntimeException|Error failure){throw failure;}catch(Throwable failure){throw new IllegalStateException(failure);}
        finally{if(old==null)direct.remove();else direct.set(old);}
    }
    public static boolean directCall(){return direct.get()!=null;}

    private static ForgeLayeredDraw root,hotbar;
    private static Step[] mainSteps,hotbarSteps;
    public ForgeLayeredDraw(Identifier name){this.name=Objects.requireNonNull(name);}
    public Identifier getName(){return name;}
    private void editable(){if(sealed)throw new IllegalStateException("HUD layer order is already resolved");}
    public Optional<ForgeLayeredDraw> locateStack(Identifier target){
        if(name.equals(target))return Optional.of(this);
        for(var e:order)if(e.layer instanceof ForgeLayeredDraw child){
            if(e.key.equals(target))return Optional.of(child);
            var hit=child.locateStack(target);if(hit.isPresent())return hit;
        }
        return Optional.empty();
    }
    public ForgeLayeredDraw getChild(Identifier id){var e=entries.get(id);return e!=null && e.layer instanceof ForgeLayeredDraw child?child:null;}
    public ForgeLayer getLayer(Identifier id){var e=entries.get(id);return e==null?null:e.nativeIndex<0?e.layer:(g,t)->invokeNative(e.nativeIndex,g,t);}
    private ForgeLayeredDraw within(Identifier where){return locateStack(where).orElseThrow(()->new IllegalArgumentException("Unknown HUD stack "+where));}
    private Entry insert(Identifier id,ForgeLayer layer,int position){
        editable();Objects.requireNonNull(id);
        if(entries.containsKey(id))throw new IllegalArgumentException("Duplicate HUD layer "+id);
        if(layer instanceof ForgeLayeredDraw child){
            if(child.sealed || child.parent!=null)throw new IllegalArgumentException("HUD child already attached "+child.name);
            for(var node=this;node!=null;node=node.parent)if(node==child)throw new IllegalArgumentException("Cyclic HUD stack "+id);
            child.parent=this;
        }
        var e=new Entry(id,layer);entries.put(id,e);order.add(position,e);return e;
    }
    private int index(Identifier id){return order.indexOf(Objects.requireNonNull(entries.get(id),"Unknown HUD layer "+id));}
    public ForgeLayeredDraw add(Identifier id,ForgeLayer layer){insert(id,Objects.requireNonNull(layer),order.size());return this;}
    public ForgeLayeredDraw add(Identifier id,ForgeLayeredDraw sub){return add(id,(ForgeLayer)sub);}
    public ForgeLayeredDraw add(Identifier id,ForgeLayeredDraw sub,BooleanSupplier condition){return addWithCondition(id,sub,condition);}
    public ForgeLayeredDraw add(Identifier stack,Identifier id,ForgeLayer layer){within(stack).add(id,layer);return this;}
    public ForgeLayeredDraw addAbove(Identifier id,Identifier anchor,ForgeLayer layer){insert(id,Objects.requireNonNull(layer),index(anchor)+1);return this;}
    public ForgeLayeredDraw addBelow(Identifier id,Identifier anchor,ForgeLayer layer){insert(id,Objects.requireNonNull(layer),index(anchor));return this;}
    public ForgeLayeredDraw addAbove(Identifier stack,Identifier id,Identifier anchor,ForgeLayer layer){within(stack).addAbove(id,anchor,layer);return this;}
    public ForgeLayeredDraw addBelow(Identifier stack,Identifier id,Identifier anchor,ForgeLayer layer){within(stack).addBelow(id,anchor,layer);return this;}
    public ForgeLayeredDraw move(Identifier id,Identifier destination,LayerOffset offset){
        editable();Objects.requireNonNull(offset);
        if(!entries.containsKey(id)||!entries.containsKey(destination)){
            System.getLogger("mc.unity.hud").log(System.Logger.Level.WARNING,"Cannot move "+id+" next to "+destination+" inside "+name);return this;
        }
        if(!id.equals(destination)){int from=index(id);index(destination);var e=order.remove(from);order.add(index(destination)+(offset==LayerOffset.ABOVE?1:0),e);}return this;
    }
    public ForgeLayeredDraw putAbove(Identifier stack,Identifier id,Identifier target){within(stack).move(id,target,LayerOffset.ABOVE);return this;}
    public ForgeLayeredDraw putBelow(Identifier stack,Identifier id,Identifier target){within(stack).move(id,target,LayerOffset.BELOW);return this;}
    public ForgeLayeredDraw remove(Identifier id){editable();var e=entries.remove(id);if(e!=null){order.remove(e);if(e.layer instanceof ForgeLayeredDraw child)child.parent=null;}return this;}
    public ForgeLayeredDraw replace(Identifier stack,Identifier id,ForgeLayer layer){
        var node=within(stack);int index=node.index(id);var old=node.order.get(index);node.remove(id);node.insert(id,layer,index).visible=old.visible;return this;
    }
    /** Keep native dispatch on the fast path until an event or extension actually needs this anchor. */
    public void unityDecorate(Identifier id,BooleanSupplier active,ForgeLayer decorator) {
        editable();
        Entry entry=entries.get(id);
        if(entry==null) {
            // A Forge listener removed this anchor. Preserve independently registered children.
            entry=insert(id,(g,t)->{},order.size());
        }
        entry.useDecorator=active;
        entry.decorator=decorator;
    }
    public ForgeLayeredDraw addConditionTo(Identifier id,BooleanSupplier condition){
        editable();var e=order.get(index(id));var prior=e.visible;e.visible=()->prior.getAsBoolean() && condition.getAsBoolean();return this;
    }
    public ForgeLayeredDraw addConditionTo(Identifier stack,Identifier id,BooleanSupplier test){within(stack).addConditionTo(id,test);return this;}
    public ForgeLayeredDraw addWithCondition(Identifier id,ForgeLayer layer,BooleanSupplier test){return add(id,layer).addConditionTo(id,test);}
    public ForgeLayeredDraw addWithCondition(Identifier stack,Identifier id,ForgeLayer layer,BooleanSupplier test){within(stack).addWithCondition(id,layer,test);return this;}
    private void nativeLayer(Identifier id,int index){insert(id,null,order.size()).nativeIndex=index;}
    public void extract(GuiGraphicsExtractor g,DeltaTracker d){for(var e:order)if(e.visible.getAsBoolean() && e.layer!=null)e.layer.extract(g,d);}
    private record Step(Entry entry,int end){}
    private static void bake(ForgeLayeredDraw stack,List<Step> out){
        stack.sealed=true;
        for(var e:stack.order){
            int at=out.size();out.add(new Step(e,-1));
            if(e.layer instanceof ForgeLayeredDraw child && e.nativeIndex<0){bake(child,out);out.set(at,new Step(e,out.size()));}
        }
    }
    private static void initialize(){
        root=new ForgeLayeredDraw(VANILLA_ROOT);hotbar=new ForgeLayeredDraw(HOTBAR_AND_DECOS);
        var pre=new ForgeLayeredDraw(PRE_SLEEP_STACK);var post=new ForgeLayeredDraw(POST_SLEEP_STACK);
        var hud=net.minecraft.client.Minecraft.getInstance().gui.hud;
        root.add(PRE_SLEEP_STACK,pre,()->!hud.isHidden());root.nativeLayer(SLEEP_OVERLAY,6);
        root.add(POST_SLEEP_STACK,post,()->!hud.isHidden());root.nativeLayer(SUBTITLE_OVERLAY,14);root.addConditionTo(SUBTITLE_OVERLAY,hud::isHidden);
        pre.nativeLayer(CAMERA_OVERLAY,0);pre.nativeLayer(CROSSHAIR,1);pre.nativeLayer(CHANGE_STRATUM,2);
        pre.add(HOTBAR_AND_DECOS,hotbar);pre.entries.get(HOTBAR_AND_DECOS).nativeIndex=3;
        pre.nativeLayer(POTION_EFFECTS,4);pre.nativeLayer(BOSS_OVERLAY,5);
        Identifier[] late={DEMO_OVERLAY,SCOREBOARD,HOTBAR_MESSAGE,TITLE_OVERLAY,CHAT_OVERLAY,TAB_LIST,SUBTITLE_OVERLAY};
        for(int i=0;i<late.length;i++)post.nativeLayer(late[i],7+i);
        Identifier[] bar={SPECTATOR_HOTBAR,ITEM_HOTBAR,HEALTH_BAR,VEHICLE_HEALTH,BACKGROUND,EXPERIENCE_LEVEL,CONTEXTUAL_INFO,SELECTED_ITEM_NAME,SPECTATOR_ACTION};
        for(int i=0;i<bar.length;i++)hotbar.nativeLayer(bar[i],i);
        AddGuiOverlayLayersEvent.BUS.post(new AddGuiOverlayLayersEvent(root));
        mc.unity.client.NeoHud.register(root,pre,hotbar,post);
        var steps=new ArrayList<Step>();bake(root,steps);mainSteps=steps.toArray(Step[]::new);
        steps.clear();bake(hotbar,steps);hotbarSteps=steps.toArray(Step[]::new);
    }
    public static void reset(){mc.unity.client.NeoHud.clear();root=null;hotbar=null;mainSteps=null;hotbarSteps=null;((mc.unity.adapter.forge.CommandBus<?>)AddGuiOverlayLayersEvent.BUS).clear();}
    public static final class Frame {
        private final Step[] steps;private int position;private int single=-1;
        private Frame(Step[] steps){this.steps=steps;}
        public int next(GuiGraphicsExtractor g,DeltaTracker t){
            if(steps==null){int idx=single;single=-1;return idx;}
            while(position<steps.length){
                var step=steps[position++];var e=step.entry;
                if(!e.visible.getAsBoolean()){if(step.end>=0)position=step.end;continue;}
                if(e.useDecorator!=null && e.useDecorator.getAsBoolean()){
                    e.decorator.extract(g,t);
                    if(step.end>=0)position=step.end;
                    continue;
                }
                if(e.nativeIndex>=0)return e.nativeIndex;
                if(step.end<0)e.layer.extract(g,t);
            }
            return -1;
        }
    }
    public static Frame frame(boolean bar){var immediate=direct.get();if(immediate!=null && immediate.bar==bar){var f=new Frame(null);f.single=immediate.index;return f;}if(mainSteps==null)initialize();return new Frame(bar?hotbarSteps:mainSteps);}
}
