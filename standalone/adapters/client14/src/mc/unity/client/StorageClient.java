package mc.unity.client;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import mc.unity.runtime.Platforms;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.renderer.RenderPipelines;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
public final class StorageClient {
    public static CompletableFuture<ModelBakery.BakingResult> baked(CompletableFuture<ModelBakery.BakingResult> future, ModelBakery bakery,net.minecraft.client.resources.model.sprite.MaterialBaker materials) {
        return future.thenApply(old -> {
            var result=new ModelBakery.BakingResult(old.missingModels(),new IdentityHashMap<>(old.blockStateModels()),new HashMap<>(old.itemStackModels()),new HashMap<>(old.itemProperties()));
            Platforms.clientModEvent(new ModelEvent.ModifyBakingResult(result,id->materials.get(new net.minecraft.client.resources.model.sprite.Material(id),()->"Unity model event").sprite(),bakery));var forge=net.minecraftforge.client.event.ModelEvent.ModifyBakingResult.BUS;
            if(forge.hasListeners())forge.post(new net.minecraftforge.client.event.ModelEvent.ModifyBakingResult(bakery,result));
            return result;
        });
    }
    public static void tints(List<?> sources,it.unimi.dsi.fastutil.ints.IntList values,net.minecraft.client.renderer.block.BlockAndTintGetter level,
            net.minecraft.world.level.block.state.BlockState state,net.minecraft.core.BlockPos pos) {
        if(!sources.isEmpty())return;
        net.neoforged.neoforge.client.extensions.common.IClientBlockExtensions.of(state).collectDynamicTintValues(state,level,pos,values);
        if(values.isEmpty() && !mc.unity.adapter.fabric.LoaderView.upstream()){
            var factory=net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry.getFactory(state);
            if(factory!=null)factory.collect(state,level,pos,values);
        }
        for(int i=0;i<values.size();i++)sources.add(null);
    }
    public static void redraw(net.minecraft.world.level.block.entity.BlockEntity tile) {
        var world=tile.getLevel();if(world!=null && world.isClientSide()){
            var state=tile.getBlockState();world.sendBlockUpdated(tile.getBlockPos(),state,state,8);
        }
    }
    public static void extensions() {
        net.neoforged.neoforge.client.extensions.common.ClientExtensionsManager.init();
        try {
            var method=java.lang.invoke.MethodHandles.privateLookupIn(RenderPipelines.class,java.lang.invoke.MethodHandles.lookup())
                .findStatic(RenderPipelines.class,"register",java.lang.invoke.MethodType.methodType(RenderPipeline.class,RenderPipeline.class));
            Platforms.clientModEvent(new RegisterRenderPipelinesEvent(pipeline -> {
                try{RenderPipeline registered=(RenderPipeline)method.invokeExact(pipeline);}catch(Throwable e){throw new IllegalStateException(e);}
            }));
        } catch(ReflectiveOperationException e){throw new IllegalStateException("Minecraft render pipeline registration",e);}
    }
}
