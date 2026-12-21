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
    public interface Renderer {
        Component unityName(net.minecraft.world.entity.Entity entity);
        boolean unityShowName(net.minecraft.world.entity.Entity entity,double distance);
    }
    public static RenderNameTagEvent.CanRender query(EntityRenderer<?,?> renderer,net.minecraft.world.entity.Entity entity,EntityRenderState state,float partial){
        if(!mc.unity.adapter.neoforge.NeoBus.clientEvent(RenderNameTagEvent.CanRender.class))return null;
        return NeoForge.EVENT_BUS.post(new RenderNameTagEvent.CanRender(entity,state,((Renderer)renderer).unityName(entity),renderer,partial));
    }
    public static boolean visible(RenderNameTagEvent.CanRender event,EntityRenderer<?,?> renderer,net.minecraft.world.entity.Entity entity,EntityRenderState state,double range){
        if(event!=null && event.canRender()!=net.minecraft.util.TriState.DEFAULT)return event.canRender()==net.minecraft.util.TriState.TRUE;
        return state.distanceToCameraSq<net.minecraft.util.Mth.square(range) && ((Renderer)renderer).unityShowName(entity,state.distanceToCameraSq);
    }
    public static Component text(EntityRenderer<?,?> renderer,net.minecraft.world.entity.Entity entity,RenderNameTagEvent.CanRender event){
        return event==null?((Renderer)renderer).unityName(entity):event.getContent();
    }
    public interface Frame {float unityNamePartialTick();}
    public static void submit(SubmitNodeCollector nodes,PoseStack pose,Vec3 offset,int y,Component text,boolean seeThrough,int light,CameraRenderState camera,EntityRenderer<?,?> renderer,EntityRenderState state){
        if(mc.unity.adapter.neoforge.NeoBus.clientEvent(RenderNameTagEvent.DoRender.class)){
            var event=new RenderNameTagEvent.DoRender(state,text,renderer,pose,nodes,camera,((Frame)state).unityNamePartialTick());
            if(NeoForge.EVENT_BUS.post(event).isCanceled())return;
        }
        nodes.submitNameTag(pose,offset,y,text,seeThrough,light,camera);
    }
}
