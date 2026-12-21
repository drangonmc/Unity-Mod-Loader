package mc.unity.adapter.forge;

import java.io.*;
import java.lang.classfile.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.jar.JarFile;
import mc.unity.adapter.common.FmlDescriptor;
import mc.unity.core.*;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/**
 * Discovers original Forge JARs, resolves dependencies and invokes their entry points at registry bootstrap.
 */
public final class ForgeCommands {
    private static final Map<String, List<String>> subscribers = new TreeMap<>();
    public static void subscribe(String id, ClassLoader domain, BusGroup group)
        throws ReflectiveOperationException {
        for (String n : subscribers.getOrDefault(id, List.of())) {
            var type = Class.forName(n, true, domain);
            var spec = type.getAnnotation(net.minecraftforge.fml.common.Mod.EventBusSubscriber.class);
            var lookup =
                java.lang.invoke.MethodHandles.privateLookupIn(type, java.lang.invoke.MethodHandles.lookup());
            if (spec.bus() != net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus.MOD)
                BusGroup.DEFAULT.subscribe(lookup, type, null,
                                           spec.bus() ==
                                               net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus.BOTH);
            if (spec.bus() != net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus.FORGE)
                group.subscribe(lookup, type, null,
                                spec.bus() == net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus.BOTH);
        }
    }
    public static void wire(String side) {
        net.minecraftforge.fml.loading.FMLLoader.setSide(side);
        mc.unity.core.Actions.attach(new ActionAdapter());
        mc.unity.adapter.common.PlaySignals.wire();
        mc.unity.core.Reloads.COLLECT.listen(r -> {
            var bus = net.minecraftforge.event.AddReloadListenerEvent.BUS;
            if (!bus.hasListeners())
                return;
            var e = new net.minecraftforge.event.AddReloadListenerEvent(
                r.resources(), r.resources().fullRegistries().lookup());
            bus.post(e);
            r.listeners().addAll(e.getListeners());
        });
        Events.CHUNK_UNLOAD.listen(chunk->((AttachedCapabilities.Owner)chunk).invalidateCaps());
        Events.CHUNK_LOAD.listen(event->((AttachedCapabilities.Owner)event.chunk()).reviveCaps());
        Events.SERVER_ABOUT_TO_START.listen(GameEvents::about);
        Events.LEVEL_LOAD.listen(level -> GameEvents.level(new net.minecraftforge.event.level.LevelEvent.Load(level),net.minecraftforge.event.level.LevelEvent.Load.BUS));
        Events.LEVEL_UNLOAD.listen(level -> GameEvents.level(new net.minecraftforge.event.level.LevelEvent.Unload(level),net.minecraftforge.event.level.LevelEvent.Unload.BUS));
        Events.CLIENT_LEVEL_LOAD.listen(level -> GameEvents.level(new net.minecraftforge.event.level.LevelEvent.Load(level),net.minecraftforge.event.level.LevelEvent.Load.BUS));
        Events.CLIENT_LEVEL_UNLOAD.listen(level -> GameEvents.level(new net.minecraftforge.event.level.LevelEvent.Unload(level),net.minecraftforge.event.level.LevelEvent.Unload.BUS));
        Events.LEVEL_UNLOAD.listen(level->((AttachedCapabilities.Owner)level).invalidateCaps());
        Events.CLIENT_LEVEL_UNLOAD.listen(level->((AttachedCapabilities.Owner)level).invalidateCaps());
        Events.LEVEL_SAVE.listen(level -> GameEvents.level(new net.minecraftforge.event.level.LevelEvent.Save(level),net.minecraftforge.event.level.LevelEvent.Save.BUS));
        Events.SERVER_STARTING.listen(GameEvents::starting);
        Events.SERVER_STARTED.listen(GameEvents::started);
        Events.SERVER_STOPPING.listen(GameEvents::stopping);
        Events.SERVER_STOPPED.listen(GameEvents::stopped);
        Events.SERVER_TICK_PRE.listen(GameEvents::tickPre);
        Events.SERVER_TICK_POST.listen(GameEvents::tickPost);
        Events.CLIENT_TICK_PRE.listen(v -> GameEvents.clientPre());
        Events.CLIENT_TICK_POST.listen(v -> GameEvents.clientPost());
        Events.ENTITY_JOIN.listen(e->{
            var bus=(CancelBus<net.minecraftforge.event.entity.EntityJoinLevelEvent>)net.minecraftforge.event.entity.EntityJoinLevelEvent.BUS;
            if(bus.hasListeners()) e.cancelled=bus.post(new net.minecraftforge.event.entity.EntityJoinLevelEvent(e.entity,e.entity.level(),e.loaded),e.cancelled);
        });
        Events.ENTITY_LEFT.listen(e->{
            var bus=(CommandBus<net.minecraftforge.event.entity.EntityLeaveLevelEvent>)net.minecraftforge.event.entity.EntityLeaveLevelEvent.BUS;
            if(!bus.empty())bus.dispatch(new net.minecraftforge.event.entity.EntityLeaveLevelEvent(e,e.level()));
        });
        Events.TOOLTIP.listen(e->{
            var bus=(CommandBus<net.minecraftforge.event.entity.player.ItemTooltipEvent>)net.minecraftforge.event.entity.player.ItemTooltipEvent.BUS;
            if(!bus.empty())bus.dispatch(new net.minecraftforge.event.entity.player.ItemTooltipEvent(e.stack(),e.player(),e.lines(),e.flag(),e.context(),
                e.stack().getOrDefault(net.minecraft.core.component.DataComponents.TOOLTIP_DISPLAY,net.minecraft.world.item.component.TooltipDisplay.DEFAULT)));
        });
        Events.START_TRACKING.listen(e->GameEvents.tracking(e,true));
        Events.STOP_TRACKING.listen(e->GameEvents.tracking(e,false));
        Events.RESTORED.listen(r->{var bus=net.minecraftforge.event.entity.player.PlayerEvent.Clone.BUS;if(bus.hasListeners())bus.post(new net.minecraftforge.event.entity.player.PlayerEvent.Clone(r.player(),r.old(),!r.alive()));});
        Events.PLAYER_LOGIN.listen(GameEvents::joined);
        Events.PLAYER_LOGOUT.listen(GameEvents::left);
        Events.CREATIVE.listen(
            e -> net.minecraftforge.event.BuildCreativeModeTabContentsEvent.post(e.tab(), e.output()));
        Events.COMMANDS.listen(
            e
            -> CommandBus.INSTANCE.dispatch(new net.minecraftforge.event.RegisterCommandsEvent(
                e.dispatcher(), e.selection(), e.context())));
    }
    public static mc.unity.adapter.Entry read(Path file, String side, List<ClassModel> annotated,
                                              FmlDescriptor.Meta metaInfo, boolean singleMod)
        throws IOException {
        String id = metaInfo.id();
        String entry = null;
        boolean declaredInactive = false;
        for (var model : annotated) {
            boolean otherSide = mc.unity.adapter.common.SidedClasses.outside(
                model, mc.unity.adapter.Entry.Kind.FORGE, side.equals("CLIENT"));
            var annotations = model.findAttribute(Attributes.runtimeVisibleAnnotations());
            if (annotations.isEmpty())
                continue;
            for (var annotation : annotations.get().annotations())
                if (annotation.className().equalsString(
                        "Lnet/minecraftforge/fml/common/Mod$EventBusSubscriber;")) {
                    boolean enabled = true;
                    if (!singleMod && annotation.elements().stream().noneMatch(
                                          el
                                          -> el.name().equalsString("modid") &&
                                                 el.value() instanceof AnnotationValue.OfString v &&
                                                 !v.stringValue().isEmpty()))
                        throw new IOException("Ambiguous unqualified event subscriber in multi-mod JAR: " +
                                              model.thisClass().asInternalName());
                    for (var el : annotation.elements()) {
                        if (el.name().equalsString("modid") &&
                            el.value() instanceof AnnotationValue.OfString value &&
                            !value.stringValue().isEmpty() && !value.stringValue().equals(id))
                            enabled = false;
                        if (el.name().equalsString("value") && el.value() instanceof
                                                                   AnnotationValue.OfArray arr)
                            enabled &= arr.values().stream().anyMatch(
                                v
                                -> v instanceof AnnotationValue.OfEnum en &&
                                       en.constantName().equalsString(
                                           side.equals("CLIENT") ? "CLIENT" : "DEDICATED_SERVER"));
                    }
                    if (enabled && !otherSide)
                        subscribers.computeIfAbsent(id, k -> new ArrayList<>())
                            .add(model.thisClass().asInternalName().replace('/', '.'));
                }
            for (var a : annotations.get().annotations())
                if (a.className().equalsString("Lnet/minecraftforge/fml/common/Mod;")) {
                    boolean matches = a.elements().stream().anyMatch(
                        e
                        -> e.name().equalsString("value") &&
                               e.value() instanceof AnnotationValue.OfString v && v.stringValue().equals(id));
                    if (!matches)
                        continue;
                    if (otherSide) {
                        declaredInactive = true;
                        continue;
                    }
                    if (entry != null)
                        throw new IOException(
                            "Forge annotation and descriptor disagree or entry is ambiguous: " + id);
                    entry = model.thisClass().asInternalName().replace('/', '.');
                }
        }
        if (entry == null && !declaredInactive)
            throw new IOException("Missing @Mod entry: " + id);
        return new mc.unity.adapter.Entry(id, metaInfo.version(), entry == null ? List.of() : List.of(entry),
                                          mc.unity.adapter.Entry.Kind.FORGE, file, metaInfo.dependencies());
    }
    public static void clear() {
        subscribers.clear();
        net.minecraftforge.registries.DataPackRegistryEvent.NewRegistry.clear();
        net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent.clear();
        ((CommandBus<?>)net.minecraftforge.registries.NewRegistryEvent.BUS).clear();
        ((CommandBus<?>)net.minecraftforge.event.entity.player.ItemTooltipEvent.BUS).clear();
        net.minecraftforge.fml.event.lifecycle.FMLConstructModEvent.clear();
        GameEvents.clear();
        mc.unity.adapter.common.PlaySignals.clear();
        ActionAdapter.clear();
        CommandBus.INSTANCE.clear();
        ((CommandBus<?>)net.minecraftforge.event.TickEvent.PlayerTickEvent.Pre.BUS).clear();
        ((CommandBus<?>)net.minecraftforge.event.TickEvent.PlayerTickEvent.Post.BUS).clear();
        for(var bus:java.util.List.of(net.minecraftforge.server.permission.events.PermissionGatherEvent.BUS,net.minecraftforge.server.permission.events.PermissionGatherEvent.Handler.BUS,net.minecraftforge.server.permission.events.PermissionGatherEvent.Nodes.BUS))((CommandBus<?>)bus).clear();
        ((CommandBus<?>)net.minecraftforge.event.entity.player.PlayerEvent.Clone.BUS).clear();
        ((CancelBus<?>)net.minecraftforge.event.entity.player.PermissionsChangedEvent.BUS).clear();
        ((CancelBus<?>)net.minecraftforge.event.ItemStackedOnOtherEvent.BUS).clear();
        ((CancelBus<?>)net.minecraftforge.event.entity.player.EntityItemPickupEvent.BUS).clear();
        net.minecraftforge.event.BuildCreativeModeTabContentsEvent.clear();
        net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent.clear();
        net.minecraftforge.fml.event.lifecycle.FMLDedicatedServerSetupEvent.clear();net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent.clear();
    }
}
