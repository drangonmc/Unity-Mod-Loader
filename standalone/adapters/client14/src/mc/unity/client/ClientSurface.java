package mc.unity.client;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.brigadier.CommandDispatcher;
import mc.unity.adapter.neoforge.NeoBus;
import net.minecraft.client.*;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.client.multiplayer.*;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.commands.CommandBuildContext;
import net.neoforged.neoforge.client.ClientCommandHandler;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;

public final class ClientSurface {
    public static CommandDispatcher<ClientSuggestionProvider> commands(CommandDispatcher<ClientSuggestionProvider> vanilla,ClientPacketListener owner){
        if(net.minecraftforge.client.event.RegisterClientCommandsEvent.BUS.hasListeners())
            vanilla=net.minecraftforge.client.ClientCommandHandler.mergeServerCommands(vanilla,CommandBuildContext.simple(owner.registryAccess(),owner.enabledFeatures()));
        if(!NeoBus.clientEvent(RegisterClientCommandsEvent.class))return vanilla;
        return ClientCommandHandler.mergeServerCommands(vanilla,CommandBuildContext.simple(owner.registryAccess(),owner.enabledFeatures()));
    }
    private static final ClassValue<Boolean> contextual = new ClassValue<>(){
        protected Boolean computeValue(Class<?> type){
            try{return type.getMethod("collectParts",net.minecraft.util.RandomSource.class,java.util.List.class,net.minecraftforge.client.model.data.ModelData.class).getDeclaringClass()!=net.minecraft.client.renderer.block.dispatch.BlockStateModel.class ||
                    type.getMethod("collectParts",net.minecraft.client.renderer.block.BlockAndTintGetter.class,net.minecraft.core.BlockPos.class,
                    net.minecraft.world.level.block.state.BlockState.class,net.minecraft.util.RandomSource.class,java.util.List.class).getDeclaringClass()!=net.minecraft.client.renderer.block.dispatch.BlockStateModel.class;}
            catch(NoSuchMethodException failure){throw new IllegalStateException("Missing contextual model ABI",failure);}
        }
    };
    private static final ClassValue<Boolean> contextualWorld=new ClassValue<>(){
        protected Boolean computeValue(Class<?> type){
            try{return type.getMethod("collectParts",net.minecraft.client.renderer.block.BlockAndTintGetter.class,
                net.minecraft.core.BlockPos.class,net.minecraft.world.level.block.state.BlockState.class,
                net.minecraft.util.RandomSource.class,java.util.List.class).getDeclaringClass()!=net.minecraft.client.renderer.block.dispatch.BlockStateModel.class;}
            catch(NoSuchMethodException failure){throw new IllegalStateException("Missing world model overload",failure);}
        }
    };
    public static boolean contextualWorld(net.minecraft.client.renderer.block.dispatch.BlockStateModel model){
        return contextualWorld.get(model.getClass());
    }
    public static net.minecraftforge.client.model.data.ModelData modelData(net.minecraft.client.renderer.block.dispatch.BlockStateModel model,
            net.minecraft.client.renderer.block.BlockAndTintGetter world,net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state){
        var manager=((net.minecraftforge.client.model.data.ModelDataManager.World)world).getModelDataManager();
        var data=manager==null?net.minecraftforge.client.model.data.ModelData.EMPTY:manager.getAtOrEmpty(pos);
        return ((net.minecraftforge.client.extensions.IForgeBlockStateModel)model).getModelData(world,pos,state,data);
    }
    public static boolean contextual(net.minecraft.client.renderer.block.dispatch.BlockStateModel model){return contextual.get(model.getClass());}
    public static void collect(net.minecraft.client.renderer.block.dispatch.BlockStateModel model,
                               net.minecraft.client.renderer.block.BlockAndTintGetter world,net.minecraft.core.BlockPos pos,
                               net.minecraft.world.level.block.state.BlockState state,net.minecraft.util.RandomSource random,
                               java.util.List<net.minecraft.client.renderer.block.dispatch.BlockStateModelPart> parts) {
        var ext=(net.minecraftforge.client.extensions.IForgeBlockStateModel)model;
        ext.collectParts(random,parts,modelData(model,world,pos,state));
    }
    public static void particles(net.minecraft.client.particle.ParticleResources resources){
        mc.unity.runtime.Platforms.clientModEvent(new net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent(resources));
        var bus=net.minecraftforge.client.event.RegisterParticleProvidersEvent.BUS;
        if(bus.hasListeners())bus.post(new net.minecraftforge.client.event.RegisterParticleProvidersEvent(resources));
    }
    public static boolean execute(String command){
        if(NeoBus.clientEvent(RegisterClientCommandsEvent.class) && ClientCommandHandler.getDispatcher()!=null && ClientCommandHandler.runCommand(command))return true;
        return net.minecraftforge.client.event.RegisterClientCommandsEvent.BUS.hasListeners() && net.minecraftforge.client.ClientCommandHandler.getDispatcher()!=null && net.minecraftforge.client.ClientCommandHandler.runCommand(command);
    }
    public static void key(KeyEvent key,int action){
        if(NeoBus.clientEvent(InputEvent.class)||NeoBus.clientEvent(InputEvent.Key.class))NeoForge.EVENT_BUS.post(new InputEvent.Key(key,action));
    }
    public static boolean guiPre(GuiGraphicsExtractor g,DeltaTracker d){
        return !net.minecraftforge.client.gui.overlay.ForgeLayeredDraw.directCall() && (NeoBus.clientEvent(RenderGuiEvent.class)||NeoBus.clientEvent(RenderGuiEvent.Pre.class)) && NeoForge.EVENT_BUS.post(new RenderGuiEvent.Pre(g,d)).isCanceled();
    }
    public static void guiPost(GuiGraphicsExtractor g,DeltaTracker d){
        if(!net.minecraftforge.client.gui.overlay.ForgeLayeredDraw.directCall() && (NeoBus.clientEvent(RenderGuiEvent.class)||NeoBus.clientEvent(RenderGuiEvent.Post.class)))NeoForge.EVENT_BUS.post(new RenderGuiEvent.Post(g,d));
    }
    public static boolean preedit(net.minecraft.client.gui.components.events.GuiEventListener target,PreeditEvent e){
        return target instanceof Screen s && ScreenInputs.listening(ScreenEvent.Preedit.Pre.class) && NeoForge.EVENT_BUS.post(new ScreenEvent.Preedit.Pre(s,e)).isCanceled();
    }
    public static void edited(net.minecraft.client.gui.components.events.GuiEventListener target,PreeditEvent e){
        if(target instanceof Screen s && ScreenInputs.listening(ScreenEvent.Preedit.Post.class))NeoForge.EVENT_BUS.post(new ScreenEvent.Preedit.Post(s,e));
    }
    public static ScreenEvent.RenderInventoryMobEffects effects(Screen s,int width,int x){
        if(!ScreenInputs.listening(ScreenEvent.RenderInventoryMobEffects.class))return null;
        return NeoForge.EVENT_BUS.post(new ScreenEvent.RenderInventoryMobEffects(s,width,width<120,x));
    }
    @SuppressWarnings({"unchecked","rawtypes"})
    public static net.minecraftforge.client.event.RenderNameTagEvent nameTag(EntityRenderState state,EntityRenderer renderer,PoseStack poses,SubmitNodeCollector output,CameraRenderState camera){
        var bus=net.minecraftforge.client.event.RenderNameTagEvent.BUS;
        if(!bus.hasListeners())return null;
        var event=new net.minecraftforge.client.event.RenderNameTagEvent(state,renderer,poses,output,camera);
        if(bus.post(event)){event.setContent(null);event.setScoreContent(null);}return event;
    }
}
