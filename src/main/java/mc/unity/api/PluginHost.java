package mc.unity.api;

import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

public interface PluginHost extends UnityMod, ProtectionEvents, AutoCloseable {
    default net.minecraft.world.level.block.entity.SignText editSign(net.minecraft.server.level.ServerPlayer player,
            net.minecraft.world.level.block.entity.SignBlockEntity sign, boolean front,
            net.minecraft.world.level.block.entity.SignText proposed) {return proposed;}
    default int redstone(ServerLevel level, net.minecraft.core.BlockPos pos, int old, int proposed) {return proposed;}
    default void initializePlugins(java.nio.file.Path primary,java.nio.file.Path instance) throws Exception {initialize(primary);}
    default String consoleCommand(net.minecraft.commands.CommandSourceStack source,String command,boolean remote) {return command;}
    default boolean suggestions(net.minecraft.server.level.ServerPlayer player,net.minecraft.network.protocol.game.ServerboundCommandSuggestionPacket request,Runnable original){return false;}
    default boolean sendCommandTree(net.minecraft.server.level.ServerPlayer player,com.mojang.brigadier.tree.RootCommandNode<net.minecraft.commands.CommandSourceStack> root,
            net.minecraft.network.protocol.game.ClientboundCommandsPacket.NodeInspector<net.minecraft.commands.CommandSourceStack> inspector){return false;}
    default void worldChanged(net.minecraft.server.level.ServerPlayer player,ServerLevel from) {}
    default boolean chat(net.minecraft.server.level.ServerPlayer p,net.minecraft.network.chat.PlayerChatMessage message,net.minecraft.network.chat.ChatType.Bound bound){return false;}
    default String command(net.minecraft.server.level.ServerPlayer p,String input){return input;}
    default boolean move(net.minecraft.server.level.ServerPlayer p,double x,double y,double z,float yaw,float pitch,double fromX,double fromY,double fromZ,float oldYaw,float oldPitch){return true;}
    default net.minecraft.world.level.portal.TeleportTransition teleport(net.minecraft.server.level.ServerPlayer p,net.minecraft.world.level.portal.TeleportTransition transition,String cause){return transition;}
    default boolean itemMerge(net.minecraft.world.entity.item.ItemEntity moved,net.minecraft.world.entity.item.ItemEntity target){return true;}
    default boolean collectItem(net.minecraft.world.Container inventory,net.minecraft.world.entity.item.ItemEntity item){return true;}
    default boolean ride(net.minecraft.world.entity.Entity rider,net.minecraft.world.entity.Entity vehicle,boolean enter,boolean cancellable){return true;}
    default float vehicleDamage(net.minecraft.world.entity.Entity raw,net.minecraft.world.damagesource.DamageSource source,float amount){return amount;}
    default boolean vehicleDestroy(net.minecraft.world.entity.Entity raw,net.minecraft.world.damagesource.DamageSource source){return true;}
    default boolean portalContact(net.minecraft.world.entity.Entity raw,net.minecraft.core.BlockPos pos,boolean end){return true;}
    default boolean powered(net.minecraft.world.entity.monster.Creeper raw,net.minecraft.world.entity.LightningBolt bolt){return true;}
    default boolean breakDoor(net.minecraft.world.entity.Mob raw,net.minecraft.core.BlockPos pos){return true;}
    default net.minecraft.world.level.block.state.BlockState snow(net.minecraft.world.entity.Entity mob,net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState next){return next;}
    default boolean entityPlace(net.minecraft.world.entity.Entity raw,net.minecraft.server.level.ServerPlayer player,
            net.minecraft.core.BlockPos pos,net.minecraft.core.Direction face,net.minecraft.world.InteractionHand hand){return true;}
    default boolean bucketEntity(net.minecraft.world.entity.LivingEntity mob,net.minecraft.server.level.ServerPlayer player,
            net.minecraft.world.InteractionHand hand,net.minecraft.world.item.ItemStack result){return true;}
    default int blockDamage(net.minecraft.server.level.ServerPlayer player,net.minecraft.core.BlockPos pos,net.minecraft.core.Direction face,
            boolean instant){return 0;}
    default boolean physical(net.minecraft.world.entity.Entity entity,net.minecraft.core.BlockPos pos){return true;}
    default boolean glide(net.minecraft.world.entity.LivingEntity entity,boolean enabled){return true;}
    default boolean tame(net.minecraft.world.entity.LivingEntity entity,net.minecraft.server.level.ServerPlayer player){return true;}
    default boolean tie(net.minecraft.world.entity.Entity entity,net.minecraft.world.entity.Entity holder,
            net.minecraft.server.level.ServerPlayer player,net.minecraft.world.InteractionHand hand){return true;}
    default int untie(net.minecraft.world.entity.Entity entity,net.minecraft.server.level.ServerPlayer player,
            net.minecraft.world.InteractionHand hand,boolean drop,String reason){return drop?1:0;}
    default int fishing(net.minecraft.world.entity.projectile.FishingHook hook,net.minecraft.server.level.ServerPlayer player,
            net.minecraft.world.entity.Entity caught,net.minecraft.world.InteractionHand hand,String state,int xp){return xp;}
    default boolean potionListeners(boolean cloud){return false;}
    default java.util.Map<net.minecraft.world.entity.LivingEntity,Double> splash(net.minecraft.world.entity.Entity entity,
            net.minecraft.world.phys.HitResult hit,java.util.Map<net.minecraft.world.entity.LivingEntity,Double> targets){return targets;}
    default boolean lingering(net.minecraft.world.entity.Entity entity,net.minecraft.world.phys.HitResult hit,net.minecraft.world.entity.Entity cloud){return true;}
    default java.util.List<net.minecraft.world.entity.LivingEntity> affected(net.minecraft.world.entity.Entity cloud,
            java.util.List<net.minecraft.world.entity.LivingEntity> eligible){return eligible;}
    record Bottle(int xp,boolean effect){}
    default Bottle bottle(net.minecraft.world.entity.Entity raw,net.minecraft.world.phys.HitResult hit,int xp){return new Bottle(xp,true);}
    default net.minecraft.world.item.ItemStack arrow(net.minecraft.world.entity.Entity raw,net.minecraft.server.level.ServerPlayer player,
            net.minecraft.world.item.ItemStack item){return item;}
    default float regain(net.minecraft.world.entity.LivingEntity entity,float health,String reason){return health;}
    /** A negative decision vetoes the change. Zero preserves vanilla merging, 1 or 2 forces or skips an update. */
    default int effect(net.minecraft.world.entity.LivingEntity entity,net.minecraft.world.effect.MobEffectInstance before,
                       net.minecraft.world.effect.MobEffectInstance after,net.minecraft.world.entity.Entity source,String cause,boolean clear){return 0;}
    record Blast(float radius,boolean fire){}
    default Blast prime(net.minecraft.world.entity.Entity entity,float radius,boolean fire){return new Blast(radius,fire);}
    default int ignite(net.minecraft.world.entity.Entity entity,int ticks,net.minecraft.world.entity.Entity source){return ticks;}
    default int durability(net.minecraft.server.level.ServerPlayer player,net.minecraft.world.item.ItemStack stack,int delta){return delta;}
    default boolean swapHands(net.minecraft.server.level.ServerPlayer player){return false;}
    default int food(net.minecraft.server.level.ServerPlayer player,int level,net.minecraft.world.item.ItemStack stack){return level;}
    default net.minecraft.world.item.ItemStack consume(net.minecraft.server.level.ServerPlayer player,
        net.minecraft.world.item.ItemStack stack,net.minecraft.world.InteractionHand hand){return stack.finishUsingItem(player.level(),player);}
    default boolean weather(ServerLevel world,boolean value,boolean thunder,String reason){return true;}
    default boolean decay(ServerLevel world,net.minecraft.core.BlockPos pos){return true;}
    default net.minecraft.world.level.block.state.BlockState environmentalChange(ServerLevel world,net.minecraft.core.BlockPos pos,
        net.minecraft.world.level.block.state.BlockState next,boolean moisture){return next;}
    default void advancement(net.minecraft.server.level.ServerPlayer player,net.minecraft.advancements.AdvancementHolder holder){}
    default boolean creature(net.minecraft.world.entity.Entity entity,String reason){return true;}
    default java.util.List<net.minecraft.core.BlockPos> explode(net.minecraft.world.level.ServerExplosion e,java.util.List<net.minecraft.core.BlockPos> blocks){return blocks;}
    default boolean playerDying(net.minecraft.server.level.ServerPlayer p,net.minecraft.world.damagesource.DamageSource source){return false;}
    default boolean deathEquipment(net.minecraft.server.level.ServerPlayer p){return false;}
    default int deathXp(net.minecraft.server.level.ServerPlayer p,int vanilla){return vanilla;}
    default net.minecraft.network.chat.Component deathMessage(net.minecraft.server.level.ServerPlayer p,net.minecraft.network.chat.Component vanilla){return vanilla;}
    default boolean showDeath(net.minecraft.server.level.ServerPlayer p,boolean original){return original;}
    default void restored(net.minecraft.server.level.ServerPlayer player,net.minecraft.server.level.ServerPlayer old,boolean alive){}
    default net.minecraft.world.level.portal.TeleportTransition respawning(net.minecraft.server.level.ServerPlayer p,net.minecraft.world.level.portal.TeleportTransition t,boolean alive){return t;}
    default boolean menuOpen(net.minecraft.server.level.ServerPlayer p,net.minecraft.world.inventory.AbstractContainerMenu m,net.minecraft.world.MenuProvider provider){return true;}
    default void menuClose(net.minecraft.server.level.ServerPlayer p,String reason){}
    default mc.unity.runtime.PortalHooks.Plan portal(net.minecraft.server.level.ServerPlayer player,mc.unity.runtime.PortalHooks.Plan plan,String reason){return plan;}
    default boolean blockPhysics(ServerLevel world,net.minecraft.core.BlockPos at,net.minecraft.world.level.block.state.BlockState state,net.minecraft.core.BlockPos source){return true;}
    default net.minecraft.world.level.block.state.BlockState blockStage(ServerLevel world,net.minecraft.core.BlockPos pos,net.minecraft.world.level.block.state.BlockState state,boolean grow){return state;}
    default boolean watchesPortals(){return false;}
    default boolean createPortalBlocks(ServerLevel world,java.util.Map<net.minecraft.core.BlockPos,net.minecraft.world.level.block.state.BlockState> blocks,net.minecraft.world.entity.Entity actor,String reason){return true;}
    void tick(MinecraftServer server);
    default void entityUntracked(net.minecraft.world.entity.Entity entity) {}
    default net.minecraft.network.chat.Component preLogin(com.mojang.authlib.GameProfile profile,java.net.InetAddress address){return null;}
    default net.minecraft.network.chat.Component login(net.minecraft.server.level.ServerPlayer p,java.net.InetAddress address){return null;}
    default net.minecraft.network.chat.Component preLogin(com.mojang.authlib.GameProfile profile,java.net.InetAddress address,
            String hostname,java.util.function.Consumer<com.mojang.authlib.GameProfile> update){
        return preLogin(profile,address);
    }
    default void forgetLogin(net.minecraft.server.level.ServerPlayer p) {}
    void worldEvent(ServerLevel level, boolean loaded);
    void aboutToStart(MinecraftServer server);
    net.minecraft.network.chat.Component playerMessage(net.minecraft.network.chat.Component text,
                                                       net.minecraft.server.level.ServerPlayer player,
                                                       boolean join);
    boolean changeSlot(net.minecraft.server.level.ServerPlayer player, int slot);
    boolean allowMode(net.minecraft.server.level.ServerPlayer player,
                      net.minecraft.world.level.GameType type);
    boolean allowFlight(net.minecraft.server.level.ServerPlayer player, boolean flying);
    boolean containerInput(net.minecraft.server.level.ServerPlayer player,
                           net.minecraft.network.protocol.game.ServerboundContainerClickPacket packet);
    default boolean movesItems(){return false;}
    default net.minecraft.world.item.ItemStack moveItem(mc.unity.core.HopperTransfers.Endpoint from,mc.unity.core.HopperTransfers.Endpoint to,net.minecraft.world.item.ItemStack item,boolean push){return item;}
    float acceptedDamage(net.minecraft.world.entity.LivingEntity target, net.minecraft.world.damagesource.DamageSource source, float amount, float previous);
    net.minecraft.world.item.ItemStack dispense(net.minecraft.core.dispenser.BlockSource source, net.minecraft.core.BlockPos target, net.minecraft.world.item.ItemStack offered);
    net.minecraft.world.level.block.state.BlockState cauldron(net.minecraft.server.level.ServerPlayer player, net.minecraft.core.BlockPos pos,
        net.minecraft.world.level.block.state.BlockState proposed, String reason);
    boolean observesCauldron();
    boolean observesBucket(boolean fill);
    net.minecraft.world.item.ItemStack bucket(net.minecraft.server.level.ServerPlayer player, net.minecraft.core.BlockPos target,
        net.minecraft.world.phys.BlockHitResult hit, net.minecraft.world.InteractionHand hand,
        boolean fill, net.minecraft.world.item.ItemStack result);
    boolean shoot(net.minecraft.world.entity.LivingEntity shooter, net.minecraft.world.item.ItemStack bow,
        net.minecraft.world.item.ItemStack ammo, net.minecraft.world.entity.projectile.Projectile projectile,
        net.minecraft.world.InteractionHand hand, float force);
    boolean launch(net.minecraft.world.entity.projectile.Projectile projectile);
    boolean hit(net.minecraft.world.entity.projectile.Projectile projectile, net.minecraft.world.phys.HitResult hit);
    void levelTick(net.minecraft.server.level.ServerPlayer player);
    void chunkLoad(net.minecraft.world.level.chunk.LevelChunk chunk, boolean fresh);
    void worldSave(ServerLevel level);
    boolean saveUnloadingChunk(net.minecraft.world.level.chunk.LevelChunk chunk);
    List<String> names();
    void close();
    default boolean receivesMobDeaths(){return false;}
    default void mobDeath(mc.unity.core.LivingFlow.Drops event){}
    default boolean denyPickup(net.minecraft.world.entity.LivingEntity actor,net.minecraft.world.entity.item.ItemEntity item){return false;}
    default net.minecraft.world.entity.LivingEntity mobTarget(net.minecraft.world.entity.Mob actor,net.minecraft.world.entity.LivingEntity target){return target;}
}
