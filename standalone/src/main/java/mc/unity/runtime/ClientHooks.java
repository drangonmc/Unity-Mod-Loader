package mc.unity.runtime;

import java.nio.file.Path;
import java.util.List;
import mc.unity.api.ClientTickMod;
import mc.unity.loader.NativeLoader;

public final class ClientHooks {
    private static List<ClientTickMod> callbacks = List.of();
    public static void initialize(Path game) throws Exception {
        if (java.nio.file.Files.exists(game.resolve(".unity-client.sha256")))
            throw new IllegalStateException(
                "Choose a standalone client directory, separate from the compatibility client.");
        if (cleanup != null)
            throw new IllegalStateException("Client session already open");
        setup = false;
        var mods = NativeLoader.open(game,"client",new NativeLoader.Loaded("world-marker",new WorldMarker()));
        Platforms forge;
        try {
            forge = Platforms.open(game, mods.mods().stream().map(NativeLoader.Loaded::id).toList(), "CLIENT");
        } catch (Exception | LinkageError failure) {
            try {
                mods.close();
            } catch (Exception e) {
                failure.addSuppressed(e);
            }
            throw failure;
        }
        cleanup = () -> {
            ((mc.unity.adapter.forge.CommandBus<?>)net.minecraftforge.client.event.InputEvent.Key.BUS).clear();
            net.minecraftforge.client.event.ScreenEvent.Render.clear();
            ((mc.unity.adapter.forge.CancelBus<?>)net.minecraftforge.client.event.ScreenEvent.Opening.BUS).clear();
            ((mc.unity.adapter.forge.CancelBus<?>)net.minecraftforge.client.event.ScreenEvent.Init.Pre.BUS).clear();
            ((mc.unity.adapter.forge.CommandBus<?>)net.minecraftforge.client.event.ScreenEvent.Init.Post.BUS).clear();
            ((mc.unity.adapter.forge.CommandBus<?>)net.minecraftforge.client.event.RegisterClientCommandsEvent.BUS).clear();
            ((mc.unity.adapter.forge.CommandBus<?>)net.minecraftforge.client.event.RegisterParticleProvidersEvent.BUS).clear();
            mc.unity.client.ForgeClientEvents.clear();
            net.minecraftforge.client.gui.overlay.ForgeLayeredDraw.reset();
            ((mc.unity.adapter.forge.CommandBus<?>)net.minecraftforge.client.event.RegisterClientReloadListenersEvent.BUS).clear();
            ((mc.unity.adapter.forge.CancelBus<?>)net.minecraftforge.client.event.RenderNameTagEvent.BUS).clear();
            ((mc.unity.adapter.forge.CancelBus<?>)net.minecraftforge.client.event.InputEvent.MouseButton.Pre.BUS).clear();
            mc.unity.client.ConnectionEvents.clear();
            net.neoforged.neoforge.client.ItemDecoratorHandler.clear();net.neoforged.neoforge.client.extensions.common.ClientExtensionsManager.clear();
            ServerHooks.detachClient();
            mc.unity.client.Renderers.close();
            try {
                mods.close();
            } finally {
                forge.close();
            }
        };
        try {
            ServerHooks.attachClient(mods,forge);
            mc.unity.core.Events.PLAY_REGISTRATION.listen(ignored->mc.unity.client.MachineModels.ready());
            mc.unity.client.ClientEvents.wire();
            mc.unity.client.ClientEvents.bindNetwork();
            callbacks = mods.mods()
                            .stream()
                            .map(NativeLoader.Loaded::mod)
                            .filter(ClientTickMod.class ::isInstance)
                            .map(ClientTickMod.class ::cast)
                            .toList();
            System.out.println(
                "[Unity] Client native mods " + mods.mods().stream().map(NativeLoader.Loaded::id).toList());
        } catch(RuntimeException | Error failure) {
            try {finish();}catch(RuntimeException | Error close){if(failure!=close)failure.addSuppressed(close);}
            throw failure;
        }
    }
    private static AutoCloseable cleanup;
    public static synchronized void finish() {
        if (cleanup == null) return;
        try {
            cleanup.close();
        } catch (Exception e) {
            throw new IllegalStateException("Closing client mods", e);
        } finally {
            cleanup = null;
            pendingResources.remove();
            setup = false;
            callbacks = List.of();
        }
    }
    private static final ThreadLocal<Boolean> pendingResources=new ThreadLocal<>();
    public static void resourceSetupPending(){pendingResources.set(true);}
    public static void resourcesMounted(){
        if(pendingResources.get()==null)return;
        pendingResources.remove();
        setup();
    }
    private static boolean setup;
    public static void setup() {
        if (!setup) {
            setup = true;
            mc.unity.core.Events.CLIENT_SETUP.post(null);
            mc.unity.client.Renderers.setup();
        }
    }
    public static void tick() {
        for (int i = 0; i < callbacks.size(); i++) callbacks.get(i).clientTick();
    }
}
