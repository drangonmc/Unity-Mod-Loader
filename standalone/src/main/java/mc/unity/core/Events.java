package mc.unity.core;
import com.mojang.brigadier.CommandDispatcher;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.commands.*;
import net.minecraft.world.item.CreativeModeTab;

public final class Events {
    public static void shutdownFailure(String owner, Throwable failure) {
        if (failure instanceof VirtualMachineError fatal) throw fatal;
        if (failure instanceof ThreadDeath fatal) throw fatal;
        System.getLogger("mc.unity").log(System.Logger.Level.ERROR, "Stopping callback " + owner, failure);
    }
    public static final class EntityTick {
        public final net.minecraft.world.entity.Entity entity;
        public boolean cancelled;
        EntityTick(net.minecraft.world.entity.Entity entity){this.entity=entity;}
    }
    public static final Signal<EntityTick> ENTITY_TICK_PRE=new Signal<>();
    public static final Signal<net.minecraft.world.entity.Entity> ENTITY_TICK_POST=new Signal<>();
    public static void tickEntity(net.minecraft.world.entity.Entity entity){tickEntity(entity,false);}
    public static void tickPassengerEntity(net.minecraft.world.entity.Entity entity){tickEntity(entity,true);}
    private static void tickEntity(net.minecraft.world.entity.Entity entity,boolean riding){
        if(ENTITY_TICK_PRE.listening()){
            var event=new EntityTick(entity);ENTITY_TICK_PRE.post(event);if(event.cancelled)return;
        }
        if(riding)entity.rideTick();else entity.tick();
        if(ENTITY_TICK_POST.listening())ENTITY_TICK_POST.post(entity);
    }
    public record BrokenBlock(net.minecraft.world.level.Level level, net.minecraft.world.entity.player.Player player,
            net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.block.entity.BlockEntity entity) {}
    public static final Signal<BrokenBlock> BLOCK_BROKEN = new Signal<>(), BLOCK_BREAK_CANCELED = new Signal<>();
    public static final Signal<net.minecraft.core.Registry<?>> REGISTRY = new Signal<>();
    public static final class TickSignal {
        private final CopyOnWriteArrayList<java.util.function.BiConsumer<
            net.minecraft.server.MinecraftServer, java.util.function.BooleanSupplier>> callbacks =
            new CopyOnWriteArrayList<>();
        public void listen(java.util.function.BiConsumer<net.minecraft.server.MinecraftServer,
                                                         java.util.function.BooleanSupplier> listener) {
            callbacks.add(listener);
        }
        public Runnable
        listenScoped(java.util.function.BiConsumer<net.minecraft.server.MinecraftServer,
                                                   java.util.function.BooleanSupplier> listener) {
            callbacks.add(listener);
            return () -> callbacks.remove(listener);
        }
        public void post(net.minecraft.server.MinecraftServer s, java.util.function.BooleanSupplier t) {
            for (var cb : callbacks)
                cb.accept(s, t);
        }
        void clear() {
            callbacks.clear();
        }
    }
    public static final Signal<net.minecraft.server.MinecraftServer> SERVER_ABOUT_TO_START = new Signal<>(),
                                                                     SERVER_STARTING = new Signal<>(),
                                                                     SERVER_STARTED = new Signal<>(),
                                                                     SERVER_STOPPING = new Signal<>(),
                                                                     SERVER_STOPPED = new Signal<>();
    public static final Signal<net.minecraft.server.level.ServerLevel> LEVEL_LOAD = new Signal<>(), LEVEL_SAVE = new Signal<>(),
                                                                       LEVEL_UNLOAD = new Signal<>(),
                                                                       LEVEL_TICK_PRE = new Signal<>(),
                                                                       LEVEL_TICK_POST = new Signal<>();
    public static final Signal<net.minecraft.world.level.Level> CLIENT_LEVEL_LOAD=new Signal<>(), CLIENT_LEVEL_UNLOAD=new Signal<>();
    public static void beforeClientLevel(net.minecraft.world.level.Level previous,net.minecraft.world.level.Level next){
        if(previous!=null && previous!=next)CLIENT_LEVEL_UNLOAD.postDuringShutdown(previous);
    }
    public static void afterClientLevel(net.minecraft.world.level.Level previous,net.minecraft.world.level.Level next){
        if(next!=null && previous!=next)CLIENT_LEVEL_LOAD.post(next);
    }
    public static void savedLevel(net.minecraft.server.level.ServerLevel value){LEVEL_SAVE.postDuringShutdown(value);}
    public static void loadLevel(Object value) {
        LEVEL_LOAD.post((net.minecraft.server.level.ServerLevel)value);
    }
    public static void unloadLevel(net.minecraft.server.level.ServerLevel value) {
        LEVEL_UNLOAD.postDuringShutdown(value);
    }
    public static void beforeLevelTick(net.minecraft.server.level.ServerLevel value) {
        LEVEL_TICK_PRE.post(value);
    }
    public static void afterLevelTick(net.minecraft.server.level.ServerLevel value) {
        LEVEL_TICK_POST.post(value);
    }
    public static final TickSignal SERVER_TICK_PRE = new TickSignal(), SERVER_TICK_POST = new TickSignal();
    public static final Signal<Void> CLIENT_TICK_PRE = new Signal<>(), CLIENT_TICK_POST = new Signal<>();
    public record LevelTick(net.minecraft.world.level.Level level,java.util.function.BooleanSupplier time) {}
    public static void clientTickPre(net.minecraft.world.level.Level level,java.util.function.BooleanSupplier time){
        if(!LEVEL_TIME_PRE.empty())LEVEL_TIME_PRE.post(new LevelTick(level,time));
    }
    public static void clientTickPost(net.minecraft.world.level.Level level,java.util.function.BooleanSupplier time){
        if(!LEVEL_TIME_POST.empty())LEVEL_TIME_POST.post(new LevelTick(level,time));
    }
    public static void clientChunkLoaded(net.minecraft.world.level.chunk.LevelChunk chunk){
        if(chunk!=null && !CHUNK_LOAD.empty())CHUNK_LOAD.post(new ChunkTransition(chunk,false));
    }
    public static final Signal<Actions.Action> CLIENT_BREAK=new Signal<>();
    public static boolean restrictedClientBreak(net.minecraft.world.entity.player.Player p,net.minecraft.world.level.Level level,
            net.minecraft.core.BlockPos pos,net.minecraft.world.level.GameType mode){
        var state=level.getBlockState(pos);
        boolean hard=p.blockActionRestricted(level,pos,mode) || state.getBlock() instanceof net.minecraft.world.level.block.GameMasterBlock && !p.canUseGameMasterBlocks();
        boolean tool=!p.getMainHandItem().canDestroyBlock(state,level,pos,p);
        if(CLIENT_BREAK.empty())return hard || tool;
        var a=Actions.player(Actions.Kind.BREAK,p);a.pos=pos;a.state=state;a.hardDenied=hard;a.initiallyDenied=tool || hard;
        a.level=level;a.cancelled=a.initiallyDenied;
        CLIENT_BREAK.post(a);return hard || a.cancelled;
    }
    public static final Signal<net.minecraft.world.entity.Entity> ENTITY_LOADED=new Signal<>(), ENTITY_UNLOADING=new Signal<>(), ENTITY_LEFT=new Signal<>();
    public static void loadedEntity(net.minecraft.world.entity.Entity entity){if(!ENTITY_LOADED.empty())ENTITY_LOADED.post(entity);}
    public static void unloadingEntity(net.minecraft.world.entity.Entity entity){if(!ENTITY_UNLOADING.empty())ENTITY_UNLOADING.post(entity);}
    public static void leftEntity(net.minecraft.world.entity.Entity entity){if(!ENTITY_LEFT.empty())ENTITY_LEFT.post(entity);}
    public record Equipment(net.minecraft.world.entity.LivingEntity entity,net.minecraft.world.entity.EquipmentSlot slot,
                            net.minecraft.world.item.ItemStack previous,net.minecraft.world.item.ItemStack current){}
    public static final Signal<Equipment> EQUIPMENT=new Signal<>();
    public static void equipmentChange(net.minecraft.world.entity.EquipmentSlot slot,net.minecraft.world.item.ItemStack current,
                                         net.minecraft.world.entity.LivingEntity entity,java.util.Map<net.minecraft.world.entity.EquipmentSlot,net.minecraft.world.item.ItemStack> previous){
        if(!EQUIPMENT.empty())EQUIPMENT.post(new Equipment(entity,slot,previous.get(slot),current));
    }
    public record XpPickup(net.minecraft.world.entity.player.Player player,net.minecraft.world.entity.ExperienceOrb orb,boolean[] decision){}
    public static final Signal<XpPickup> XP_PICKUP=new Signal<>();
    public static boolean pickup(net.minecraft.world.entity.player.Player p,net.minecraft.world.entity.ExperienceOrb orb){
        if(XP_PICKUP.empty())return true;
        var cancelled=new boolean[1];XP_PICKUP.post(new XpPickup(p,orb,cancelled));return !cancelled[0];
    }
    public record Tracking(net.minecraft.world.entity.Entity target,net.minecraft.server.level.ServerPlayer viewer){}
    public static final Signal<Tracking> START_TRACKING=new Signal<>(), STOP_TRACKING=new Signal<>();
    public static void tracking(net.minecraft.world.entity.Entity target,net.minecraft.server.level.ServerPlayer viewer,boolean start){
        var signal=start?START_TRACKING:STOP_TRACKING;
        if(!signal.empty())signal.post(new Tracking(target,viewer));
    }
    public record ChunkTransition(net.minecraft.world.level.chunk.LevelChunk chunk,boolean fresh) {}
    public static final Signal<LevelTick> LEVEL_TIME_PRE=new Signal<>(),LEVEL_TIME_POST=new Signal<>();
    public static final Signal<ChunkTransition> CHUNK_LOAD=new Signal<>();
    public static final Signal<net.minecraft.world.level.chunk.LevelChunk> CHUNK_UNLOAD=new Signal<>();
    public static final class Joining {
        public final net.minecraft.world.entity.Entity entity;
        public final boolean loaded;
        public boolean cancelled;
        Joining(net.minecraft.world.entity.Entity entity,boolean loaded){this.entity=entity;this.loaded=loaded;}
    }
    public static final Signal<Joining> ENTITY_JOIN=new Signal<>();
    public static boolean joinEntity(Object object,boolean loaded){
        if(!(object instanceof net.minecraft.world.entity.Entity entity))return true;
        if(!ENTITY_JOIN.empty()){var joining=new Joining(entity,loaded);ENTITY_JOIN.post(joining);if(joining.cancelled)return false;}
        return mc.unity.runtime.WorldActions.allowed(entity,loaded);
    }
    public static void beforeLevelTick(net.minecraft.server.level.ServerLevel level,java.util.function.BooleanSupplier time) {
        beforeLevelTick(level);if(!LEVEL_TIME_PRE.empty())LEVEL_TIME_PRE.post(new LevelTick(level,time));
    }
    public static void afterLevelTick(net.minecraft.server.level.ServerLevel level,java.util.function.BooleanSupplier time) {
        if(!LEVEL_TIME_POST.empty())LEVEL_TIME_POST.post(new LevelTick(level,time));afterLevelTick(level);
    }
    public static void chunkUnloaded(net.minecraft.world.level.chunk.LevelChunk chunk){CHUNK_UNLOAD.post(chunk);}
    public record Conversion(net.minecraft.world.entity.LivingEntity original,net.minecraft.world.entity.LivingEntity outcome){}
    public static final Signal<Conversion> CONVERTED=new Signal<>();
    public static final Signal<Void> GAME_SHUTDOWN=new Signal<>();
    public static void converted(net.minecraft.world.entity.Mob outcome,net.minecraft.world.entity.Mob original){
        if(outcome!=null && !original.level().isClientSide() && !CONVERTED.empty())CONVERTED.post(new Conversion(original,outcome));
    }
    public static void gameShutdown(){GAME_SHUTDOWN.postDuringShutdown(null);}
    public record Respawn(net.minecraft.server.level.ServerPlayer old,net.minecraft.server.level.ServerPlayer player,boolean alive){}
    public static final Signal<Respawn> RESTORED=new Signal<>(), RESPAWNED=new Signal<>();
    public static final Signal<net.minecraft.server.network.ServerGamePacketListenerImpl> PLAY_INIT=new Signal<>();
    public static void restored(net.minecraft.server.level.ServerPlayer old,net.minecraft.server.level.ServerPlayer player,boolean alive){if(!RESTORED.empty())RESTORED.post(new Respawn(old,player,alive));}
    public static void respawned(net.minecraft.server.level.ServerPlayer old,net.minecraft.server.level.ServerPlayer player,boolean alive){if(!RESPAWNED.empty())RESPAWNED.post(new Respawn(old,player,alive));}
    public static void playInit(net.minecraft.server.network.ServerGamePacketListenerImpl listener){PLAY_INIT.post(listener);}
    public static final Signal<net.minecraft.server.level.ServerPlayer> PLAYER_LOGIN = new Signal<>(),
                                                                        PLAYER_LOGOUT = new Signal<>();
    public static void about(net.minecraft.server.MinecraftServer s) {
        SERVER_ABOUT_TO_START.post(s);
    }
    public static void starting(net.minecraft.server.MinecraftServer s) {
        SERVER_STARTING.post(s);
    }
    public static void started(net.minecraft.server.MinecraftServer s) {
        SERVER_STARTED.post(s);
    }
    public static void stopping(net.minecraft.server.MinecraftServer s) {
        if(s.isDedicatedServer())gameShutdown();
        SERVER_STOPPING.postDuringShutdown(s);
    }
    public static void stopped(net.minecraft.server.MinecraftServer s) {
        SERVER_STOPPED.postDuringShutdown(s);
    }
    public static void tickPre(net.minecraft.server.MinecraftServer s,
                               java.util.function.BooleanSupplier time) {
        SERVER_TICK_PRE.post(s, time);
    }
    public static void tickPost(net.minecraft.server.MinecraftServer s,
                                java.util.function.BooleanSupplier time) {
        SERVER_TICK_POST.post(s, time);
    }
    public static void clientPre() {
        CLIENT_TICK_PRE.post(null);
    }
    public static void clientPost() {
        CLIENT_TICK_POST.post(null);
    }
    public static void joined(net.minecraft.server.level.ServerPlayer p) {
        PLAYER_LOGIN.post(p);
    }
    public static void left(net.minecraft.server.level.ServerPlayer p) {
        PLAYER_LOGOUT.post(p);
    }
    public record BlockEntityChange(net.minecraft.world.level.block.entity.BlockEntity entity,
                                    net.minecraft.server.level.ServerLevel level) {}
    public static final Signal<BlockEntityChange> BLOCK_ENTITY_LOAD = new Signal<>(), BLOCK_ENTITY_UNLOAD =
                                                                                          new Signal<>();
    public static void loadBlockEntity(Object old, net.minecraft.world.level.block.entity.BlockEntity next) {
        if (next != old && next.getLevel() instanceof net.minecraft.server.level.ServerLevel level)
            BLOCK_ENTITY_LOAD.post(new BlockEntityChange(next, level));
    }
    public static void unloadBlockEntity(Object old) {
        if (old instanceof net.minecraft.world.level.block.entity.BlockEntity be &&
            be.getLevel() instanceof net.minecraft.server.level.ServerLevel level)
            BLOCK_ENTITY_UNLOAD.post(new BlockEntityChange(be, level));
    }
    public record Death(net.minecraft.world.entity.LivingEntity entity,
                        net.minecraft.world.damagesource.DamageSource source) {}
    public static final Signal<Death> AFTER_DEATH = new Signal<>();
    public static void died(net.minecraft.world.entity.LivingEntity entity,
                            net.minecraft.world.damagesource.DamageSource source) {
        if (!entity.level().isClientSide() && !AFTER_DEATH.empty())
            AFTER_DEATH.post(new Death(entity, source));
    }
    public static final Signal<Void> CLIENT_BEFORE_OPTIONS = new Signal<>();
    public static void clientBeforeOptions() {
        PlayNetwork.duringClientInitialization(()->CLIENT_BEFORE_OPTIONS.post(null));
    }
    public static final Signal<Void> PLAY_REGISTRATION = new Signal<>();
    public static final Signal<Void> PLAY_HANDLERS = new Signal<>();
    public record CommandsReady(CommandDispatcher<CommandSourceStack> dispatcher,
                                Commands.CommandSelection selection, CommandBuildContext context) {}
    public record Tooltip(net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.player.Player player,
                          net.minecraft.world.item.Item.TooltipContext context,
                          net.minecraft.world.item.TooltipFlag flag,
                          java.util.List<net.minecraft.network.chat.Component> lines) {}
    public static final Signal<Tooltip> TOOLTIP = new Signal<>();
    public static java.util.List<net.minecraft.network.chat.Component>
    tooltip(java.util.List<net.minecraft.network.chat.Component> original,
            net.minecraft.world.item.ItemStack stack, net.minecraft.world.item.Item.TooltipContext context,net.minecraft.world.entity.player.Player player,
            net.minecraft.world.item.TooltipFlag flag) {
        if (TOOLTIP.empty())
            return original;
        var result = new java.util.ArrayList<>(original);
        TOOLTIP.post(new Tooltip(stack,player,context,flag,result));
        return result;
    }
    public record Tab(CreativeModeTab tab,Object output,CreativeModeTab.ItemDisplayParameters parameters) {
        public Tab(CreativeModeTab tab,Object output){this(tab,output,null);}
    }
    public static final Signal<Void> INIT = new Signal<>(), CLIENT_SETUP = new Signal<>();
    public static final Signal<CommandsReady> COMMANDS = new Signal<>();
    public static final Signal<Tab> CREATIVE = new Signal<>();
    public static final class Signal<T> {
        private record Slot<T>(byte priority, Consumer<T> consumer) {}
        private final CopyOnWriteArrayList<Slot<T>> listeners = new CopyOnWriteArrayList<>();
        public synchronized Runnable listen(byte priority, Consumer<T> cb) {
            var slot = new Slot<>(priority, cb);
            int i = 0;
            while (i < listeners.size() && listeners.get(i).priority >= priority)
                i++;
            listeners.add(i, slot);
            return () -> remove(slot);
        }
        private synchronized void remove(Slot<T> slot) {
            listeners.remove(slot);
        }

