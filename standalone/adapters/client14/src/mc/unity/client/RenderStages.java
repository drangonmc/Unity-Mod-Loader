package mc.unity.client;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import mc.unity.adapter.neoforge.NeoBus;
import org.joml.Matrix4fc;

public final class RenderStages {
    public interface Frame { Matrix4fc unityView();LevelRenderState unityFrame(); }
    public static void post(LevelRenderer renderer,int stage){
        var frame=(Frame)renderer;
        var state=frame.unityFrame();var matrix=frame.unityView();
        var kinds=Types.KINDS;
        if(!NeoBus.clientEvent(kinds[stage]))return;
        var sections=MachineModels.sections(renderer.visibleSections());
        var event=switch(stage){
            case 0->new RenderLevelStageEvent.AfterSky(renderer,state,null,matrix,sections);
            case 1->new RenderLevelStageEvent.AfterOpaqueBlocks(renderer,state,null,matrix,sections);
            case 2->new RenderLevelStageEvent.AfterOpaqueFeatures(renderer,state,null,matrix,sections);
            case 3->new RenderLevelStageEvent.AfterTranslucentFeatures(renderer,state,null,matrix,sections);
            case 4->new RenderLevelStageEvent.AfterTranslucentBlocks(renderer,state,null,matrix,sections);
            case 5->new RenderLevelStageEvent.AfterTranslucentParticles(renderer,state,null,matrix,sections);
            case 6->new RenderLevelStageEvent.AfterWeather(renderer,state,null,matrix,sections);
            case 7->new RenderLevelStageEvent.AfterLevel(renderer,state,null,matrix,sections);
            default->throw new IllegalArgumentException("Render stage "+stage);
        };NeoForge.EVENT_BUS.post(event);
    }
    private static final class Types {
        static final Class<?>[] KINDS={RenderLevelStageEvent.AfterSky.class,RenderLevelStageEvent.AfterOpaqueBlocks.class,RenderLevelStageEvent.AfterOpaqueFeatures.class,RenderLevelStageEvent.AfterTranslucentFeatures.class,RenderLevelStageEvent.AfterTranslucentBlocks.class,RenderLevelStageEvent.AfterTranslucentParticles.class,RenderLevelStageEvent.AfterWeather.class,RenderLevelStageEvent.AfterLevel.class};
    }
    public static void end(){post(net.minecraft.client.Minecraft.getInstance().levelRenderer,7);}
}
