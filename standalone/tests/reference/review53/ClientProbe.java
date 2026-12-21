package qa.unity53;
import java.lang.reflect.*;
import java.util.*;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.TriState;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;

public class ClientProbe {
    static Entity subject;static boolean deny,verified;static int query,draw;static final Set<String> stages=new HashSet<>();
    static void install(){
        var bus=NeoForge.EVENT_BUS;
        bus.addListener(ClientChatEvent.class,e->{if(e.getMessage().equals("unity53-cancel")){e.setCanceled(true);System.out.println("U53 CHAT cancelled");}
            else if(e.getMessage().equals("unity53-edit"))e.setMessage("unity53-edited");});
        bus.addListener(RenderLevelStageEvent.class,e->{
            Probe.check(e.getLevelRenderer()!=null&&e.getLevelRenderState()!=null&&e.getModelViewMatrix()!=null,"incomplete stage");
            if(stages.add(e.getClass().getSimpleName()))System.out.println("U53 STAGE "+e.getClass().getSimpleName());
        });
        bus.addListener(RenderNameTagEvent.class,e->{
            if(e instanceof RenderNameTagEvent.CanRender q && q.getEntity()==subject){
                query++;q.setCanRender(deny?TriState.FALSE:TriState.TRUE);q.setContent(Component.literal("Unity53 renamed"));
            }else if(subject!=null&&e instanceof RenderNameTagEvent.DoRender r){
                draw++;Probe.check(r.getContent().getString().equals("Unity53 renamed"),"score sent as a name");r.setCanceled(deny);
            }
        });
        bus.addListener(ClientTickEvent.Post.class,e->{
            var mc=Minecraft.getInstance();
            if(verified||mc.level==null||mc.player==null||mc.getEntityRenderDispatcher().camera==null)return;
            try{
                Probe.riding(mc.level);names(mc);
                var pos=mc.player.blockPosition();var copper=new net.minecraft.world.level.block.entity.ChestBlockEntity(pos,net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
                var manager=(net.minecraftforge.client.model.data.ModelDataManager)mc.level.getClass().getMethod("getModelDataManager").invoke(mc.level);
                manager.requestRefresh(copper);Probe.check(manager.getAtOrEmpty(pos)!=null,"Forge model data");
                var water=net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions.of(net.minecraft.world.level.material.Fluids.WATER);
                Probe.check(water.getTintColor()==0xff3f76e4 && water.getStillTexture().toString().equals("minecraft:block/water_still"),"Forge water presentation");
                var flag=net.neoforged.neoforge.client.ClientTooltipFlag.of(net.minecraft.world.item.TooltipFlag.Default.NORMAL);
                Probe.check(flag instanceof net.neoforged.neoforge.common.extensions.TooltipFlagExtension,"tooltip mixin");
                mc.getConnection().sendChat("unity53-cancel");
                mc.getConnection().sendChat("unity53-edit");
                verified=true;System.out.println("U53 CLIENT passenger=2/1/1 CanRender=2 DoRender=2 score=2 names=1");}
            catch(Exception fail){throw new IllegalStateException(fail);}
        });
    }
    @SuppressWarnings({"unchecked","rawtypes"})
    static void names(Minecraft mc)throws Exception{
        var pig=new Pig(EntityTypes.PIG,mc.level);pig.setPos(mc.player.position().add(200,0,0));
        var renderer=(EntityRenderer)mc.getEntityRenderDispatcher().getRenderer(pig);
        var state=renderer.createRenderState();
        var extract=EntityRenderer.class.getDeclaredMethod("extractNameTags",Entity.class,EntityRenderState.class,float.class,double.class,double.class);extract.setAccessible(true);
        var submit=EntityRenderer.class.getDeclaredMethod("submitNameDisplay",EntityRenderState.class,PoseStack.class,SubmitNodeCollector.class,CameraRenderState.class,int.class);submit.setAccessible(true);
        var text=new ArrayList<String>();var heights=new ArrayList<Float>();
        var sink=Proxy.newProxyInstance(mc.getClass().getClassLoader(),new Class[]{SubmitNodeCollector.class},(o,m,args)->{
            if(m.getName().equals("submitNameTag")){text.add(((Component)args[3]).getString());heights.add(((PoseStack)args[0]).last().pose().m31());return null;}
            throw new UnsupportedOperationException(m.toString());
        });
        subject=pig;
        try{
            deny=false;extract.invoke(renderer,pig,state,.5f,0d,0d);
            Probe.check(query==1&&state.nameTag!=null&&state.nameTag.getString().equals("Unity53 renamed"),"force show/content");
            state.scoreText=Component.literal("Score53");state.nameTagAttachment=Vec3.ZERO;
            submit.invoke(renderer,state,new PoseStack(),sink,new CameraRenderState(),0);
            deny=true;submit.invoke(renderer,state,new PoseStack(),sink,new CameraRenderState(),0);
            extract.invoke(renderer,pig,state,.5f,10000d,0d);
            Probe.check(query==2&&draw==2&&state.nameTag==null&&text.equals(List.of("Score53","Unity53 renamed","Score53"))
              && heights.get(1)>heights.get(0)&&heights.get(0).equals(heights.get(2)),"rows or transform "+text+" "+heights);
        }finally{subject=null;deny=false;}
    }
}