        public boolean empty() {
            return listeners.isEmpty();
        }
        public Runnable listen(Consumer<T> listener) {
            return listen((byte)0, listener);
        }
        public boolean listening(){return !listeners.isEmpty();}
        public void postDuringShutdown(T event) {
            for (var slot : listeners) {
                try { slot.consumer.accept(event); }
                catch (Throwable failure) { shutdownFailure(slot.consumer.getClass().getName(), failure); }
            }
        }
        public void postAt(byte priority,T event) {
            for(var slot:listeners)if(slot.priority==priority)slot.consumer.accept(event);
        }
        public void post(T event) {
            for (var listener : listeners)
                listener.consumer.accept(event);
        }
        public synchronized void clear() {
            listeners.clear();
        }
    }
    static void clear() {
        for (var s : java.util.List.of(ENTITY_TICK_PRE,ENTITY_TICK_POST,SERVER_ABOUT_TO_START, SERVER_STARTING, SERVER_STARTED,
                                       SERVER_STOPPING, SERVER_STOPPED, CLIENT_TICK_PRE, CLIENT_TICK_POST,
                                       PLAYER_LOGIN, PLAYER_LOGOUT, RESTORED, RESPAWNED, PLAY_INIT))
            s.clear();
        LEVEL_LOAD.clear();
        LEVEL_SAVE.clear();CLIENT_LEVEL_LOAD.clear();CLIENT_LEVEL_UNLOAD.clear();
        LEVEL_UNLOAD.clear();
        REGISTRY.clear(); BLOCK_BROKEN.clear(); BLOCK_BREAK_CANCELED.clear();
        CLIENT_BREAK.clear();LEVEL_TIME_PRE.clear();LEVEL_TIME_POST.clear();CHUNK_LOAD.clear();CHUNK_UNLOAD.clear();XP_PICKUP.clear();ENTITY_JOIN.clear();ENTITY_LOADED.clear();ENTITY_UNLOADING.clear();ENTITY_LEFT.clear();EQUIPMENT.clear();START_TRACKING.clear();STOP_TRACKING.clear();
        LEVEL_TICK_PRE.clear();
        LEVEL_TICK_POST.clear();
        SERVER_TICK_PRE.clear();
        SERVER_TICK_POST.clear();
        BLOCK_ENTITY_LOAD.clear();
        BLOCK_ENTITY_UNLOAD.clear();
        Reloads.COLLECT.clear();ResourceCallbacks.clear();
        TOOLTIP.clear();
        AFTER_DEATH.clear();
        Actions.clear();
        PLAY_REGISTRATION.clear();PLAY_HANDLERS.clear();
        INIT.clear();
        CLIENT_SETUP.clear();
        CONVERTED.clear();GAME_SHUTDOWN.clear();
        CLIENT_BEFORE_OPTIONS.clear();
        COMMANDS.clear();
        CREATIVE.clear();
    }
}
