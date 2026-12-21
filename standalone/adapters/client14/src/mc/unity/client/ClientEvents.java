package mc.unity.client;
import mc.unity.core.Events;
import mc.unity.adapter.fabric.LoaderView;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
public final class ClientEvents {
    public static void bindNetwork() {
        mc.unity.core.PlayNetwork.bindPlayer(() -> net.minecraft.client.Minecraft.getInstance().player);
        mc.unity.core.PlayNetwork.bindClient(() -> {
            var listener = net.minecraft.client.Minecraft.getInstance().getConnection();
            if (listener == null) throw new IllegalStateException("Client is disconnected");
            return listener.getConnection();
        });
    }
    public static void wire() {
        Events.CHUNK_LOAD.listen(change -> {
            if (change.chunk().getLevel() instanceof ClientLevel)
                net.minecraftforge.client.model.data.ModelDataManager.seed(change.chunk());
        });
        Events.CHUNK_UNLOAD.listen(chunk->{if(chunk.getLevel() instanceof net.minecraft.client.multiplayer.ClientLevel local)
            ((net.minecraftforge.client.model.data.ModelDataManager.World)local).getModelDataManager().unload(chunk.getPos());});
        Events.CLIENT_SETUP.listen(v->net.neoforged.neoforge.client.ItemDecoratorHandler.init());
        Events.CLIENT_TICK_PRE.listen(v->{if(mc.unity.adapter.neoforge.NeoBus.clientEvent(net.neoforged.neoforge.client.event.ClientTickEvent.Pre.class) || mc.unity.adapter.neoforge.NeoBus.clientEvent(net.neoforged.neoforge.client.event.ClientTickEvent.class))net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ClientTickEvent.Pre());});
        Events.CLIENT_TICK_POST.listen(v->{if(mc.unity.adapter.neoforge.NeoBus.clientEvent(net.neoforged.neoforge.client.event.ClientTickEvent.Post.class) || mc.unity.adapter.neoforge.NeoBus.clientEvent(net.neoforged.neoforge.client.event.ClientTickEvent.class))net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.ClientTickEvent.Post());});

        if (LoaderView.upstream())
            return;
        Events.CLIENT_TICK_PRE.listen(
            v -> ClientTickEvents.START_CLIENT_TICK.invoker().onStartTick(Minecraft.getInstance()));
        Events.CLIENT_TICK_POST.listen(
            v -> ClientTickEvents.END_CLIENT_TICK.invoker().onEndTick(Minecraft.getInstance()));
    }
    public static void started(Minecraft mc) {
        if (!LoaderView.upstream())
            ClientLifecycleEvents.CLIENT_STARTED.invoker().onClientStarted(mc);
    }
    public static void stopping(Minecraft mc) {
        if (!LoaderView.upstream())
            ClientLifecycleEvents.CLIENT_STOPPING.invoker().onClientStopping(mc);
    }
    public static void levelStart(ClientLevel l) {
        if (!LoaderView.upstream())
            ClientTickEvents.START_LEVEL_TICK.invoker().onStartTick(l);
    }
    public static void levelEnd(ClientLevel l) {
        if (!LoaderView.upstream())
            ClientTickEvents.END_LEVEL_TICK.invoker().onEndTick(l);
    }
}
