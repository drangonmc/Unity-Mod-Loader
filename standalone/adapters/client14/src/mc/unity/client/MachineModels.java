package mc.unity.client;

import java.util.*;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.client.IRenderableSection;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.ModList;

public final class MachineModels {
    private static boolean ready;
    private static final Map<Class<?>,Event> pending=new LinkedHashMap<>();
    public static void ready(){
        ready=true;
        pending.values().forEach(mc.unity.runtime.Platforms::clientModEvent);
        pending.clear();
    }
    public static void clear(){ready=false;pending.clear();}
    private static void submit(Event event){
        if(ready)mc.unity.runtime.Platforms.clientModEvent(event);
        else pending.put(event.getClass(),event);
    }
    @SuppressWarnings("unchecked")
    public static void models(ExtraCodecs.LateBoundIdMapper mapper,boolean special) {
        submit(special?new RegisterSpecialModelRendererEvent(mapper):new RegisterItemModelsEvent(mapper));
    }
    @SuppressWarnings("unchecked")
    public static void rangeProperties(ExtraCodecs.LateBoundIdMapper mapper) {
        submit(new RegisterRangeSelectItemModelPropertyEvent(mapper));
    }    @SuppressWarnings("unchecked")
    public static void conditionalProperties(ExtraCodecs.LateBoundIdMapper mapper){
        submit(new RegisterConditionalItemModelPropertyEvent(mapper));
    }
    @SuppressWarnings("unchecked")
    public static void selectProperties(ExtraCodecs.LateBoundIdMapper mapper){submit(new RegisterSelectItemModelPropertyEvent(mapper));}
    public static void blockModels(net.minecraft.client.renderer.block.BuiltInBlockModels.Builder builder){
        mc.unity.runtime.Platforms.clientModEvent(new RegisterBlockModelsEvent(builder));
    }
    public static void extracted(LevelExtractor extractor,LevelRenderState state,ClientLevel level,Camera camera,Frustum frustum,net.minecraft.client.DeltaTracker delta){
        if(mc.unity.adapter.neoforge.NeoBus.clientEvent(ExtractLevelRenderStateEvent.class))
            NeoForge.EVENT_BUS.post(new ExtractLevelRenderStateEvent(extractor,state,level,camera,frustum,delta));
    }
    public static List<net.neoforged.neoforge.client.CustomBlockOutlineRenderer> outline(LevelExtractor extractor,ClientLevel level,BlockPos pos,BlockState state,BlockHitResult hit,
                                  CollisionContext context,boolean translucent,boolean contrast,Camera camera,LevelRenderState renderState){
        if(!mc.unity.adapter.neoforge.NeoBus.clientEvent(ExtractBlockOutlineRenderStateEvent.class))return List.of();
        var event=new ExtractBlockOutlineRenderStateEvent(extractor,level,pos,state,hit,context,translucent,contrast,camera,renderState);
        NeoForge.EVENT_BUS.post(event);
        return event.isCanceled() ? null : List.copyOf(event.getCustomRenderers());
    }
    public interface Outline {
        List<net.neoforged.neoforge.client.CustomBlockOutlineRenderer> customRenderers();
    }
    public static boolean drawOutline(PoseStack pose, SubmitNodeCollector nodes, LevelRenderState level){
        var state=level.blockOutlineRenderState;
        if(state==null)return false;
        boolean suppress=false;
        for(var renderer:((Outline)(Object)state).customRenderers())
            suppress |= renderer.render(state,nodes,pose,level);
        return suppress;
    }
    public static void submit(LevelRenderState state,SubmitNodeCollector collector,PoseStack pose,Iterable<RenderSection> visible) {
        if(!mc.unity.adapter.neoforge.NeoBus.clientEvent(SubmitCustomGeometryEvent.class))return;
        NeoForge.EVENT_BUS.post(new SubmitCustomGeometryEvent(state,collector,pose,sections(visible)));
    }
    static Iterable<IRenderableSection> sections(Iterable<RenderSection> visible){
        return ()->new Iterator<>(){
            final Iterator<RenderSection> it=visible.iterator();
            public boolean hasNext(){return it.hasNext();}
            public IRenderableSection next(){var sec=it.next();return new IRenderableSection(){
                public BlockPos getRenderOrigin(){return sec.getRenderOrigin();}
                public AABB getBoundingBox(){return sec.getBoundingBox();}
                public boolean isEmpty(){return !sec.getSectionMesh().hasRenderableLayers();}
            };}
        };

    }
}
