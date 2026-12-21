package mc.unity.example;

import com.google.gson.JsonObject;
import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.Avatar;
import net.minecraftforge.client.event.ContainerScreenEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.extensions.IRenderStateExtension;
import net.neoforged.neoforge.client.renderstate.*;

/** Enabled only by the external test driver. All counts are callbacks executed in the real render JVM. */
final class ClientEventWitness {
    private static int input,background,foreground,subscriptions,avatars;
    private static final ContextKey<Integer> FRAME=new ContextKey<>(Identifier.parse("test:avatar"));
    static void install(){
        MovementInputUpdateEvent.BUS.addListener(e->{if(e.getInput()!=null && e.getEntity()!=null)input++;});
        ContainerScreenEvent.Render.Background.BUS.addListener(e->{if(e.getContainerScreen()!=null)background++;});
        ContainerScreenEvent.Render.Foreground.BUS.addListener(e->{if(e.getContainerScreen()!=null)foreground++;});
    }
    static void observe(IEventBus bus){
        bus.addListener(RegisterRenderStateModifiersEvent.class,e->{
            subscriptions++;
            e.registerAvatarEntityModifier(new AvatarRenderStateModifier(){
                public <T extends Avatar & ClientAvatarEntity> void accept(T entity,AvatarRenderState state){
                    var data=(IRenderStateExtension)(Object)state;
                    if(data.getRenderData(FRAME)!=null)throw new AssertionError("Stale render frame");
                    data.setRenderData(FRAME,++avatars);
                    if(data.getRenderDataOrThrow(FRAME)!=avatars)throw new AssertionError("Missing render frame");
                }
            });
        });
    }
    static void counts(JsonObject result){
        result.addProperty("input",input);result.addProperty("background",background);
        result.addProperty("foreground",foreground);result.addProperty("renderSubscriptions",subscriptions);
        result.addProperty("avatars",avatars);
    }
    private ClientEventWitness(){}
}
