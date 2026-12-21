package mc.unity.plugins;

import java.util.*;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.Listener;
import org.bukkit.permissions.Permission;
import org.bukkit.plugin.*;
import org.bukkit.scheduler.*;

final class BukkitViews {
    private static final java.lang.invoke.VarHandle SOURCE, VISIBLE_CHUNKS;
    static {
        try {
            var map=net.minecraft.server.level.ChunkMap.class;
            VISIBLE_CHUNKS=java.lang.invoke.MethodHandles.privateLookupIn(map,java.lang.invoke.MethodHandles.lookup())
                .findVarHandle(map,"visibleChunkMap",it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap.class);
            SOURCE = java.lang.invoke.MethodHandles
                         .privateLookupIn(CommandSourceStack.class, java.lang.invoke.MethodHandles.lookup())
                         .findVarHandle(CommandSourceStack.class, "source",
                                        net.minecraft.commands.CommandSource.class);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }
    final BlockViews blocks = new BlockViews(this);
    private static final Object LEGACY_VISIBILITY=new Object();
    private final Host host;
    private static final class EntityMetadata extends org.bukkit.metadata.MetadataStoreBase<UUID> {
        final boolean player;
        final java.lang.ref.WeakReference<net.minecraft.world.entity.Entity> owner;
        EntityMetadata(net.minecraft.world.entity.Entity entity) { player = entity instanceof ServerPlayer; owner = new java.lang.ref.WeakReference<>(entity); }
        protected String disambiguate(UUID id, String key) { return key; }
    }
    private final Map<UUID, EntityMetadata> metadata = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<ServerLevel, World> worlds = new java.util.concurrent.ConcurrentHashMap<>();
    private int metadataTicks;
    private Object metadata(net.minecraft.world.entity.Entity entity, String method, Object[] args) {
        UUID id = entity.getUUID();
        String key = (String)args[0];
        if (method.equals("setMetadata")) {
            metadata.compute(id,(ignored,previous)->{
                var store = previous == null || previous.owner.get() != entity && !previous.player ? new EntityMetadata(entity) : previous;
                store.setMetadata(id,key,(org.bukkit.metadata.MetadataValue)args[1]);
                return store;
            });
            return null;
        }
        var store = metadata.get(id);
        return switch (method) {
            case "hasMetadata" -> store != null && store.hasMetadata(id,key);
            case "getMetadata" -> store == null ? List.of() : store.getMetadata(id,key);
            case "removeMetadata" -> { if (store != null) store.removeMetadata(id,key,(Plugin)args[1]); yield null; }
            default -> throw new AssertionError(method);
        };
    }
    void close() {
        try {async.close();}finally{
            try{tasks.close();}finally{
                worlds.clear();metadata.clear();displayNames.clear();compassTargets.clear();
                synchronized(this) {
                    playerViews.clear();
                    sourcePermissions.clear();consolePermissions=null;permissions.clear();
                }
            }
        }
    }
    void forget(net.minecraft.world.entity.Entity entity) {
        var store=metadata.get(entity.getUUID());
        if(store!=null && store.owner.get()==entity) metadata.remove(entity.getUUID(),store);
    }
    synchronized void forget(UUID player) {
        metadata.remove(player);displayNames.remove(player);compassTargets.remove(player);
        var removed=playerViews.remove(player);
        if(removed instanceof org.bukkit.craftbukkit.entity.CraftHumanEntity human)human.clearSessionPermissions();

    }
    synchronized void forgetIfCurrent(ServerPlayer p) {
        if (playerViews.get(p.getUUID()) instanceof org.bukkit.craftbukkit.entity.CraftHumanEntity view && view.getHandle()==p)
            forget(p.getUUID());
    }
    void forget(ServerLevel world) {
        worlds.remove(world);
        metadata.entrySet().removeIf(entry -> {
            var entity = entry.getValue().owner.get();
            return !entry.getValue().player && (entity == null || entity.level()==world);
        });
    }
    private final Map<UUID,net.kyori.adventure.text.Component> displayNames=new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID,net.minecraft.world.level.storage.LevelData.RespawnData> compassTargets=new java.util.concurrent.ConcurrentHashMap<>();
    private final FlightAbilities flight=new FlightAbilities();
    final PluginHelp help;
    final PluginTasks tasks = new PluginTasks();
    private final Map<String, Permission> permissions = new HashMap<>();
    private PluginManager manager;
    private SessionPluginManager sessionPermissions;
    void releasePermissionManager(Plugin owner) {
        if(sessionPermissions!=null)sessionPermissions.releasePermissionManager(owner);
    }
    private final Map<CommandSender,CommandSourceStack> remoteSources=Collections.synchronizedMap(new WeakHashMap<>());
    CommandSourceStack remoteSource(CommandSender sender) {
        return sender instanceof org.bukkit.command.RemoteConsoleCommandSender ? remoteSources.get(sender) : null;
    }
    private SimpleCommandMap commandMap;
    private final SimpleServicesManager services = new SimpleServicesManager();
    private final org.bukkit.plugin.messaging.StandardMessenger messenger = new org.bukkit.plugin.messaging.StandardMessenger();
    boolean dispatchMapped(CommandSender sender,String line){return commandMap.dispatch(sender,line);}
    void bindCommands(Server server) {
        commandMap=new SimpleCommandMap(server,host.commands){
            @Override public boolean register(String label,String fallback,Command command) {
                boolean result=super.register(label,fallback,command);
                host.bindCommands();
                return result;
            }
        };
        var facade = new SimplePluginManager(server,commandMap);
        var session = new SessionPluginManager(commandMap,manager,facade);
        sessionPermissions=session;
        facade.paperPluginManager = session;
        manager=facade;
    }
    final AsyncTasks async=new AsyncTasks();
    final RegionTasks globalRegion=new RegionTasks(), region=new RegionTasks();
    private final BukkitScheduler scheduler;
    BukkitViews(Host host) {
        this.host = host;
        help = new PluginHelp(host.commands);
        manager = Views.of(PluginManager.class, "plugin manager", this::manage);
        scheduler = Views.of(BukkitScheduler.class, "scheduler", tasks::call);
    }
    @SuppressWarnings("unchecked")
    private org.bukkit.block.data.BlockData createBlockData(Object[] arguments) {
        String input;
        if (arguments[0] instanceof Material material) {
            if (!material.isBlock()) throw new IllegalArgumentException("Not a block: " + material);
            input = material.getKey().toString();
            if (arguments.length == 2 && arguments[1] instanceof String states) input += states;
        } else {
            Object raw = arguments.length == 2 ? arguments[1] : arguments[0];
            if (!(raw instanceof String value)) throw new IllegalArgumentException("Missing block data");
            input = value;
        }
        try {
            var nativeState = net.minecraft.commands.arguments.blocks.BlockStateParser.parseForBlock(
                host.game.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK), input, false);
            var data = BlockViews.data(nativeState.blockState());
            if (arguments.length == 2 && arguments[1] instanceof java.util.function.Consumer<?> callback)
                ((java.util.function.Consumer<org.bukkit.block.data.BlockData>)callback).accept(data);
            return data;
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new IllegalArgumentException(input, e);
        }
    }
    private final UnsafeValues legacy = LegacyValues.create();
    Server server() {
        return Views.of(Server.class, "Unity", (m, a) -> switch (m) {
            case "getName" -> "Unity";
            case "getUnsafe" -> legacy;
            case "isStopping" -> !host.game.isRunning();
            case "createBlockData" -> createBlockData(a);
            case "getVersion" -> "Unity "+mc.unity.bootstrap.Main.VERSION+" (MC: 26.2)";
            case "getBukkitVersion" -> "26.2-R0.1-SNAPSHOT";
            case "getMinecraftVersion" -> "26.2";
            case "getLogger" -> Host.LOG;
            case "getPluginManager" -> manager;
            case "getHelpMap" -> help;
            case "getRegistry" -> io.papermc.paper.registry.RegistryAccess.registryAccess().getRegistry((Class)a[0]);
            case "getCommandMap" -> commandMap;
            case "dispatchCommand" -> host.dispatch((CommandSender)a[0],(String)a[1]);
            case "getTags" -> tags(a[0].toString(),(Class<?>)a[1],null);
            case "getTag" -> tags(a[0].toString(),(Class<?>)a[2],(NamespacedKey)a[1]).stream().findFirst().orElse(null);
            case "createInventory" -> {
                int slots=a[1] instanceof Integer n ? n :
                    a[1]==org.bukkit.event.inventory.InventoryType.CHEST ? 27 : -1;
                if(slots<0)throw Views.unsupported("createInventory",String.valueOf(a[1]));
                var title=a.length<3?net.minecraft.network.chat.Component.translatable("container.chest"):
                    a[2] instanceof net.kyori.adventure.text.Component text ?
                    net.minecraft.network.chat.ComponentSerialization.CODEC.parse(host.game.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE),
                        net.kyori.adventure.text.serializer.gson.GsonComponentSerializer.gson().serializeToTree(text)).getOrThrow()
                    :StackMeta.fromLegacy((String)a[2]);
                yield PluginChest.create(host,(org.bukkit.inventory.InventoryHolder)a[0],slots,title);
            }
            case "getServicesManager" -> services;
            case "getMessenger" -> messenger;
            case "getAsyncScheduler" -> async;
        case "getGlobalRegionScheduler" -> globalRegion;
        case "getRegionScheduler" -> region;
        case "getScheduler" -> scheduler;
            case "createPlayerProfile","createProfile","createProfileExact" -> {
                UUID id=null;String name=null;for(var x:a){if(x instanceof UUID value)id=value;if(x instanceof String value)name=value;}
                if(id==null && (name==null || name.isBlank()))throw new IllegalArgumentException("Missing profile identity");
                yield LoginProfiles.view(id,name,new LinkedHashSet<>());
            }
            case "getOfflinePlayers" -> OfflineViews.all(host);
            case "shutdown" -> {host.game.halt(false);yield null;}
            case "getConsoleSender" -> sender(host.game.createCommandSourceStack());
            case "getPluginCommand" -> host.commands.get(a[0].toString()) instanceof PluginCommand pc ? pc : null;
            case "getDefaultGameMode" -> GameMode.valueOf(host.game.getDefaultGameType().name());
            case "getWorlds" -> levels().stream().map(this::world).toList();
            case "getWorld" ->
                levels()
                    .stream()
                    .map(this::world)
                    .filter(
                        w -> w.getName().equals(a[0]) || w.getUID().equals(a[0]) || w.getKey().equals(a[0]))
                    .findFirst()
                    .orElse(null);
            case "getEntity" -> levels().stream().map(level->level.getEntity((UUID)a[0])).filter(Objects::nonNull).findFirst().map(this::entity).orElse(null);
            case "getOnlinePlayers" ->
                host.game.getPlayerList().getPlayers().stream().map(this::player).toList();
            case "matchPlayer" -> {
                String query = (String) Objects.requireNonNull(a[0], "name");
                var players = host.game.getPlayerList();
                var exact = players.getPlayerByName(query);
                if (exact != null) yield new ArrayList<>(List.of(player(exact)));
                String partial = query.toLowerCase(Locale.ROOT);
                yield players.getPlayers().stream().filter(candidate -> candidate.getGameProfile().name()
                    .toLowerCase(Locale.ROOT).contains(partial)).map(this::player)
                    .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
            }
            case "getPlayer", "getPlayerExact" -> {
                var p = a[0] instanceof UUID id ? host.game.getPlayerList().getPlayer(id)
                                                : host.game.getPlayerList().getPlayerByName(a[0].toString());
                if(p==null && m.equals("getPlayer") && a[0] instanceof String query && !query.isEmpty()) {
                    String prefix=query.toLowerCase(Locale.ROOT);
                    p=host.game.getPlayerList().getPlayers().stream().filter(candidate->candidate.getGameProfile().name().toLowerCase(Locale.ROOT).startsWith(prefix))
                        .min(Comparator.comparingInt(candidate->candidate.getGameProfile().name().length())).orElse(null);
                }
                yield p == null ? null : player(p);
            }
            case "getSpawnRadius" -> host.game instanceof net.minecraft.server.dedicated.DedicatedServer server ? server.getProperties().spawnProtection.get() : 0;
            case "getMaxPlayers" -> host.game.getMaxPlayers();
            case "getPort" -> host.game.getPort();
            case "getOfflinePlayer" -> OfflineViews.find(host,a[0]);
            case "getOnlineMode" -> host.game.usesAuthentication();
            case "isPrimaryThread" -> host.game.isSameThread();
            case "getCurrentTick" -> host.game.getTickCount();
            case "getWorldContainer" -> host.directory.getParent().toFile();
            case "getPluginsFolder" -> host.directory.toFile();
            default -> throw Views.unsupported("Server", m);
        });
    }
    private static List<Tag<Keyed>> tags(String kind,Class<?> type,NamespacedKey wanted) {
        net.minecraft.core.Registry<?> registry=switch(kind){
            case "blocks" -> net.minecraft.core.registries.BuiltInRegistries.BLOCK;
            case "items" -> net.minecraft.core.registries.BuiltInRegistries.ITEM;
            case "entity_types" -> net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE;
            case "fluids" -> net.minecraft.core.registries.BuiltInRegistries.FLUID;
            case "game_events" -> net.minecraft.core.registries.BuiltInRegistries.GAME_EVENT;
            default -> throw Views.unsupported("Server","tags "+kind);
        };
        List<Tag<Keyed>> result=new ArrayList<>();
        var groups=registry.getTags();
        if(wanted!=null)groups=groups.filter(group->group.key().location().toString().equals(wanted.toString()));
        groups.forEach(holders->result.add(new Tag<Keyed>(){
            public NamespacedKey getKey(){return NamespacedKey.fromString(holders.key().location().toString());}
            public boolean isTagged(Keyed item){return type.isInstance(item) && holders.stream().anyMatch(h->h.unwrapKey().orElseThrow().identifier().toString().equals(item.getKey().toString()));}
            public Set<Keyed> getValues(){
                Set<Keyed> values=new LinkedHashSet<>();
                holders.stream().map(h->h.unwrapKey().orElseThrow().identifier()).forEach(id->{
                    var k=NamespacedKey.fromString(id.toString());
                    Keyed v=type==Material.class ? BlockViews.material(id)
                        : switch(kind){
                            case "fluids" -> org.bukkit.Registry.FLUID.get(k);
                            case "entity_types" -> org.bukkit.Registry.ENTITY_TYPE.get(k);
                            case "game_events" -> org.bukkit.Registry.GAME_EVENT.get(k);
                            default -> throw Views.unsupported("Server","tags "+type);
                        };
                    if(v!=null)values.add(v);
                });
                return Collections.unmodifiableSet(values);
            }
        }));
        return result;
    }
    private List<ServerLevel> levels() {
        var list = new ArrayList<ServerLevel>();
        host.game.getAllLevels().forEach(list::add);
        return list;
    }
    private Object manage(String m, Object[] a) {
        return switch (m) {
            case "getPlugin" -> {
                var l = host.providers.get(a[0].toString());
                yield l == null ? null : l.plugin;
            }
            case "getPlugins" ->
                host.providers.values()
                    .stream()
                    .distinct().map(l -> l.plugin)
                    .filter(Objects::nonNull)
                    .toArray(Plugin[] ::new);
            case "disablePlugin" -> {host.disable((org.bukkit.plugin.java.JavaPlugin)a[0]);yield null;}
            case "isPluginEnabled" -> {
                var p = a[0] instanceof Plugin v ? v : (Plugin)manage("getPlugin", a);
                yield p != null &&p.isEnabled();
            }
            case "clearPermissions" -> { permissions.clear(); yield null; }
            case "getPermission" -> permissions.get(a[0].toString().toLowerCase(Locale.ROOT));
            case "addPermission" -> {
                var p = (Permission)a[0];
                permissions.put(p.getName().toLowerCase(Locale.ROOT), p);
                yield null;
            }
            case "registerEvents" -> {
                host.listen((Listener)a[0], (Plugin)a[1]);
                yield null;
            }
            case "registerEvent" -> {
                PluginEvents.register(((Class<?>)a[0]).asSubclass(Event.class), (Listener)a[1],
                                      (org.bukkit.event.EventPriority)a[2], (EventExecutor)a[3], (Plugin)a[4],
                                      a.length > 5 && (boolean)a[5]);
                yield null;
            }
            case "getRegisteredListeners" ->
                org.bukkit.event.HandlerList.getRegisteredListeners((Plugin)a[0]);
            case "callEvent" -> {
                PluginEvents.fire((Event)a[0], host.game.isSameThread());
                yield null;
            }
            case "getPermissionSubscriptions", "getDefaultPermSubscriptions" -> Set.of();
            default -> throw Views.unsupported("PluginManager", m);
        };
    }
    void permissions(Plugin plugin) {
        for (var p : plugin.getDescription().getPermissions())
            if(manager.getPermission(p.getName())==null) manager.addPermission(p);
    }
    CommandSender sender(CommandSourceStack src) {
        if (src.getEntity() instanceof ServerPlayer p)
            return player(p);
        if (SOURCE.get(src) == host.game)
            return Views.of(ConsoleCommandSender.class, "Console", host.game, (m, a) -> senderCall(src, null, m, a));
        if (SOURCE.get(src) instanceof net.minecraft.server.rcon.RconConsoleSource remote) {
            var sender=Views.of(org.bukkit.command.RemoteConsoleCommandSender.class,src.getTextName(),remote,
                (m,a)->senderCall(src,null,m,a));
            remoteSources.put(sender,src);
            return sender;
        }
        return Views.of(CommandSender.class, src.getTextName(), (m, a) -> senderCall(src, null, m, a));
    }
    org.bukkit.entity.Entity entity(net.minecraft.world.entity.Entity raw) {
        if (raw instanceof ServerPlayer player)
            return player(player);
        var id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(raw.getType());
        org.bukkit.entity.EntityType type = org.bukkit.entity.EntityType.UNKNOWN;
        if (id.getNamespace().equals("minecraft")) {
            try {
                type = org.bukkit.entity.EntityType.valueOf(id.getPath().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException noEnum) {}
        }
        if(type==org.bukkit.entity.EntityType.UNKNOWN){
            var registered=ModEntityTypes.lookup(id.toString());
            if(registered!=null)type=registered;
        }
        final var kind = type;
        var iface = kind.getEntityClass();
        if (iface == null)
            iface = raw instanceof net.minecraft.world.entity.LivingEntity
                        ? org.bukkit.entity.LivingEntity.class
                        : org.bukkit.entity.Entity.class;
        if(raw instanceof net.minecraft.world.entity.LivingEntity && !org.bukkit.entity.LivingEntity.class.isAssignableFrom(iface))iface=org.bukkit.entity.LivingEntity.class;
        if(raw instanceof net.minecraft.world.entity.projectile.Projectile && !org.bukkit.entity.Projectile.class.isAssignableFrom(iface))
            iface=org.bukkit.entity.Projectile.class;
        return Views.of(iface, raw.getName().getString(), raw.getUUID(), (m, a) -> switch (m) {
            case "playEffect" -> {playEntityEffect(raw,(EntityEffect)a[0]);yield null;}
            case "getLocation/into" -> {
                var at=(Location)a[0];
                if(at!=null){
                    at.setWorld(world((ServerLevel)raw.level()));at.setX(raw.getX());at.setY(raw.getY());at.setZ(raw.getZ());
                    at.setYaw(raw.getYRot());at.setPitch(raw.getXRot());
                }
                yield at;
            }
            case "getBlock","setBlock","getTransformation","setTransformation","setBrightness","getBrightness" ->
                DisplayView.call((net.minecraft.world.entity.Display)raw,m,a);
            case "isPersistent" -> mc.unity.runtime.EntityPresentation.canSave(raw);
            case "setPersistent" -> {mc.unity.runtime.EntityPresentation.persistent(raw,(boolean)a[0]);yield null;}
            case "isVisibleByDefault","getVisibleByDefault" -> mc.unity.runtime.EntityPresentation.defaultVisible(raw);
            case "setVisibleByDefault" -> {mc.unity.runtime.EntityPresentation.defaultVisible(raw,(boolean)a[0]);yield null;}
            case "teleport","teleportAsync" -> {
                var to=a[0] instanceof Location l?l.clone():((org.bukkit.entity.Entity)a[0]).getLocation();
                to.checkFinite();var target=((NativeWorldView)Objects.requireNonNull(to.getWorld())).unityLevel();
                java.util.function.Supplier<Boolean> move=()->!raw.isRemoved() && raw.teleportTo(target,to.getX(),to.getY(),to.getZ(),teleportFlags(a),to.getYaw(),to.getPitch(),false);
                if(m.equals("teleportAsync"))yield raw.level().getServer().submit(move);
                yield move.get();
            }
            case "getRadius" -> ((net.minecraft.world.entity.AreaEffectCloud)raw).getRadius();
            case "setRadius" -> {((net.minecraft.world.entity.AreaEffectCloud)raw).setRadius((float)a[0]);yield null;}
            case "getRadiusOnUse" -> ((net.minecraft.world.entity.AreaEffectCloud)raw).getRadiusOnUse();
            case "setRadiusOnUse" -> {((net.minecraft.world.entity.AreaEffectCloud)raw).setRadiusOnUse((float)a[0]);yield null;}
            case "getRadiusPerTick" -> ((net.minecraft.world.entity.AreaEffectCloud)raw).getRadiusPerTick();
            case "setRadiusPerTick" -> {((net.minecraft.world.entity.AreaEffectCloud)raw).setRadiusPerTick((float)a[0]);yield null;}
            case "getDuration" -> ((net.minecraft.world.entity.AreaEffectCloud)raw).getDuration();
            case "setDuration" -> {((net.minecraft.world.entity.AreaEffectCloud)raw).setDuration((int)a[0]);yield null;}
            case "getWaitTime" -> ((net.minecraft.world.entity.AreaEffectCloud)raw).getWaitTime();
            case "setWaitTime" -> {((net.minecraft.world.entity.AreaEffectCloud)raw).setWaitTime((int)a[0]);yield null;}
            case "getEffects" -> {
                var potion=(net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion)raw;
                var contents=potion.getItem().getOrDefault(net.minecraft.core.component.DataComponents.POTION_CONTENTS,net.minecraft.world.item.alchemy.PotionContents.EMPTY);
                var effects=new java.util.ArrayList<org.bukkit.potion.PotionEffect>();
                for(var effect:contents.getAllEffects())effects.add(effect(effect));
                yield java.util.List.copyOf(effects);
            }
            case "getItem" -> {
                if(raw instanceof net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile potion)
                    yield new BlockViews.Stack(potion.getItem().copy());
                if(raw instanceof net.minecraft.world.entity.projectile.arrow.AbstractArrow arrow)
                    yield new BlockViews.Stack(arrow.getPickupItemStackOrigin().copy());
                throw Views.unsupported("Entity",m);
            }
            case "getBasePotionType" -> {
                var contents=((net.minecraft.world.entity.projectile.arrow.AbstractArrow)raw).getPickupItemStackOrigin()
                    .getOrDefault(net.minecraft.core.component.DataComponents.POTION_CONTENTS,net.minecraft.world.item.alchemy.PotionContents.EMPTY);
                yield contents.potion().map(holder->org.bukkit.potion.PotionType.valueOf(holder.unwrapKey().orElseThrow().identifier().getPath().toUpperCase(Locale.ROOT))).orElse(null);
            }
            case "getCustomEffects" -> {
                var contents=((net.minecraft.world.entity.projectile.arrow.AbstractArrow)raw).getPickupItemStackOrigin()
                    .getOrDefault(net.minecraft.core.component.DataComponents.POTION_CONTENTS,net.minecraft.world.item.alchemy.PotionContents.EMPTY);
                yield contents.customEffects().stream().map(effect->new org.bukkit.potion.PotionEffect(
                    org.bukkit.Registry.MOB_EFFECT.getOrThrow(NamespacedKey.fromString(effect.getEffect().unwrapKey().orElseThrow().identifier().toString())),
                    effect.getDuration(),effect.getAmplifier(),effect.isAmbient(),effect.isVisible(),effect.showIcon())).toList();
            }
            case "getPierceLevel" -> (int)((net.minecraft.world.entity.projectile.arrow.AbstractArrow)raw).getPierceLevel();
            case "getHookedEntity" -> {
                var target=((net.minecraft.world.entity.projectile.FishingHook)raw).getHookedIn();
                yield target==null?null:entity(target);
            }
            case "isInOpenWater" -> ((net.minecraft.world.entity.projectile.FishingHook)raw).isOpenWaterFishing();
            case "getShooter" -> {
                if (!(raw instanceof net.minecraft.world.entity.projectile.Projectile projectile)) throw Views.unsupported("Entity",m);
                var owner=projectile.getOwner();
                yield owner==null ? null : entity(owner) instanceof org.bukkit.projectiles.ProjectileSource source ? source : null;
            }
            case "getVelocity" -> { var v=raw.getDeltaMovement(); yield new org.bukkit.util.Vector(v.x,v.y,v.z); }
            case "setVelocity" -> { var v=(org.bukkit.util.Vector)a[0];v.checkFinite();raw.setDeltaMovement(v.getX(),v.getY(),v.getZ());raw.hurtMarked=true;yield null; }
            case "getPersistentDataContainer" -> PersistentTags.entity(raw);
            case "hasMetadata", "getMetadata", "setMetadata", "removeMetadata" -> metadata(raw,m,a);
            case "getEntityId" -> raw.getId();
            case "getUniqueId" -> raw.getUUID();
            case "getName" -> raw.getName().getString();
            case "getType" -> kind;
            case "getServer" -> host.server;
            case "getWorld" -> world((ServerLevel)raw.level());
            case "getLocation" ->
                new Location(world((ServerLevel)raw.level()), raw.getX(), raw.getY(), raw.getZ(),
                             raw.getYRot(), raw.getXRot());
            case "remove" -> {raw.discard();yield null;}
            case "isTamed" -> {
                if (raw instanceof net.minecraft.world.entity.TamableAnimal animal) yield animal.isTame();
                if (raw instanceof net.minecraft.world.entity.animal.equine.AbstractHorse horse) yield horse.isTamed();
                throw Views.unsupported("Entity", m);
            }
            case "getItemStack" -> new BlockViews.Stack(((net.minecraft.world.entity.item.ItemEntity)raw).getItem());
            case "setItemStack" -> {((net.minecraft.world.entity.item.ItemEntity)raw).setItem(BlockViews.Stack.nativeCopy((org.bukkit.inventory.ItemStack)a[0]));yield null;}
            case "getSource" -> {
                if(raw instanceof net.minecraft.world.entity.item.PrimedTnt t){var source=t.getOwner();yield source==null?null:entity(source);}
                throw Views.unsupported("Entity",m);
            }
            case "getTarget" -> {
                var target=((net.minecraft.world.entity.Mob)raw).getTarget();
                yield target==null?null:entity(target);
            }
            case "isDead" -> !raw.isAlive();
            case "isValid" -> !raw.isRemoved() && raw.level() instanceof ServerLevel level && level.getEntity(raw.getId())==raw;
            case "hasPotionEffect","getPotionEffect","getActivePotionEffects","addPotionEffect","addPotionEffects","removePotionEffect","clearActivePotionEffects" -> potionEffects((net.minecraft.world.entity.LivingEntity)raw,m,a);
            case "getAttribute" -> attribute((net.minecraft.world.entity.LivingEntity)raw,(org.bukkit.attribute.Attribute)a[0]);
            case "getMaxHealth" -> (double)((net.minecraft.world.entity.LivingEntity)raw).getMaxHealth();
            case "getHealth" -> (double)((net.minecraft.world.entity.LivingEntity)raw).getHealth();
            default -> throw Views.unsupported("Entity", m);
        });
    }
    private static org.bukkit.attribute.AttributeInstance attribute(net.minecraft.world.entity.LivingEntity raw,org.bukkit.attribute.Attribute key){
        var id=net.minecraft.resources.Identifier.parse(key.getKey().toString());
        var holder=net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.get(id).orElseThrow();
        var value=raw.getAttribute(holder);
        if(value==null)return null;
        return Views.of(org.bukkit.attribute.AttributeInstance.class,key.getKey().toString(),value,(m,a)->switch(m){
            case "getAttribute"->key;
            case "getValue"->value.getValue();
            case "getDefaultValue"->holder.value().getDefaultValue();
            case "getBaseValue"->value.getBaseValue();
            case "setBaseValue"->{value.setBaseValue((double)a[0]);yield null;}
            default->throw Views.unsupported("AttributeInstance",m);
        });
    }
    private record ChunkKey(ServerLevel level, int x, int z) {}
    private final Map<UUID,Player> playerViews=new HashMap<>();
    private static Object potionEffects(net.minecraft.world.entity.LivingEntity living,String method,Object[] args){
        if(method.equals("getActivePotionEffects"))return living.getActiveEffects().stream().map(BukkitViews::effect).toList();
        if(method.equals("clearActivePotionEffects"))return mc.unity.runtime.EffectActions.caused("PLUGIN",living::removeAllEffects);
        if(method.equals("addPotionEffects")){
            boolean ok=true;
            for(var effect:(java.util.Collection<?>)args[0])ok&=(boolean)potionEffects(living,"addPotionEffect",new Object[]{effect});
            return ok;
        }
        var incoming=args[0] instanceof org.bukkit.potion.PotionEffect e?e:null;
        var key=(incoming==null?(org.bukkit.potion.PotionEffectType)args[0]:incoming.getType()).getKey();
        var holder=net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(net.minecraft.resources.Identifier.parse(key.toString()));
        if(incoming!=null){
            var raw=new net.minecraft.world.effect.MobEffectInstance(holder.orElseThrow(),incoming.getDuration(),
                incoming.getAmplifier(),incoming.isAmbient(),incoming.hasParticles(),incoming.hasIcon());
            return mc.unity.runtime.EffectActions.caused("PLUGIN",()->living.addEffect(raw));
        }
        if(method.equals("removePotionEffect")){
            holder.ifPresent(keyRef->mc.unity.runtime.EffectActions.caused("PLUGIN",()->living.removeEffect(keyRef)));
            return null;
        }
        var value=holder.isPresent()?living.getEffect(holder.get()):null;
        return method.equals("hasPotionEffect")?value!=null:value==null?null:effect(value);
    }
    static org.bukkit.potion.PotionEffect effect(net.minecraft.world.effect.MobEffectInstance value){
        var key=value.getEffect().unwrapKey().orElseThrow().identifier();
        var type=org.bukkit.Registry.MOB_EFFECT.getOrThrow(org.bukkit.NamespacedKey.fromString(key.toString()));
        return new org.bukkit.potion.PotionEffect(type,value.getDuration(),value.getAmplifier(),value.isAmbient(),value.isVisible(),value.showIcon());
    }
    net.minecraft.world.entity.Entity nativeEntity(org.bukkit.entity.Entity entity) {
        var world=entity.getWorld();
        return world instanceof NativeWorldView nativeWorld?nativeWorld.unityLevel().getEntity(entity.getUniqueId()):null;
    }
    synchronized Player player(ServerPlayer p) {
        boolean machine=mc.unity.api.MachineActors.isMachine(p);
        var cached=machine?null:playerViews.get(p.getUUID());
        if(cached instanceof org.bukkit.craftbukkit.entity.CraftHumanEntity human){
            var current=human.getHandle();
            if(current==p || p.connection!=null && current.connection==p.connection)return cached;
        }
        var handle=org.bukkit.craftbukkit.entity.CraftHumanEntity.sessionHandle(p);
        var view=Views.of(Player.class, p.getGameProfile().name(), p.getUUID(), (method, args) -> {
            if(method.equals("getScheduler"))return new PlayerScheduler(()->{
                var live=handle.get();
                return live!=null && !live.isRemoved() && (live.connection==null || live.connection.isAcceptingMessages());
            });
            var current=handle.get();
            return senderCall(null, current, method, args);
        });
        view=org.bukkit.craftbukkit.entity.CraftHumanEntity.create(view,p);
        ((org.bukkit.craftbukkit.entity.CraftHumanEntity)view).unityBindHandle(handle);
        if(!machine)playerViews.put(p.getUUID(),view);
        return view;
    }
    private final Map<Object,org.bukkit.permissions.PermissibleBase[]> sourcePermissions=new WeakHashMap<>();
    private org.bukkit.permissions.PermissibleBase consolePermissions;
    private synchronized org.bukkit.permissions.Permissible permissible(CommandSourceStack src,ServerPlayer p) {
        if(p!=null)return player(p);
        var source=(net.minecraft.commands.CommandSource)SOURCE.get(src);
        boolean op=src.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
        if(source!=host.game || src.getEntity()!=null || !op){
            var pair=sourcePermissions.computeIfAbsent(src.getEntity()==null?source:src.getEntity(),key->new org.bukkit.permissions.PermissibleBase[2]);
            int slot=op?1:0;
            if(pair[slot]==null)pair[slot]=new org.bukkit.permissions.PermissibleBase(new org.bukkit.permissions.ServerOperator(){
                public boolean isOp(){return op;}
                public void setOp(boolean value){throw new UnsupportedOperationException("Command-source authority belongs to the server");}
            });
            return pair[slot];
        }
        if(consolePermissions==null)consolePermissions=new org.bukkit.permissions.PermissibleBase(sender(src));
        return consolePermissions;
    }
    private String sourceName(CommandSourceStack src) {
        var source=SOURCE.get(src);
        if(source==host.game)return "CONSOLE";
        return source instanceof net.minecraft.server.rcon.RconConsoleSource?"Rcon":src.getTextName();
    }
    private static Set<net.minecraft.world.entity.Relative> teleportFlags(Object[] args){
        if(!(args[args.length-1] instanceof io.papermc.paper.entity.TeleportFlag[] flags))return Set.of();
        var set=EnumSet.noneOf(net.minecraft.world.entity.Relative.class);
        for(var flag:flags)if(flag instanceof io.papermc.paper.entity.TeleportFlag.Relative relative){
            set.add(switch(relative){
                case VELOCITY_X -> net.minecraft.world.entity.Relative.DELTA_X;
                case VELOCITY_Y -> net.minecraft.world.entity.Relative.DELTA_Y;
                case VELOCITY_Z -> net.minecraft.world.entity.Relative.DELTA_Z;
                case VELOCITY_ROTATION -> net.minecraft.world.entity.Relative.ROTATE_DELTA;
            });
        }else throw Views.unsupported("teleport",String.valueOf(flag));
        return set;
    }
    private Object senderCall(CommandSourceStack src, ServerPlayer p, String m, Object[] a) {
        boolean op = p==null && src.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
        return switch (m) {
            case "getName" -> p!=null ? p.getGameProfile().name() : sourceName(src);
            case "getDisplayName" -> p==null ? sourceName(src) : net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().serialize(
                displayNames.getOrDefault(p.getUUID(),net.kyori.adventure.text.Component.text(p.getGameProfile().name())));
            case "displayName" -> {
                if(a.length==0)yield displayNames.getOrDefault(p.getUUID(),net.kyori.adventure.text.Component.text(p.getGameProfile().name()));
                if(a[0]==null)displayNames.remove(p.getUUID());else displayNames.put(p.getUUID(),(net.kyori.adventure.text.Component)a[0]);
                yield null;
            }
            case "setDisplayName" -> {
                if(a[0]==null)displayNames.remove(p.getUUID());else displayNames.put(p.getUUID(),
                    net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().deserialize((String)a[0]));
                yield null;
            }
            case "updateCommands" -> {host.game.getCommands().sendCommands(p);yield null;}
            case "getPlayer" -> p==null?null:player(p);

            case "getServer" -> host.server;
            case "isOp" -> p==null ? op : host.game.getPlayerList().isOp(new net.minecraft.server.players.NameAndId(p.getGameProfile()));
            case "getLocale" -> Objects.requireNonNull(p).clientInformation().language();
            case "locale" -> Locale.forLanguageTag(Objects.requireNonNull(p).clientInformation().language().replace('_', '-'));
            case "hasPermission","isPermissionSet","addAttachment","removeAttachment","getEffectivePermissions","recalculatePermissions" -> {
                var perm = permissible(src,p);
                if (m.equals("hasPermission")) yield a[0] instanceof Permission node?perm.hasPermission(node):perm.hasPermission((String)a[0]);
                if (m.equals("isPermissionSet")) yield a[0] instanceof Permission node?perm.isPermissionSet(node):perm.isPermissionSet((String)a[0]);
                if (m.equals("getEffectivePermissions")) yield perm.getEffectivePermissions();
                if (m.equals("recalculatePermissions")) {perm.recalculatePermissions();yield null;}
                if (m.equals("removeAttachment")) {perm.removeAttachment((org.bukkit.permissions.PermissionAttachment)a[0]);yield null;}
                Plugin plugin=(Plugin)a[0];
                yield switch(a.length) {
                    case 1->perm.addAttachment(plugin);
                    case 2->perm.addAttachment(plugin,(int)a[1]);
                    case 3->perm.addAttachment(plugin,(String)a[1],(boolean)a[2]);
                    case 4->perm.addAttachment(plugin,(String)a[1],(boolean)a[2],(int)a[3]);
                    default->throw Views.unsupported("Permissible",m);
                };
            }
            case "sendMessage", "sendPlainMessage", "sendRichMessage" -> {
                if(m.equals("sendRichMessage")){
                    var resolvers=a.length>1 && a[1] instanceof net.kyori.adventure.text.minimessage.tag.resolver.TagResolver[] values?values:new net.kyori.adventure.text.minimessage.tag.resolver.TagResolver[0];
                    rich(src,p,net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize((String)a[0],resolvers));
                }else{
                    for(Object part:a){
                        if(part instanceof String[] lines)for(String line:lines)send(src,p,line);
                        else if(part instanceof String line)send(src,p,line);
                        else if(part instanceof net.kyori.adventure.text.Component c)rich(src,p,c);
                    }
                }
                yield null;
            }
            case "getInventory" -> new MenuViews(host,Objects.requireNonNull(p)).bottom;
            case "performCommand" -> host.dispatch(player(Objects.requireNonNull(p)),(String)a[0]);
            case "getOpenInventory" -> new MenuViews(host,Objects.requireNonNull(p)).view;
            case "getType" -> org.bukkit.entity.EntityType.PLAYER;
            case "isOnline" -> p!=null && host.game.getPlayerList().getPlayer(p.getUUID())==p;
            case "getAddress" -> p.connection.getRemoteAddress() instanceof java.net.InetSocketAddress address ? address : null;
            case "isDead" -> p.isDeadOrDying();
            case "isValid" -> !p.isRemoved();
            case "isSneaking" -> p.isShiftKeyDown();
            case "getEntityId" -> p.getId();
            case "hasMetadata", "getMetadata", "setMetadata", "removeMetadata" -> metadata(p,m,a);
            case "isPlayerTimeRelative" -> true;
            case "getPlayerTimeOffset" -> 0L;
            case "getPlayerWeather" -> null;
            case "getAllowFlight" -> p.getAbilities().mayfly;
            case "getFoodLevel" -> p.getFoodData().getFoodLevel();
            case "getSaturation" -> p.getFoodData().getSaturationLevel();
            case "getAttribute" -> attribute(p,(org.bukkit.attribute.Attribute)a[0]);
            case "getMaxHealth" -> (double)p.getMaxHealth();
            case "playEffect" -> {
                if(a.length==1 && a[0] instanceof EntityEffect effect){playEntityEffect(p,effect);yield null;}
                Location at=(Location)a[0];
                if(at.getWorld()!=null && at.getWorld().equals(world(p.level()))) {
                    var effect=(Effect)a[1];
                    int data=effectData(effect,a[2]);
                    p.connection.send(new net.minecraft.network.protocol.game.ClientboundLevelEventPacket(effect.getId(),
                        new net.minecraft.core.BlockPos(at.getBlockX(),at.getBlockY(),at.getBlockZ()),data,false));
                }
                yield null;
            }
            case "getPersistentDataContainer" -> PersistentTags.entity(Objects.requireNonNull(p));
            case "setFoodLevel" -> {p.getFoodData().setFoodLevel(Math.clamp((int)a[0],0,20));yield null;}
            case "setHealth" -> {
                double health=(double)a[0];
                if(!Double.isFinite(health) || health<0 || health>p.getMaxHealth())throw new IllegalArgumentException("Health exceeds player range");
                p.setHealth((float)health);yield null;
            }
            case "setAllowFlight" -> {flight.set(p,true,(boolean)a[0]);yield null;}
            case "getFlySpeed"->p.getAbilities().getFlyingSpeed()*2.0f;
            case "getWalkSpeed"->p.getAbilities().getWalkingSpeed()*2.0f;
            case "setWalkSpeed","setFlySpeed"->{
                float speed=(float)a[0];
                if (!Float.isFinite(speed) || Math.abs(speed)>1)throw new IllegalArgumentException("Speed must be between -1 and 1");
                if(m.equals("setFlySpeed"))p.getAbilities().setFlyingSpeed(speed/2);else p.getAbilities().setWalkingSpeed(speed/2);
                p.onUpdateAbilities();yield null;
            }
            case "setFlying" -> {flight.set(p,false,(boolean)a[0]);yield null;}
            case "isEmpty" -> p.getPassengers().isEmpty();
            case "eject" -> {boolean occupied=!p.getPassengers().isEmpty();p.ejectPassengers();yield occupied;}
            case "getVehicle" -> p.getVehicle()==null?null:entity(p.getVehicle());
            case "getPassengers" -> p.getPassengers().stream().map(this::entity).toList();
            case "isInsideVehicle" -> p.isPassenger();
            case "leaveVehicle" -> {boolean riding=p.isPassenger();p.stopRiding();yield riding;}

            case "setPortalCooldown" -> {p.setPortalCooldown((int)a[0]);yield null;}
            case "getPortalCooldown" -> p.getPortalCooldown();
            case "hasPlayedBefore" -> java.nio.file.Files.isRegularFile(host.game.getWorldPath(net.minecraft.world.level.storage.LevelResource.PLAYER_DATA_DIR).resolve(p.getUUID()+".dat"));
            case "isSwimming" -> p.isSwimming();
            case "isGliding" -> p.isFallFlying();
            case "isInWater" -> p.isInWater();
            case "isOnGround" -> p.onGround();
            case "getFallDistance" -> (float)p.fallDistance;
            case "setFallDistance" -> {p.fallDistance=(float)a[0];yield null;}
            case "updateInventory" -> {p.containerMenu.sendAllDataToRemote();yield null;}
            case "teleportAsync" -> {
                var snapshot=a.clone();if(snapshot[0] instanceof Location loc)snapshot[0]=loc.clone();
                var handle=org.bukkit.craftbukkit.entity.CraftHumanEntity.sessionHandle(p);
                yield host.game.submit(()->{
                    var current=handle.get();
                    return !current.isRemoved() && host.game.getPlayerList().getPlayer(current.getUUID())==current &&
                        (Boolean)senderCall(null,current,"teleport",snapshot);
                });
            }
            case "setGameMode" -> {p.setGameMode(net.minecraft.world.level.GameType.valueOf(((GameMode)a[0]).name()));yield null;}
            case "teleport" -> {
                var at=a[0] instanceof Location l ? l : ((org.bukkit.entity.Entity)a[0]).getLocation();
                at.checkFinite();
                var cause=a.length>=2 && a[1] instanceof org.bukkit.event.player.PlayerTeleportEvent.TeleportCause specified?specified:
                    org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.PLUGIN;
                var world=((NativeWorldView)Objects.requireNonNull(at.getWorld())).unityLevel();
                yield mc.unity.runtime.SocialHooks.teleportTo(p,world,at.getX(),at.getY(),at.getZ(),teleportFlags(a),at.getYaw(),at.getPitch(),true,cause.name());
            }
            case "kickPlayer","kick" -> {
                var reason=a.length==0 || a[0]==null ? net.minecraft.network.chat.Component.translatable("multiplayer.disconnect.kicked")
                    : a[0] instanceof net.kyori.adventure.text.Component text ?
                        net.minecraft.network.chat.ComponentSerialization.CODEC.parse(p.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE),
                            net.kyori.adventure.text.serializer.gson.GsonComponentSerializer.gson().serializeToTree(text)).getOrThrow()
                        : StackMeta.fromLegacy((String)a[0]);
                p.connection.disconnect(reason);yield null;
            }
            case "getPlayerProfile" -> LoginProfiles.view(p.getGameProfile());
            case "setCompassTarget" -> {
                var to=(Location)a[0];to.checkFinite();var dest=((NativeWorldView)Objects.requireNonNull(to.getWorld())).unityLevel();
                var data=net.minecraft.world.level.storage.LevelData.RespawnData.of(dest.dimension(),
                    new net.minecraft.core.BlockPos(to.getBlockX(),to.getBlockY(),to.getBlockZ()),to.getYaw(),to.getPitch());
                compassTargets.put(p.getUUID(),data);
                p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetDefaultSpawnPositionPacket(data));
                yield null;
            }
            case "getCompassTarget" -> {
                var data=compassTargets.getOrDefault(p.getUUID(),p.level().getRespawnData());
                var dest=host.game.getLevel(data.dimension());
                yield new Location(world(dest==null?p.level():dest),data.pos().getX(),data.pos().getY(),data.pos().getZ(),data.yaw(),data.pitch());
            }
            case "getRespawnLocation","getBedSpawnLocation" -> {
                var saved=p.getRespawnConfig();
                if(saved==null)yield null;
                var data=saved.respawnData();var dest=host.game.getLevel(data.dimension());
                yield dest==null?null:new Location(world(dest),data.pos().getX()+0.5,data.pos().getY(),data.pos().getZ()+0.5,data.yaw(),data.pitch());
            }
            case "openInventory" -> {
                if(a[0] instanceof PluginChest chest)yield p.openMenu(chest.unityMenu()).isEmpty()?null:new MenuViews(host,p).view;
                throw Views.unsupported("Player.openInventory","foreign inventory");
            }
            case "playSound" -> {
                if(a[0] instanceof net.kyori.adventure.sound.Sound sound){
                    Location at;
                    if(a.length==4)at=new Location(world(p.level()),(double)a[1],(double)a[2],(double)a[3]);
                    else if(a.length==2 && a[1] instanceof org.bukkit.entity.Entity other)at=other.getLocation();
                    else at=player(p).getLocation();
                    if(!Objects.equals(at.getWorld(),world(p.level())))yield null;
                    var id=net.minecraft.resources.Identifier.parse(sound.name().asString());
                    var holder=net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.get(id)
                        .map(h->(net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent>)h)
                        .orElseGet(()->net.minecraft.core.Holder.direct(net.minecraft.sounds.SoundEvent.createVariableRangeEvent(id)));
                    var channel=switch(sound.source()){
                        case RECORD -> net.minecraft.sounds.SoundSource.RECORDS;
                        case BLOCK -> net.minecraft.sounds.SoundSource.BLOCKS;
                        case PLAYER -> net.minecraft.sounds.SoundSource.PLAYERS;
                        default -> net.minecraft.sounds.SoundSource.valueOf(sound.source().name());
                    };
                    p.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(holder,channel,at.getX(),at.getY(),at.getZ(),
                        sound.volume(),sound.pitch(),sound.seed().orElseGet(p.getRandom()::nextLong)));
                    yield null;
                }
                if(a.length<4)throw Views.unsupported("Player.playSound","unknown overload");
                var at=a[0] instanceof Location l?l:((org.bukkit.entity.Entity)a[0]).getLocation();
                if(!Objects.equals(at.getWorld(),world(p.level())))yield null;
                var id=net.minecraft.resources.Identifier.parse(a[1] instanceof Sound snd?snd.getKey().toString():(String)a[1]);
                var event=net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.get(id)
                    .map(h->(net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent>)h)
                    .orElseGet(()->net.minecraft.core.Holder.direct(net.minecraft.sounds.SoundEvent.createVariableRangeEvent(id)));
                int offset=a[2] instanceof SoundCategory?1:0;
                var source=offset==0?net.minecraft.sounds.SoundSource.MASTER:net.minecraft.sounds.SoundSource.valueOf(((SoundCategory)a[2]).name());
                long seed=a.length>4+offset?(long)a[4+offset]:p.getRandom().nextLong();
                p.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(event,source,at.getX(),at.getY(),at.getZ(),(float)a[2+offset],(float)a[3+offset],seed));
                yield null;
            }
            case "getPing" -> Objects.requireNonNull(p).connection.latency();
            case "getLevel" -> Objects.requireNonNull(p).experienceLevel;
            case "getExp" -> Objects.requireNonNull(p).experienceProgress;
            case "getGameMode" ->
                GameMode.valueOf(Objects.requireNonNull(p).gameMode.getGameModeForPlayer().name());
            case "hasPotionEffect","getPotionEffect","getActivePotionEffects","addPotionEffect","addPotionEffects","removePotionEffect","clearActivePotionEffects" -> potionEffects(Objects.requireNonNull(p),m,a);
            case "getHealth" -> (double)Objects.requireNonNull(p).getHealth();
            case "isFlying" -> Objects.requireNonNull(p).getAbilities().flying;
            case "getUniqueId" -> Objects.requireNonNull(p).getUUID();
            case "getWorld" -> world((ServerLevel)Objects.requireNonNull(p).level());
            case "isVisibleByDefault","getVisibleByDefault" -> mc.unity.runtime.EntityPresentation.defaultVisible(Objects.requireNonNull(p));
            case "setVisibleByDefault" -> {mc.unity.runtime.EntityPresentation.defaultVisible(Objects.requireNonNull(p),(boolean)a[0]);yield null;}
            case "canSee" -> {var other=nativeEntity((org.bukkit.entity.Entity)a[0]);yield other!=null && (other==p || mc.unity.runtime.EntityPresentation.visible(other,p));}
            case "hideEntity","showEntity","hidePlayer","showPlayer" -> {
                var owner=a.length==1?LEGACY_VISIBILITY:Objects.requireNonNull(a[0]);
                var target=nativeEntity((org.bukkit.entity.Entity)a[a.length-1]);
                if(target!=null && target!=p)mc.unity.runtime.EntityPresentation.visible(target,Objects.requireNonNull(p),owner,m.startsWith("show"));
                yield null;
            }
            case "getStatistic" -> StatsView.read(Objects.requireNonNull(p),a);
            case "getEyeLocation" -> new Location(world(Objects.requireNonNull(p).level()),
                p.getX(),p.getEyeY(),p.getZ(),p.getYRot(),p.getXRot());
            case "getEyeHeight" -> (double)(a.length>0 && Boolean.TRUE.equals(a[0])
                ? p.getDefaultDimensions(net.minecraft.world.entity.Pose.STANDING).eyeHeight() : p.getEyeHeight());
            case "getLocation/into" -> {
                var where = (Location)a[0];
                if (where != null) {
                    where.setWorld(world((ServerLevel)p.level()));
                    where.setX(p.getX());
                    where.setY(p.getY());
                    where.setZ(p.getZ());
                    where.setYaw(p.getYRot());
                    where.setPitch(p.getXRot());
                }
                yield where;
            }
            case "getLocation" ->
                new Location(world((ServerLevel)Objects.requireNonNull(p).level()), p.getX(), p.getY(),
                             p.getZ(), p.getYRot(), p.getXRot());
            default -> throw Views.unsupported("CommandSender", m);
        };
    }
    private void playEntityEffect(net.minecraft.world.entity.Entity target, EntityEffect effect){
        if(effect.isApplicableTo(entity(target)))target.level().broadcastEntityEvent(target,effect.getData());
    }
    private static int effectData(Effect effect,Object value) {
        if(value==null)return 0;
        if(value instanceof Integer i)return i;
        if(effect==Effect.SMOKE && value instanceof org.bukkit.block.BlockFace face && face.isCartesian())
            return net.minecraft.core.Direction.valueOf(face.name()).get3DDataValue();
        throw Views.unsupported("Effect",effect.name()+" with "+value.getClass().getSimpleName());
    }
    private void rich(CommandSourceStack src,ServerPlayer p,net.kyori.adventure.text.Component message){
        var ops=host.game.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
        var nativeText=net.minecraft.network.chat.ComponentSerialization.CODEC.parse(ops,net.kyori.adventure.text.serializer.gson.GsonComponentSerializer.gson().serializeToTree(message)).getOrThrow();
        if(p!=null)p.sendSystemMessage(nativeText);else src.sendSystemMessage(nativeText);
    }
    private void send(CommandSourceStack src, ServerPlayer p, String value) {
        var text = net.minecraft.network.chat.Component.literal(value);
        if (p != null)
            p.sendSystemMessage(text);
        else
            src.sendSystemMessage(text);
    }
    World world(ServerLevel level) {
        return worlds.computeIfAbsent(level, l -> {
            String id = l.dimension().identifier().toString();
            String base = host.game.getWorldData().getLevelName();
            String name = switch (id) {
                case "minecraft:overworld" -> base;
                case "minecraft:the_nether" -> base + "_nether";
                case "minecraft:the_end" -> base + "_the_end";
                default -> id;
            };
            var uid=WorldIdentifiers.load(l,base);
            return WorldFacade.create(Views.of(NativeWorldView.class, name, (m, a) -> switch (m) {
                case "unityLevel" -> l;
                case "getPVP" -> l.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.PVP);
                case "setPVP" -> {l.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.PVP,(boolean)a[0],host.game);yield null;}
                case "getPlayers" -> l.players().stream().map(this::player).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
                case "createExplosion" -> host.gameplay.createExplosion(l,a);
                case "spawnEntity","spawn" -> host.gameplay.spawn(l,a);
                case "dropItem","dropItemNaturally" -> host.gameplay.drop(l,a,m.equals("dropItemNaturally"));
                case "getName" -> name;
                case "getUID" -> uid;
                case "getKey" -> NamespacedKey.fromString(id);
                case "getGameRuleValue" -> {
                    if(a[0] instanceof LegacyRule<?,?> legacy)yield legacy.current(l);
                    if(a[0] instanceof BukkitRule<?> rule)yield l.getGameRules().get(rule.rule);
                    var rule=LegacyRule.find((String)a[0]);if(rule instanceof LegacyRule<?,?> legacy)yield String.valueOf(legacy.current(l));
                    yield rule instanceof BukkitRule<?> r?String.valueOf(l.getGameRules().get(r.rule)):"";
                }
                case "setGameRule" -> {
                    if(a[0] instanceof LegacyRule r){l.getGameRules().set(((BukkitRule)r.modern).rule,r.write.apply(a[1]),host.game);yield true;}
                    if(a[0] instanceof BukkitRule r){l.getGameRules().set(r.rule,r.getType().cast(a[1]),host.game);yield true;}
                    yield false;
                }
                case "getEnvironment" -> l.dimension().equals(net.minecraft.world.level.Level.OVERWORLD) ? World.Environment.NORMAL :
                    l.dimension().equals(net.minecraft.world.level.Level.NETHER) ? World.Environment.NETHER :
                    l.dimension().equals(net.minecraft.world.level.Level.END) ? World.Environment.THE_END : World.Environment.CUSTOM;
                case "playEffect" -> {
                    var at=(Location)a[0];var effect=(Effect)a[1];
                    var pos=new net.minecraft.core.BlockPos(at.getBlockX(),at.getBlockY(),at.getBlockZ());
                    int range=a.length>3 ? (int)a[3] : 64;
                    var packet=new net.minecraft.network.protocol.game.ClientboundLevelEventPacket(effect.getId(),pos,effectData(effect,a[2]),false);
                    for(var p:l.players())if(p.distanceToSqr(at.getX(),at.getY(),at.getZ())<=(double)range*range)p.connection.send(packet);
                    yield null;
                }
                case "getWorldBorder"->WorldQueries.border(this,l);
                case "getHighestBlockYAt"->WorldQueries.highest(l,a);
                case "getSpawnLocation"->{var respawn=l.getRespawnData();var pos=respawn.pos();yield new Location(world(l),pos.getX()+.5,pos.getY(),pos.getZ()+.5,respawn.yaw(),respawn.pitch());}
                case "getMinHeight" -> l.getMinY();
                case "getMaxHeight" -> l.getMaxY()+1;
                case "getSeed" -> l.getSeed();
                case "getBlockAt" -> {
                    if (a[0] instanceof Location at)
                        yield blocks.block(l, new net.minecraft.core.BlockPos(at.getBlockX(), at.getBlockY(),
                                                                              at.getBlockZ()));
                    yield blocks.block(l, new net.minecraft.core.BlockPos((int)a[0], (int)a[1], (int)a[2]));
                }
                case "getLoadedChunks" -> {
                    var visible=(it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<?>)VISIBLE_CHUNKS.getVolatile(l.getChunkSource().chunkMap);
                    var loaded=new ArrayList<Chunk>();
                    for(long packed:visible.keySet()){
                        var pos=net.minecraft.world.level.ChunkPos.unpack(packed);
                        if(l.getChunkSource().getChunkNow(pos.x(),pos.z())!=null)loaded.add(chunk(l,pos.x(),pos.z()));
                    }
                    yield loaded.toArray(Chunk[]::new);
                }
                case "getEntities" -> {
                    var results=new ArrayList<org.bukkit.entity.Entity>();
                    l.getAllEntities().forEach(raw->results.add(entity(raw)));
                    yield results;
                }
                case "getEntitiesByClass" -> {
                    var matches=new ArrayList<org.bukkit.entity.Entity>();
                    var types=a[0] instanceof Class<?> single ? List.of(single) : Arrays.asList((Class<?>[])a[0]);
                    for(var raw:l.getAllEntities()) {
                        var value=entity(raw);
                        if(types.stream().anyMatch(type->type.isInstance(value)))matches.add(value);
                    }
                    yield matches;
                }
                case "getWorldFolder" -> WorldIdentifiers.directory(l).toFile();
                case "getWorldPath" -> WorldIdentifiers.directory(l);
                case "loadChunk" -> {
                    if (a.length == 3 && Boolean.FALSE.equals(a[2]))
                        yield loadExisting(l, (int)a[0], (int)a[1]);
                    l.getChunk((int)a[0], (int)a[1]);
                    yield a.length == 2 ? null : true;
                }
                case "getChunkAt" -> {
                    int x = (int)a[0], z = (int)a[1];
                    if (a.length == 2 || (boolean)a[2])
                        l.getChunk(x, z);
                    yield chunk(l, x, z);
                }
                case "getChunkAt/block" -> {
                    var block = (org.bukkit.block.Block)a[0];
                    int x = block.getX() >> 4, z = block.getZ() >> 4;
                    l.getChunk(x, z);
                    yield chunk(l, x, z);
                }
                case "loadChunk/chunk" -> {
                    var c = (Chunk)a[0];
                    l.getChunk(c.getX(), c.getZ());
                    yield null;
                }
                case "isChunkLoaded/chunk" -> {
                    var c = (Chunk)a[0];
                    yield l.hasChunk(c.getX(), c.getZ());
                }
                case "isChunkLoaded" -> l.hasChunk((int)a[0], (int)a[1]);
                case "setChunkForceLoaded" -> {
                    l.setChunkForced((int)a[0], (int)a[1], (boolean)a[2]);
                    yield null;
                }
                case "isChunkForceLoaded" ->
                    l.getForceLoadedChunks().contains(
                        net.minecraft.world.level.ChunkPos.pack((int)a[0], (int)a[1]));
                default -> throw Views.unsupported("World", m);
            }),l);
        });
    }
    private boolean loadExisting(ServerLevel level, int x, int z) {
        var source = level.getChunkSource();
        if (source.getChunkNow(x, z) != null)
            return true;
        var saved = source.chunkMap.read(new net.minecraft.world.level.ChunkPos(x, z));
        level.getServer().managedBlock(saved::isDone);
        if (saved.join().map(net.minecraft.world.level.chunk.storage.SerializableChunkData::getChunkStatusFromTag)
                .orElse(null) != net.minecraft.world.level.chunk.status.ChunkStatus.FULL)
            return false;
        return level.getChunk(x, z) != null;
    }
    Chunk chunk(ServerLevel level, int x, int z) {
        return Views.of(Chunk.class, "Chunk " + x + "," + z, new ChunkKey(level,x,z), (m, a) -> switch (m) {
            case "getX" -> x;
            case "getZ" -> z;
            case "getBlock" -> {
                int localX=(int)a[0], y=(int)a[1], localZ=(int)a[2];
                if (localX<0 || localX>15 || localZ<0 || localZ>15 || y<level.getMinY() || y>level.getMaxY())
                    throw new IllegalArgumentException("Block outside chunk bounds: "+localX+", "+y+", "+localZ);
                yield blocks.block(level,new net.minecraft.core.BlockPos((x<<4)|localX,y,(z<<4)|localZ));
            }
            case "isEntitiesLoaded" -> mc.unity.runtime.ChunkEntityReads.loaded(level,x,z);
            case "getEntities" -> mc.unity.runtime.ChunkEntityReads.get(level,x,z).stream().map(this::entity).toArray(org.bukkit.entity.Entity[]::new);
            case "getWorld" -> world(level);
            case "isLoaded" -> level.hasChunk(x, z);
            default -> throw Views.unsupported("Chunk", m);
        });
    }
    void tick() {
        tasks.tick();
        if (++metadataTicks == 20) {
            metadataTicks = 0;
            metadata.keySet().forEach(id -> metadata.computeIfPresent(id,(ignored,store) -> {
                var entity = store.owner.get();
                return (entity == null || entity.isRemoved()) && host.game.getPlayerList().getPlayer(id) == null ? null : store;
            }));
        }
    }
}
