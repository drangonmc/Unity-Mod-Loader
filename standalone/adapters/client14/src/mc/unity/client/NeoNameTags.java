package mc.unity.client;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.common.NeoForge;
public final class NeoNameTags {
    public interface Frame {float unityNamePartialTick();}
    public static void submit(SubmitNodeCollector nodes,PoseStack pose,Vec3 offset,int y,Component text,boolean seeThrough,int light,CameraRenderState camera,EntityRenderer<?,?> renderer,EntityRenderState state){
        if(mc.unity.adapter.neoforge.NeoBus.clientEvent(RenderNameTagEvent.DoRender.class)){
            var event=new RenderNameTagEvent.DoRender(state,text,renderer,pose,nodes,camera,((Frame)state).unityNamePartialTick());
            if(NeoForge.EVENT_BUS.post(event).isCanceled())return;
        }
        nodes.submitNameTag(pose,offset,y,text,seeThrough,light,camera);
    }
}
