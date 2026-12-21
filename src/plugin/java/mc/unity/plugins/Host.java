package mc.unity.plugins;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.plugin.lifecycle.event.LifecycleEventManager;
import io.papermc.paper.plugin.lifecycle.event.handler.LifecycleEventHandler;
import io.papermc.paper.plugin.lifecycle.event.registrar.ReloadableRegistrarEvent;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.logging.Logger;
import mc.unity.api.PluginHost;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.event.*;
import org.bukkit.event.world.*;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

public final class Host implements PluginHost, BukkitProtection, BukkitBlockStages, BukkitGameplay {
    static Host current;
    static Host active() {
        return Objects.requireNonNull(current);
    }
    Path directory;
    MinecraftServer game;
    Server server;
    BukkitViews views;

    @Override
    public net.minecraft.world.level.block.entity.SignText editSign(ServerPlayer player,
            net.minecraft.world.level.block.entity.SignBlockEntity sign, boolean front,
            net.minecraft.world.level.block.entity.SignText proposed) {
        if(views==null || org.bukkit.event.block.SignChangeEvent.getHandlerList().getRegisteredListeners().length==0)
            return proposed;
        var ops=player.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
        var serializer=net.kyori.adventure.text.serializer.gson.GsonComponentSerializer.gson();
        var lines=new ArrayList<net.kyori.adventure.text.Component>(4);
        for(int i=0;i<4;i++)lines.add(serializer.deserializeFromTree(net.minecraft.network.chat.ComponentSerialization.CODEC
            .encodeStart(ops,proposed.getMessage(i,player.isTextFilteringEnabled())).getOrThrow()));
        var original=List.copyOf(lines);
        var event=new org.bukkit.event.block.SignChangeEvent(views.blocks.block(player.level(),sign.getBlockPos()),
            views.player(player),lines,front?org.bukkit.block.sign.Side.FRONT:org.bukkit.block.sign.Side.BACK);
        fire(event);
        if(event.isCancelled())return null;
        for(int i=0;i<4;i++){
            var line=event.line(i);
            if(!java.util.Objects.equals(line,original.get(i)))proposed=proposed.setMessage(i,nativeReason(line));
        }
        return proposed;
    }
    @Override
    public int redstone(ServerLevel level, net.minecraft.core.BlockPos pos,int old,int proposed) {
        if(views==null || org.bukkit.event.block.BlockRedstoneEvent.getHandlerList().getRegisteredListeners().length==0)
            return proposed;
        var event=new org.bukkit.event.block.BlockRedstoneEvent(views.blocks.block(level,pos),old,proposed);
        fire(event);
        return event.getNewCurrent();
    }
    public mc.unity.runtime.PortalHooks.Plan portal(ServerPlayer raw,mc.unity.runtime.PortalHooks.Plan plan,String reason){
        if(org.bukkit.event.player.PlayerPortalEvent.getHandlerList().getRegisteredListeners().length==0)return plan;
        var p=views.player(raw);var at=plan.target();
        var dest=new org.bukkit.Location(views.world(plan.world()),at.x,at.y,at.z,plan.yaw(),plan.pitch());
        var event=new org.bukkit.event.player.PlayerPortalEvent(p,p.getLocation(),dest,
            org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.valueOf(reason),plan.search(),plan.create(),plan.creation());
        fire(event);var to=event.getTo();if(event.isCancelled() || to==null || to.getWorld()==null)return null;to.checkFinite();
        return new mc.unity.runtime.PortalHooks.Plan(((NativeWorldView)to.getWorld()).unityLevel(),new net.minecraft.world.phys.Vec3(to.getX(),to.getY(),to.getZ()),
            to.getYaw(),to.getPitch(),Math.max(0,event.getSearchRadius()),event.getCanCreatePortal(),Math.max(0,event.getCreationRadius()));
    }
    final WorldGameplay gameplay=new WorldGameplay(this);
    public boolean creature(net.minecraft.world.entity.Entity entity,String reason){return gameplay.creature(entity,reason);}
    public List<net.minecraft.core.BlockPos> explode(net.minecraft.world.level.ServerExplosion e,List<net.minecraft.core.BlockPos> blocks){return gameplay.explode(e,blocks);}
    private final PlayerLife life=new PlayerLife(this);
    final Map<net.minecraft.world.inventory.AbstractContainerMenu,net.minecraft.network.chat.Component> menuTitles=new WeakHashMap<>();
    void clearMove(ServerPlayer p){playerEvents.forget(p.getUUID());}
    net.kyori.adventure.text.Component adventure(net.minecraft.network.chat.Component c){return playerEvents.adventure(c);}
    public boolean playerDying(ServerPlayer p,net.minecraft.world.damagesource.DamageSource s){return life.dying(p,s);}
    public boolean deathEquipment(ServerPlayer p){return life.equipment(p);}
    public int deathXp(ServerPlayer p,int original){return life.xp(p,original);}
    public boolean showDeath(ServerPlayer p,boolean original){return life.show(p,original);}
    public net.minecraft.network.chat.Component deathMessage(ServerPlayer p,net.minecraft.network.chat.Component c){return life.message(p,c);}
    public void restored(ServerPlayer p,ServerPlayer old,boolean alive){life.restored(p,old,alive);}
    public net.minecraft.world.level.portal.TeleportTransition respawning(ServerPlayer p,net.minecraft.world.level.portal.TeleportTransition t,boolean alive){return life.respawn(p,t,alive);}
    private final CommandSuggestions commandEvents=new CommandSuggestions(this);
    public boolean suggestions(ServerPlayer player,net.minecraft.network.protocol.game.ServerboundCommandSuggestionPacket request,Runnable fallback){
        return views!=null && commandEvents.suggest(player,request,fallback);
    }
    public boolean sendCommandTree(ServerPlayer player,com.mojang.brigadier.tree.RootCommandNode<CommandSourceStack> root,
            net.minecraft.network.protocol.game.ClientboundCommandsPacket.NodeInspector<CommandSourceStack> inspector){
        return views!=null && commandEvents.tree(player,root,inspector);
    }
    public void worldChanged(ServerPlayer player,ServerLevel from){
        if(views!=null && org.bukkit.event.player.PlayerChangedWorldEvent.getHandlerList().getRegisteredListeners().length!=0)
            fire(new org.bukkit.event.player.PlayerChangedWorldEvent(views.player(player),views.world(from)));
    }
    public String consoleCommand(CommandSourceStack source,String command,boolean remote){
        var handlers=remote?org.bukkit.event.server.RemoteServerCommandEvent.getHandlerList():org.bukkit.event.server.ServerCommandEvent.getHandlerList();
        if(views==null || handlers.getRegisteredListeners().length==0)return command;
        var sender=views.sender(source);
        var event=remote?new org.bukkit.event.server.RemoteServerCommandEvent(sender,command):new org.bukkit.event.server.ServerCommandEvent(sender,command);
        fire(event);
        return event.isCancelled()?null:event.getCommand();
    }
    public boolean menuOpen(ServerPlayer p,net.minecraft.world.inventory.AbstractContainerMenu m,net.minecraft.world.MenuProvider provider){
        var title=provider.getDisplayName();
        if(org.bukkit.event.inventory.InventoryOpenEvent.getHandlerList().getRegisteredListeners().length!=0){
            var e=new org.bukkit.event.inventory.InventoryOpenEvent(new MenuViews(this,p,m,title).view);
            fire(e);if(e.isCancelled())return false;
        }
        menuTitles.put(m,title);return true;
    }
    public void menuClose(ServerPlayer p,String reason){
        var title=menuTitles.remove(p.containerMenu);
        if(org.bukkit.event.inventory.InventoryCloseEvent.getHandlerList().getRegisteredListeners().length!=0){
            var e=new org.bukkit.event.inventory.InventoryCloseEvent(new MenuViews(this,p,p.containerMenu,title).view,
                org.bukkit.event.inventory.InventoryCloseEvent.Reason.valueOf(reason));
            fire(e);
        }
    }
    private final PlayerEvents playerEvents=new PlayerEvents(this);
    public boolean chat(ServerPlayer p,net.minecraft.network.chat.PlayerChatMessage msg,net.minecraft.network.chat.ChatType.Bound bound){return playerEvents.chat(p,msg,bound);}
    public String command(ServerPlayer p,String input){return playerEvents.command(p,input);}
    public boolean move(ServerPlayer p,double x,double y,double z,float yaw,float pitch,double ox,double oy,double oz,float oldYaw,float oldPitch){return playerEvents.move(p,x,y,z,yaw,pitch,ox,oy,oz,oldYaw,oldPitch);}
    public net.minecraft.world.level.portal.TeleportTransition teleport(ServerPlayer p,net.minecraft.world.level.portal.TeleportTransition t,String cause){return playerEvents.teleport(p,t,cause);}
    final Map<String, PluginFile.Loader> loaders = new java.util.concurrent.ConcurrentSkipListMap<>(String.CASE_INSENSITIVE_ORDER);
    final Map<String, org.bukkit.command.Command> commands = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    final List<JavaPlugin> enabled = new ArrayList<>();
    final List<PaperHandler> paper = new ArrayList<>();
    private List<PluginFile> files;
    private CommandDispatcher<CommandSourceStack> dispatcher;
    private final Map<String,org.bukkit.plugin.Plugin> boundCommands=new HashMap<>();
    private final Map<String,com.mojang.brigadier.tree.LiteralCommandNode<CommandSourceStack>> displaced=new HashMap<>();
    private void installCommand(String name,Plugin owner,com.mojang.brigadier.tree.LiteralCommandNode<CommandSourceStack> command){
        if(boundCommands.containsKey(name))return;
        var tree=dispatcher.getRoot();
        var previous=tree.getChild(name);
        if(previous!=null){
            if(name.indexOf(':')>=0 || !(previous instanceof com.mojang.brigadier.tree.LiteralCommandNode<CommandSourceStack> literal))return;
            String qualified="minecraft:"+name;
            if(tree.getChild(qualified)==null){
                var backup=new com.mojang.brigadier.tree.LiteralCommandNode<CommandSourceStack>(qualified,literal.getCommand(),literal.getRequirement(),literal.getRedirect(),literal.getRedirectModifier(),literal.isFork());
                literal.getChildren().forEach(backup::addChild);tree.addChild(backup);
            }
            displaced.put(name,literal);
            dropLiteral(tree,name);
        }
        tree.addChild(command);boundCommands.put(name,owner);
    }
    private static void dropLiteral(com.mojang.brigadier.tree.RootCommandNode<?> root,String name){
        try{
            var type=com.mojang.brigadier.tree.CommandNode.class;
            var lookup=java.lang.invoke.MethodHandles.privateLookupIn(type,java.lang.invoke.MethodHandles.lookup());
            for(String field:List.of("children","literals"))
                ((Map<?,?>)lookup.findVarHandle(type,field,Map.class).get(root)).remove(name);
        }catch(ReflectiveOperationException problem){throw new IllegalStateException("Brigadier command tree",problem);}
    }

    private final Map<UUID, Integer> levels = new HashMap<>();
    final Map<String, PluginFile.Loader> providers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    private final Set<String> failed=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    private boolean worldsReady;
    private Runnable detachGameplay, detachRespawn;
    private boolean closed;
    private record PaperHandler(Plugin plugin, LifecycleEventHandler handler) {}
    public static final Logger LOG = Logger.getLogger("mc.unity.plugins");

    @Override
    public void initialize(Path path) throws Exception {
        initializePlugins(path,path);
    }
    private Path previousDirectory;
    Path dataFolder(PluginFile file){
        var local=file.jar().getParent().resolve(file.name());
        var old=previousDirectory.resolve(file.name());
        return !java.nio.file.Files.exists(local) && java.nio.file.Files.isDirectory(old)?old:local;
    }
    @Override public void initializePlugins(Path primary,Path previous) throws Exception {
        current=this;directory=primary;previousDirectory=previous;
        files=PluginFile.ordered(primary,previous);
        if(!java.nio.file.Files.isSameFile(primary,previous)){
            try(var jars=java.nio.file.Files.list(previous)){
                if(jars.anyMatch(p->java.nio.file.Files.isRegularFile(p) && p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar")))
                    LOG.info("Unity 插件迁移：新插件放入 "+primary+"；旧插件及配置仍可从 "+previous+" 加载。需要统一目录时请停服并一起迁移 JAR 和数据文件夹。");
            }
        }
    }
    @Override
    public void registerCommands(CommandDispatcher<CommandSourceStack> next) {
        if(dispatcher!=next){boundCommands.clear();displaced.clear();}
        dispatcher = next;
        if (!enabled.isEmpty())
            bind();
    }
    @Override
    public void aboutToStart(MinecraftServer game) {
        this.game = game;
        if (files.isEmpty())
            return;
        ClassLoader old = Thread.currentThread().getContextClassLoader();
        try {
            Thread.currentThread().setContextClassLoader(getClass().getClassLoader());
            views = new BukkitViews(this);
            server = ServerFacade.create(views.server(),game);
            detachRespawn = mc.unity.core.Events.RESPAWNED.listen(r -> {
                if(r.player().level()!=r.old().level())worldChanged(r.player(),r.old().level());
            });
            detachGameplay = mc.unity.core.Actions.attachScoped(new GameplayEvents(this));
            Bukkit.setServer(server);
            views.bindCommands(server);
            for (var f : files) {
                try{loaders.put(f.name(),new PluginFile.Loader(f,this));}
                catch(Exception | LinkageError failure){failPlugin(f,failure);}
            }
            PluginFile.providers(files).forEach((id,name)->{var loader=loaders.get(name);if(loader!=null && !failed.contains(name))providers.put(id,loader);});
            for (var loader : List.copyOf(loaders.values())){
                if(failed.contains(loader.file.name()))continue;
                try{loader.link(providers);}catch(Exception|LinkageError failure){failPlugin(loader.file,failure);}
            }
            for (var f : files) {
                var cl = loaders.get(f.name());
                if(!available(f))continue;
                try{
                Thread.currentThread().setContextClassLoader(cl);
                var plugin = Class.forName(f.description().getMain(), true, cl)
                                 .asSubclass(JavaPlugin.class)
                                 .getConstructor()
                                 .newInstance();
                views.permissions(plugin);
                if (!f.paper())
                    declare(plugin);
                plugin.onLoad();
                }catch(Throwable failure){failPlugin(f,failure);}
            }
            enable(org.bukkit.plugin.PluginLoadOrder.STARTUP);
        } catch (Exception | Error ex) {
            try {
                close();
            } catch (RuntimeException | Error cleanup) {
                ex.addSuppressed(cleanup);
            }
            if (ex instanceof Error error)
                throw error;
            throw new IllegalStateException("Unity plug-in startup failed", ex);
        } finally {
            Thread.currentThread().setContextClassLoader(old);
        }
    }
    private boolean available(PluginFile file){
        if(failed.contains(file.name()))return false;
        for(String dep:file.requires()){
            var provider=providers.get(dep);
            if(provider==null || failed.contains(provider.file.name())){
                failPlugin(file,new IllegalStateException("Unavailable dependency "+dep));return false;
            }
        }
        return true;
    }
    private void failPlugin(PluginFile file,Throwable problem){
        if(problem instanceof VirtualMachineError fatal)throw fatal;
        if(problem instanceof ThreadDeath death)throw death;
        if(!failed.add(file.name()))return;
        LOG.log(java.util.logging.Level.SEVERE,"Disabling failed plugin "+file.name()+" ("+file.jar()+")",problem);
        var loader=loaders.get(file.name());
        if(loader!=null && loader.plugin!=null){
            var plugin=loader.plugin;
            try { disable(plugin); }
            catch(RuntimeException | LinkageError cleanup) { problem.addSuppressed(cleanup); }
            HandlerList.unregisterAll(plugin);
            commands.values().removeIf(command->commandOwner(command)==plugin);
            paper.removeIf(row->row.plugin==plugin);
        }
        providers.values().removeIf(value->value==loader);
        if(loader!=null){
            loaders.remove(file.name(),loader);
            for(var remaining:loaders.values())remaining.unlink(loader);
            try { loader.close(); }
            catch(java.io.IOException cleanup){LOG.log(java.util.logging.Level.WARNING,"Closing "+file.name(),cleanup);}
        }
        for(var dependent:files){
            if(dependent.requires().stream().anyMatch(dep->dep.equalsIgnoreCase(file.name()) || file.description().getProvides().stream().anyMatch(dep::equalsIgnoreCase)))
                failPlugin(dependent,new IllegalStateException("Failed dependency "+file.name()));
        }
    }
    private void enable(org.bukkit.plugin.PluginLoadOrder order) {
        for (var f : files) {
            var cl = loaders.get(f.name());
            if (!available(f) || cl==null || cl.plugin==null || cl.plugin.getDescription().getLoad() != order || cl.plugin.isEnabled())
                continue;
            Thread thread = Thread.currentThread();
            var previous = thread.getContextClassLoader();
            try {
                thread.setContextClassLoader(cl);
                enabled.add(cl.plugin);
                cl.enable();
                if(!cl.plugin.isEnabled()){disable(cl.plugin);continue;}
                fire(new org.bukkit.event.server.PluginEnableEvent(cl.plugin));
                LOG.info("Enabled " + f.name() + " " + f.description().getVersion());
            } catch(Throwable failure){failPlugin(f,failure);}
            finally {
                thread.setContextClassLoader(previous);
            }
        }
    }
    @Override
    public void serverStarted(MinecraftServer server) {
        if (views == null)
            return;
        for (var level : server.getAllLevels())
            fire(new WorldLoadEvent(views.world(level)));
        worldsReady = true;
        enable(org.bukkit.plugin.PluginLoadOrder.POSTWORLD);
        if (dispatcher != null)
            bind();
        PluginEvents.reportCoverage();
        fire(new org.bukkit.event.server.ServerLoadEvent(
            org.bukkit.event.server.ServerLoadEvent.LoadType.STARTUP));
    }
    private void declare(JavaPlugin plugin) throws ReflectiveOperationException {
        var constructor = PluginCommand.class.getDeclaredConstructor(String.class, Plugin.class);
        constructor.setAccessible(true);
        for (var entry : plugin.getDescription().getCommands().entrySet()) {
            var cmd = constructor.newInstance(entry.getKey(), plugin);
            var spec = entry.getValue();
            if (spec.get("permission") instanceof String p)
                cmd.setPermission(p);
            if (spec.get("usage") instanceof String u)
                cmd.setUsage(u);
            if (spec.get("description") instanceof String d)
                cmd.setDescription(d);
            Object aliases = spec.get("aliases");
            if (aliases instanceof List<?> a)
                cmd.setAliases(a.stream().map(Object::toString).toList());
            else if (aliases instanceof String a)
                cmd.setAliases(List.of(a));
            var labels = new ArrayList<>(cmd.getAliases());
            labels.add(entry.getKey());
            for (var label : labels) {
                commands.putIfAbsent(label, cmd);
                commands.put(plugin.getName().toLowerCase(Locale.ROOT) + ":" + label, cmd);
            }
        }
    }
    @SuppressWarnings({"rawtypes", "unchecked"})
    LifecycleEventManager<Plugin> lifecycle(Plugin plugin) {
        return Views.of(LifecycleEventManager.class, "Paper lifecycle", (m, a) -> {
            if (m.equals("registerEventHandler") && a.length == 2 && a[0] == LifecycleEvents.COMMANDS) {
                paper.add(new PaperHandler(plugin, (LifecycleEventHandler)a[1]));
                return null;
            }
            throw Views.unsupported("Paper lifecycle", m);
        });
    }
    private Plugin commandOwner(Command command) {
        if (command instanceof org.bukkit.command.PluginIdentifiableCommand identified) return identified.getPlugin();
        ClassLoader origin=command.getClass().getClassLoader();
        if (origin instanceof PluginFile.Loader loader) return loader.plugin;
        for(var loader:loaders.values())if(loader.owns(origin))return loader.plugin;
        return null;
    }
    void bindCommands() {
        if(dispatcher==null)return;
        for (var entry : List.copyOf(commands.entrySet())) {
            var cmd=entry.getValue(); var name=entry.getKey(); var owner=commandOwner(cmd);
            if(owner!=null && !owner.isEnabled())continue;
            register(name,owner,cmd::testPermissionSilent,
                (source,args)->cmd.execute(views.sender(source),name,args)?1:0,
                (source,args)->cmd.tabComplete(views.sender(source),name,args));
        }
    }
    boolean dispatch(CommandSender sender,String line) {
        line=line.stripLeading();
        if (line.startsWith("/"))line=line.substring(1).stripLeading();
        if (line.isEmpty())return false;
        int space=line.indexOf(' ');
        String name=(space<0 ? line : line.substring(0,space)).toLowerCase(Locale.ROOT);
        line=name+(space<0 ? "" : line.substring(space));
        var player=sender instanceof org.bukkit.entity.Player p?game.getPlayerList().getPlayer(p.getUniqueId()):null;
        var source=player!=null ? player.createCommandSourceStack() :
            sender instanceof org.bukkit.command.ConsoleCommandSender ? game.createCommandSourceStack() :
            views.remoteSource(sender);
        if(source==null)return views.dispatchMapped(sender,line);
        if(dispatcher==null || dispatcher.getRoot().getChild(name)==null)return views.dispatchMapped(sender,line);
        game.getCommands().performPrefixedCommand(source,line);
        return true;
    }
    @SuppressWarnings({"rawtypes", "unchecked"})
    private void bind() {
        bindCommands();
        for (var entry : List.copyOf(paper)) {
            if(!entry.plugin.isEnabled())continue;
            var registrar =
                Views.of(io.papermc.paper.command.brigadier.Commands.class, "Paper commands", (m, a) -> {
                    if(m.equals("register")){
                        for(Object v:a)if(v instanceof com.mojang.brigadier.tree.LiteralCommandNode tree){
                            var labels=new LinkedHashSet<String>();labels.add(tree.getLiteral());labels.add(entry.plugin.getName().toLowerCase(Locale.ROOT)+":"+tree.getLiteral());
                            for(Object param:a)if(param instanceof Collection<?> aliases)for(var alias:aliases)labels.add(alias.toString());
                            for(var label:labels)installCommand(label,entry.plugin,(com.mojang.brigadier.tree.LiteralCommandNode)PaperTree.convert(tree,label,this::paperSource));
                            return Set.copyOf(labels);
                        }
                    }
                    if (m.equals("register") && a[0] instanceof String name &&
                        a[a.length - 1] instanceof BasicCommand cmd) {
                        Set<String> labels = new LinkedHashSet<>();
                        labels.add(name);
                        labels.add(entry.plugin.getName().toLowerCase(Locale.ROOT) + ":" + name);
                        for (var value : a)
                            if (value instanceof Collection<?> list)
                                for (var s : list)
                                    labels.add(s.toString());
                        for (var label : labels)
                            register(label,entry.plugin,cmd::canUse, (source, args) -> {
                                var paperSource=paperSource(source);
                                cmd.execute(paperSource, args);
                                return 1;
                            },(source,args)->cmd.suggest(paperSource(source),args));
                        return Set.copyOf(labels);
                    }
                    throw Views.unsupported("Paper commands", m);
                });
            Thread thread=Thread.currentThread();
            ClassLoader previous=thread.getContextClassLoader();
            try {
                thread.setContextClassLoader(entry.plugin.getClass().getClassLoader());
                entry.handler.run(Views.of(ReloadableRegistrarEvent.class, "Paper COMMANDS", (m, a) -> {
                if (m.equals("registrar"))
                    return registrar;
                throw Views.unsupported("Paper COMMANDS", m);
                }));
            } catch (VirtualMachineError | ThreadDeath fatal) {
                throw fatal;
            } catch (Throwable failure) {
                LOG.log(java.util.logging.Level.SEVERE,"Command registration failed for "+entry.plugin.getName(),failure);
            } finally {
                thread.setContextClassLoader(previous);
            }
        }
    }
    io.papermc.paper.command.brigadier.CommandSourceStack paperSource(CommandSourceStack source){
        return Views.of(io.papermc.paper.command.brigadier.CommandSourceStack.class,"Paper command source",(m,args)->switch(m){
            case "getSender"->views.sender(source);
            case "getExecutor"->source.getEntity()==null?null:views.entity(source.getEntity());
            case "getPlayerOrThrow"->views.player(source.getPlayerOrException());
            case "getLocation"->{var p=source.getPosition();var rot=source.getRotation();yield new org.bukkit.Location(views.world(source.getLevel()),p.x,p.y,p.z,rot.y,rot.x);}
            default->throw Views.unsupported("Paper command source",m);
        });
    }
    private void register(String name,Plugin owner, Predicate<CommandSender> allowed,
                          ToIntBiFunction<CommandSourceStack, String[]> callback, java.util.function.BiFunction<CommandSourceStack,String[],java.util.Collection<String>> suggest) {
        if(boundCommands.containsKey(name))return;
        var node =
            Commands.literal(name)
                .requires(s -> allowed.test(views.sender(s)))
                .executes(c -> callback.applyAsInt(c.getSource(), new String[0]))
                .then(Commands.argument("args", StringArgumentType.greedyString())
                          .suggests((ctx,b)->{String raw=b.getRemaining();var out=b.createOffset(b.getStart()+raw.lastIndexOf(' ')+1);
                              var options=suggest.apply(ctx.getSource(),raw.split(" +",-1));
                              if(options!=null)for(String option:options)if(option!=null && option.toLowerCase(Locale.ROOT).startsWith(out.getRemainingLowerCase()))out.suggest(option);return out.buildFuture();})
                          .executes(c
                                    -> callback.applyAsInt(
                                        c.getSource(), StringArgumentType.getString(c, "args").split(" +"))));
        installCommand(name,owner,node.build());
    }
    void listen(Listener listener, Plugin owner) {
        PluginEvents.listen(listener, owner);
    }
    private static final boolean AUDIT = Boolean.getBoolean("mc.unity.contentQA");
    private final Set<Class<?>> emitted = java.util.concurrent.ConcurrentHashMap.newKeySet();
    void fire(Event event) {
        PluginEvents.fire(event, game.isSameThread());
        if (AUDIT && emitted.add(event.getClass()))
            LOG.info("Unity Bukkit game event " + event.getClass().getName());
    }
    @Override
    public net.minecraft.network.chat.Component playerMessage(net.minecraft.network.chat.Component original,
                                                              ServerPlayer player, boolean join) {
        try {
            if (join)
                levels.put(player.getUUID(), player.experienceLevel);
            else
                levels.remove(player.getUUID());
            if (views == null || enabled.isEmpty())
                return original;
            var handlers = join ? org.bukkit.event.player.PlayerJoinEvent.getHandlerList()
                                : org.bukkit.event.player.PlayerQuitEvent.getHandlerList();
            if (handlers.getRegisteredListeners().length == 0)
                return original;
            var ops =
                player.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
            var serializer = net.kyori.adventure.text.serializer.gson.GsonComponentSerializer.gson();
            var component =
                original == null
                    ? null
                    : serializer.deserializeFromTree(
                          net.minecraft.network.chat.ComponentSerialization.CODEC.encodeStart(ops, original)
                              .getOrThrow());
            net.kyori.adventure.text.Component changed;
            if (join) {
                var event = new org.bukkit.event.player.PlayerJoinEvent(views.player(player), component);
                fire(event);
                changed = event.joinMessage();
            } else {
                var event = new org.bukkit.event.player.PlayerQuitEvent(
                    views.player(player), component,
                    org.bukkit.event.player.PlayerQuitEvent.QuitReason.DISCONNECTED);
                fire(event);
                changed = event.quitMessage();
            }
            if (changed == null)
                return null;
            return Objects.equals(component, changed) ? original
                                                      : net.minecraft.network.chat.ComponentSerialization.CODEC
                                                            .parse(ops, serializer.serializeToTree(changed))
                                                            .getOrThrow();
        } finally {
            if(!join)mc.unity.runtime.EntityPresentation.forgetViewer(player.getUUID()); if (!join && views != null) {life.forget(player);playerEvents.forget(player.getUUID());views.forget(player.getUUID());} }
    }
    @Override
    public boolean changeSlot(ServerPlayer player, int slot) {
        if (views == null ||
            org.bukkit.event.player.PlayerItemHeldEvent.getHandlerList().getRegisteredListeners().length == 0)
            return true;
        var prev = player.getInventory().getSelectedSlot();
        var event = new org.bukkit.event.player.PlayerItemHeldEvent(views.player(player), prev, slot);
        fire(event);
        if (event.isCancelled())
            player.connection.send(
                new net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket(prev));
        return !event.isCancelled();
    }
    @Override
    public void chunkLoad(net.minecraft.world.level.chunk.LevelChunk chunk, boolean fresh) {
        if (views != null && ChunkLoadEvent.getHandlerList().getRegisteredListeners().length > 0) {
            var pos = chunk.getPos();
            fire(new ChunkLoadEvent(views.chunk((ServerLevel)chunk.getLevel(), pos.x(), pos.z()), fresh));
        }
    }
    @Override
    public boolean allowMode(ServerPlayer player, net.minecraft.world.level.GameType type) {
        if (views == null || org.bukkit.event.player.PlayerGameModeChangeEvent.getHandlerList()
                                     .getRegisteredListeners()
                                     .length == 0)
            return true;
        var e = new org.bukkit.event.player.PlayerGameModeChangeEvent(views.player(player),
                                                                      GameMode.valueOf(type.name()));
        fire(e);
        if (e.isCancelled() && e.cancelMessage() != null)
            views.player(player).sendMessage(e.cancelMessage());
        return !e.isCancelled();
    }
    @Override
    public boolean allowFlight(ServerPlayer player, boolean flying) {
        if (views == null || org.bukkit.event.player.PlayerToggleFlightEvent.getHandlerList()
                                     .getRegisteredListeners()
                                     .length == 0)
            return true;
        var e = new org.bukkit.event.player.PlayerToggleFlightEvent(views.player(player), flying);
        fire(e);
        if (e.isCancelled())
            player.onUpdateAbilities();
        return !e.isCancelled();
    }
    @Override
    public boolean movesItems(){return views!=null && org.bukkit.event.inventory.InventoryMoveItemEvent.getHandlerList().getRegisteredListeners().length!=0;}
    public net.minecraft.world.item.ItemStack moveItem(mc.unity.core.HopperTransfers.Endpoint from,mc.unity.core.HopperTransfers.Endpoint to,net.minecraft.world.item.ItemStack item,boolean push){
        return InventoryMoves.fire(this,from,to,item,push);
    }
    public float acceptedDamage(net.minecraft.world.entity.LivingEntity target, net.minecraft.world.damagesource.DamageSource source,
                                float amount,float previous) {
        if(enabled.isEmpty() || org.bukkit.event.entity.EntityDamageEvent.getHandlerList().getRegisteredListeners().length==0)return amount;
        return DamageEvents.fire(this,target,source,amount,previous);
    }
    public net.minecraft.world.item.ItemStack dispense(net.minecraft.core.dispenser.BlockSource source, net.minecraft.core.BlockPos target, net.minecraft.world.item.ItemStack offered) {
        if(enabled.isEmpty() || org.bukkit.event.block.BlockDispenseEvent.getHandlerList().getRegisteredListeners().length==0)return offered;
        var event=new org.bukkit.event.block.BlockDispenseEvent(views.blocks.block(source.level(),source.pos()),
            new BlockViews.Stack(offered),new org.bukkit.util.Vector(target.getX(),target.getY(),target.getZ()));
        fire(event);
        if(event.isCancelled())return null;
        var chosen=BlockViews.Stack.nativeCopy(event.getItem());
        return net.minecraft.world.item.ItemStack.matches(offered,chosen)?offered:chosen;
    }
    public net.minecraft.world.level.block.state.BlockState cauldron(ServerPlayer p,net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState proposed,String change) {
        if(enabled.isEmpty() || org.bukkit.event.block.CauldronLevelChangeEvent.getHandlerList().getRegisteredListeners().length==0)return proposed;
        var next=new java.util.concurrent.atomic.AtomicReference<>(proposed);
        var reason=org.bukkit.event.block.CauldronLevelChangeEvent.ChangeReason.valueOf(change);
        var event=new org.bukkit.event.block.CauldronLevelChangeEvent(views.blocks.block(p.level(),pos),views.player(p),reason,
            views.blocks.snapshot(p.level(),pos,next));
        fire(event);return event.isCancelled()?null:next.get();
    }
    public boolean observesCauldron() {
        return !enabled.isEmpty() && org.bukkit.event.block.CauldronLevelChangeEvent.getHandlerList().getRegisteredListeners().length!=0;
    }
    public boolean observesBucket(boolean fill) {
        var handlers=fill ? org.bukkit.event.player.PlayerBucketFillEvent.getHandlerList() : org.bukkit.event.player.PlayerBucketEmptyEvent.getHandlerList();
        return !enabled.isEmpty() && handlers.getRegisteredListeners().length!=0;
    }
    public net.minecraft.world.item.ItemStack bucket(ServerPlayer player,net.minecraft.core.BlockPos target,
            net.minecraft.world.phys.BlockHitResult hit,net.minecraft.world.InteractionHand hand,boolean fill,
            net.minecraft.world.item.ItemStack result) {
        var handlers=fill ? org.bukkit.event.player.PlayerBucketFillEvent.getHandlerList() : org.bukkit.event.player.PlayerBucketEmptyEvent.getHandlerList();
        if(enabled.isEmpty() || handlers.getRegisteredListeners().length==0)return result;
        var p=views.player(player);
        var affected=views.blocks.block(player.level(),target);
        var clicked=views.blocks.block(player.level(),hit.getBlockPos());
        var face=org.bukkit.block.BlockFace.valueOf(hit.getDirection().name());
        var slot=hand==net.minecraft.world.InteractionHand.MAIN_HAND ? org.bukkit.inventory.EquipmentSlot.HAND : org.bukkit.inventory.EquipmentSlot.OFF_HAND;
        var material=new BlockViews.Stack(player.getItemInHand(hand)).getType();
        var offered=new BlockViews.Stack(result);
        org.bukkit.event.player.PlayerBucketEvent event=fill ?
            new org.bukkit.event.player.PlayerBucketFillEvent(p,affected,clicked,face,material,offered,slot) :
            new org.bukkit.event.player.PlayerBucketEmptyEvent(p,affected,clicked,face,material,offered,slot);
        fire(event);
        if(event.isCancelled())return null;
        var chosen=BlockViews.Stack.nativeCopy(event.getItemStack());
        return net.minecraft.world.item.ItemStack.matches(result,chosen) ? result : chosen;
    }
    public boolean shoot(net.minecraft.world.entity.LivingEntity shooter,net.minecraft.world.item.ItemStack bow,
                         net.minecraft.world.item.ItemStack ammo,net.minecraft.world.entity.projectile.Projectile projectile,
                         net.minecraft.world.InteractionHand hand,float force) {
        if(enabled.isEmpty() || org.bukkit.event.entity.EntityShootBowEvent.getHandlerList().getRegisteredListeners().length==0)return true;
        var entity=views.entity(projectile);
        var event=new org.bukkit.event.entity.EntityShootBowEvent((org.bukkit.entity.LivingEntity)views.entity(shooter),
            new BlockViews.Stack(bow),new BlockViews.Stack(ammo),entity,
            hand==net.minecraft.world.InteractionHand.MAIN_HAND ? org.bukkit.inventory.EquipmentSlot.HAND : org.bukkit.inventory.EquipmentSlot.OFF_HAND,force,true);
        fire(event);
        return !event.isCancelled() && event.getProjectile()==entity;
    }
    public boolean launch(net.minecraft.world.entity.projectile.Projectile projectile) {
        if(enabled.isEmpty() || org.bukkit.event.entity.ProjectileLaunchEvent.getHandlerList().getRegisteredListeners().length==0)return true;
        var event=new org.bukkit.event.entity.ProjectileLaunchEvent((org.bukkit.entity.Projectile)views.entity(projectile));
        fire(event);return !event.isCancelled();
    }
    public boolean hit(net.minecraft.world.entity.projectile.Projectile projectile,net.minecraft.world.phys.HitResult hit) {
        if(enabled.isEmpty() || org.bukkit.event.entity.ProjectileHitEvent.getHandlerList().getRegisteredListeners().length==0)return true;
        var block=hit instanceof net.minecraft.world.phys.BlockHitResult b ? views.blocks.block((net.minecraft.server.level.ServerLevel)projectile.level(),b.getBlockPos()) : null;
        var face=hit instanceof net.minecraft.world.phys.BlockHitResult b ? org.bukkit.block.BlockFace.valueOf(b.getDirection().name()) : null;
        var target=hit instanceof net.minecraft.world.phys.EntityHitResult e ? views.entity(e.getEntity()) : null;
        var event=new org.bukkit.event.entity.ProjectileHitEvent((org.bukkit.entity.Projectile)views.entity(projectile),target,block,face);
        fire(event);return !event.isCancelled();
    }
    @Override
    public boolean containerInput(ServerPlayer player, net.minecraft.network.protocol.game.ServerboundContainerClickPacket packet) {
        return !enabled.isEmpty() && InventoryEvents.input(this, player, packet);
    }
    @Override
    public void levelTick(ServerPlayer player) {
        if (views == null || !levels.containsKey(player.getUUID()))
            return;
        int old = levels.get(player.getUUID());
        if (old == player.experienceLevel)
            return;
        levels.put(player.getUUID(), player.experienceLevel);
        if (org.bukkit.event.player.PlayerLevelChangeEvent.getHandlerList().getRegisteredListeners().length >
            0)
            fire(new org.bukkit.event.player.PlayerLevelChangeEvent(views.player(player), old,
                                                                    player.experienceLevel));
    }
    @Override
    public void worldSave(ServerLevel level) {
        if (views != null && WorldSaveEvent.getHandlerList().getRegisteredListeners().length > 0)
            fire(new WorldSaveEvent(views.world(level)));
    }
    @Override
    public boolean saveUnloadingChunk(net.minecraft.world.level.chunk.LevelChunk chunk) {
        if (views == null || ChunkUnloadEvent.getHandlerList().getRegisteredListeners().length == 0)
            return true;
        var pos = chunk.getPos();
        var event = new ChunkUnloadEvent(views.chunk((ServerLevel)chunk.getLevel(), pos.x(), pos.z()), true);
        fire(event);
        return event.isSaveChunk();
    }
    @Override
    public void tick(MinecraftServer game) {
        if (views != null)
            views.tick();
    }
    @Override
    public void entityUntracked(net.minecraft.world.entity.Entity e) { if (views!=null) views.forget(e); }
    net.minecraft.network.chat.Component nativeReason(net.kyori.adventure.text.Component rich) {
        if(rich==null)return net.minecraft.network.chat.Component.empty();
        var json=net.kyori.adventure.text.serializer.gson.GsonComponentSerializer.gson().serializeToTree(rich);
        return net.minecraft.network.chat.ComponentSerialization.CODEC.parse(game.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE),json).getOrThrow();
    }
    @Override public void forgetLogin(ServerPlayer p){if(views!=null)views.forgetIfCurrent(p);}
    @Override public net.minecraft.network.chat.Component preLogin(com.mojang.authlib.GameProfile profile,java.net.InetAddress address,
            String hostname,java.util.function.Consumer<com.mojang.authlib.GameProfile> update) {
        if(org.bukkit.event.player.AsyncPlayerPreLoginEvent.getHandlerList().getRegisteredListeners().length==0)return null;
        var event=new org.bukkit.event.player.AsyncPlayerPreLoginEvent(profile.name(),address,address,profile.id(),false,LoginProfiles.view(profile),hostname,null);
        fire(event);
        if(event.getLoginResult()!=org.bukkit.event.player.AsyncPlayerPreLoginEvent.Result.ALLOWED)
            return nativeReason(event.kickMessage());
        var revised=LoginProfiles.nativeProfile(event.getPlayerProfile());
        // Authentication and save ownership remain bound to the profile verified by vanilla.
        update.accept(new com.mojang.authlib.GameProfile(profile.id(),profile.name(),revised.properties()));
        return null;
    }
    @Override public net.minecraft.network.chat.Component login(ServerPlayer raw,java.net.InetAddress address){
        if (org.bukkit.event.player.PlayerLoginEvent.getHandlerList().getRegisteredListeners().length==0)return null;
        var event=new org.bukkit.event.player.PlayerLoginEvent(views.player(raw),"",address);
        fire(event);
        if(event.getResult()==org.bukkit.event.player.PlayerLoginEvent.Result.ALLOWED)return null;
        views.forget(raw.getUUID());
        return nativeReason(event.kickMessage());
    }
    @Override
    public void worldEvent(ServerLevel level, boolean load) {
        if (views == null) return;
        var w = views.world(level);
        if(load)((ServerFacade)server).worldChanged(w,true);
        if (load) {
            fire(new WorldInitEvent(w));
            if (worldsReady)
                fire(new WorldLoadEvent(w));
        } else try { fire(new WorldUnloadEvent(w)); } finally { ((ServerFacade)server).worldChanged(w,false); views.forget(level); }
    }
    @Override
    public List<String> names() {
        return enabled.stream().map(JavaPlugin::getName).toList();
    }
    void disable(JavaPlugin plugin){
        boolean active=enabled.remove(plugin);
        paper.removeIf(entry->entry.plugin==plugin);
        commands.values().removeIf(command->commandOwner(command)==plugin);
        if(views==null)return;
        if(dispatcher!=null)for(var name:List.copyOf(boundCommands.keySet())){
            if(boundCommands.get(name)!=plugin)continue;
            dropLiteral(dispatcher.getRoot(),name);boundCommands.remove(name);
            var old=displaced.remove(name);if(old!=null)dispatcher.getRoot().addChild(old);
        }
        long start=Boolean.getBoolean("mc.unity.shutdownDiagnostics")?System.nanoTime():0;
        try{
            if(active)fire(new org.bukkit.event.server.PluginDisableEvent(plugin));
        }finally{
            try{plugin.setEnabled(false);}
            catch(Throwable problem){mc.unity.core.Events.shutdownFailure(plugin.getName(),problem);}
            finally{
                views.releasePermissionManager(plugin);
                HandlerList.unregisterAll(plugin);
                views.async.cancelTasks(plugin);views.globalRegion.cancelTasks(plugin);views.region.cancelTasks(plugin);views.tasks.call("cancelTasks",new Object[]{plugin});
                server.getServicesManager().unregisterAll(plugin);
                server.getMessenger().unregisterIncomingPluginChannel(plugin);
                server.getMessenger().unregisterOutgoingPluginChannel(plugin);
                mc.unity.runtime.EntityPresentation.release(plugin);
                if(start!=0)LOG.info("[Unity timings] disable "+plugin.getName()+" "+((System.nanoTime()-start)/1_000_000)+" ms");
            }
        }
    }
    @Override
    public void serverStopping(MinecraftServer game) {
        for(var p:List.copyOf(enabled).reversed())disable(p);
        levels.clear();
        worldsReady = false;
        enabled.clear();
        paper.clear();
        commands.clear();
    }
    @Override
    public void close() {
        if (closed)
            return;
        closed = true;
        commandEvents.close();
        playerEvents.close();
        if (detachRespawn != null) {detachRespawn.run();detachRespawn=null;}
        if (detachGameplay != null) {
            detachGameplay.run();
            detachGameplay = null;
        }
        try {
            if (!enabled.isEmpty())
                serverStopping(game);
        } finally {
            try {
                if (views != null)
                    views.close();
            } finally {
                for (var cl : loaders.values())
                    try {
                        cl.close();
                    } catch (java.io.IOException e) {
                        LOG.warning(e.toString());
                    }
                java.sql.DriverManager.drivers().filter(d -> d.getClass().getClassLoader()==Host.class.getClassLoader())
                    .forEach(d -> {
                        try { java.sql.DriverManager.deregisterDriver(d); }
                        catch (java.sql.SQLException failure) { LOG.warning(failure.toString()); }
                    });
                mc.unity.runtime.EntityPresentation.clear();

                PluginEvents.clearCoverage();
                providers.clear();
                loaders.clear();
                if (current == this)
                    current = null;
            }
        }
    }
    @Override public boolean receivesMobDeaths(){return GameplayEvents.receivesMobDeaths();}
    @Override public void mobDeath(mc.unity.core.LivingFlow.Drops frame){GameplayEvents.death(this,frame);}
    @Override public boolean denyPickup(net.minecraft.world.entity.LivingEntity actor,net.minecraft.world.entity.item.ItemEntity item){
        return GameplayEvents.denyPickup(this,actor,item);
    }
    @Override public net.minecraft.world.entity.LivingEntity mobTarget(net.minecraft.world.entity.Mob actor,net.minecraft.world.entity.LivingEntity target){
        return GameplayEvents.target(this,actor,target);
    }
}
