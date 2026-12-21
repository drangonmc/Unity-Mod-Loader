/* Copyright Forge Development LLC and contributors. SPDX-License-Identifier: LGPL-2.1-only */
package net.minecraftforge.event;
import net.minecraftforge.event.entity.living.AnimalTameEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraftforge.event.level.PistonEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.player.PlayerDestroyItemEvent;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraftforge.event.entity.living.MobSpawnEvent.FinalizeSpawn;

import java.util.Optional;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.portal.PortalShape;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.NoteBlockEvent;
import net.minecraftforge.event.entity.player.BonemealEvent;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.event.level.BlockEvent.BlockToolModificationEvent;
import java.util.List;
import net.minecraftforge.common.util.Result;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.event.entity.EntityMobGriefingEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.ArrowLooseEvent;
import net.minecraftforge.event.entity.player.ArrowNockEvent;
import net.minecraftforge.event.entity.player.PlayerXpEvent;
import net.minecraftforge.event.level.ChunkWatchEvent;
import net.minecraftforge.event.level.ExplosionEvent;
public final class ForgeEventFactory {
    public static int onItemPickup(net.minecraft.world.entity.item.ItemEntity entity, net.minecraft.world.entity.player.Player player) {
        var bus=net.minecraftforge.event.entity.player.EntityItemPickupEvent.BUS;
        if(!bus.hasListeners())return 0;
        if(entity.hasPickUpDelay())return -1;
        var event=new net.minecraftforge.event.entity.player.EntityItemPickupEvent(player,entity);
        if(bus.post(event))return -1;
        return event.getResult()==net.minecraftforge.common.util.Result.ALLOW?1:0;
    }
    public static boolean onItemStackedOn(net.minecraft.world.item.ItemStack carried,net.minecraft.world.item.ItemStack clicked,
            net.minecraft.world.inventory.Slot slot,net.minecraft.world.inventory.ClickAction action,
            net.minecraft.world.entity.player.Player player,net.minecraft.world.entity.SlotAccess access) {
        var bus=ItemStackedOnOtherEvent.BUS;
        return bus.hasListeners() && bus.post(new ItemStackedOnOtherEvent(carried,clicked,slot,action,player,access));
    }

    public static int getItemBurnTime(net.minecraft.world.item.ItemStack stack,int duration,net.minecraft.world.item.crafting.RecipeType<?> recipe){
        var bus=net.minecraftforge.event.furnace.FurnaceFuelBurnTimeEvent.BUS;
        if(!bus.hasListeners())return duration;
        var event=new net.minecraftforge.event.furnace.FurnaceFuelBurnTimeEvent(stack,duration,recipe);
        bus.post(event);return event.getBurnTime();
    }
    public static void onLivingConvert(net.minecraft.world.entity.LivingEntity original, net.minecraft.world.entity.LivingEntity result){
        var bus=net.minecraftforge.event.entity.living.LivingConversionEvent.Post.BUS;
        if(bus.hasListeners())bus.post(new net.minecraftforge.event.entity.living.LivingConversionEvent.Post(original,result));
    }
    public static boolean doPlayerHarvestCheck(net.minecraft.world.entity.player.Player player,BlockState state,boolean vanilla) {
        var bus=net.minecraftforge.event.entity.player.PlayerEvent.HarvestCheck.BUS;
        if (!bus.hasListeners()) return vanilla;
        var event=new net.minecraftforge.event.entity.player.PlayerEvent.HarvestCheck(player,state,vanilla);
        bus.post(event);
        return event.canHarvest();
    }
    public static boolean canLivingConvert(net.minecraft.world.entity.LivingEntity original,net.minecraft.world.entity.EntityType<? extends net.minecraft.world.entity.LivingEntity> result,java.util.function.IntConsumer timer){
        var bus=net.minecraftforge.event.entity.living.LivingConversionEvent.Pre.BUS;
        return !bus.hasListeners() || !bus.post(new net.minecraftforge.event.entity.living.LivingConversionEvent.Pre(original,result,timer));
    }
    public static Optional<PortalShape> onTrySpawnPortal(LevelAccessor level, BlockPos pos, Optional<PortalShape> size) {
        if (size.isEmpty()) return size;
        return BlockEvent.PortalSpawnEvent.BUS.post(new BlockEvent.PortalSpawnEvent(level, pos, level.getBlockState(pos), size.get())) ? Optional.empty() : size;
    }
    public static boolean fireFarmlandTrampleEvent(ServerLevel level, BlockPos pos, BlockState state, double fallDistance, Entity entity) {
        return BlockEvent.FarmlandTrampleEvent.BUS.post(new BlockEvent.FarmlandTrampleEvent(level, pos, state, fallDistance, entity));
    }
    public static BlockState onToolUse(BlockState originalState, UseOnContext context, ToolAction toolAction, boolean simulate) {
        var event = new BlockToolModificationEvent(originalState, context, toolAction, simulate);
        return BlockToolModificationEvent.BUS.post(event) ? null : event.getFinalState();
    }
    public static SpawnGroupData onFinalizeSpawn(Mob mob,ServerLevelAccessor level,DifficultyInstance difficulty,EntitySpawnReason reason,SpawnGroupData data){
        if(!FinalizeSpawn.BUS.hasListeners() && !mc.unity.adapter.common.PlaySignals.spawnListening())
            return mob.finalizeSpawn(level,difficulty,reason,data);
        var event=new FinalizeSpawn(mob,level,mob.getX(),mob.getY(),mob.getZ(),difficulty,reason,data,null,null);
        var selected=mc.unity.adapter.common.PlaySignals.finalizeSpawn(event,FinalizeSpawn.BUS.post(event));
        return selected==null?null:mob.finalizeSpawn(level,selected.getDifficulty(),reason,selected.getSpawnData());
    }
    public static boolean spawner(boolean vanilla,Mob mob,net.minecraft.server.level.ServerLevel level,ValueInput input,BaseSpawner spawner){
        if(!FinalizeSpawn.BUS.hasListeners() && !mc.unity.adapter.common.PlaySignals.spawnListening())return vanilla;
        var event=onFinalizeSpawnSpawner(mob,level,level.getCurrentDifficultyAt(mob.blockPosition()),null,input,spawner);
        if(vanilla && event!=null)mob.finalizeSpawn(level,event.getDifficulty(),EntitySpawnReason.SPAWNER,event.getSpawnData());
        return false;
    }
    public static FinalizeSpawn onFinalizeSpawnSpawner(Mob mob,ServerLevelAccessor level,DifficultyInstance difficulty,SpawnGroupData data,ValueInput tag,BaseSpawner spawner){
        var event=new FinalizeSpawn(mob,level,mob.getX(),mob.getY(),mob.getZ(),difficulty,EntitySpawnReason.SPAWNER,data,tag,spawner);
        return mc.unity.adapter.common.PlaySignals.finalizeSpawn(event,FinalizeSpawn.BUS.post(event));
    }
    public static void onPlayerDestroyItem(Player player, ItemStack stack, InteractionHand hand) {
        onPlayerDestroyItem(player, stack, hand.asEquipmentSlot());
    }
    public static void onPlayerDestroyItem(Player player, ItemStack stack, EquipmentSlot slot) {
        PlayerDestroyItemEvent.BUS.post(new PlayerDestroyItemEvent(player, stack, slot));
    }
    public static float onLivingHeal(LivingEntity entity, float amount) {
        var event = new LivingHealEvent(entity, amount);
        return LivingHealEvent.BUS.post(event) ? 0 : event.getAmount();
    }
    public static boolean onPistonMovePre(Level level, BlockPos pos, Direction direction, boolean extending) {
        return PistonEvent.Pre.BUS.post(new PistonEvent.Pre(level, pos, direction, extending ? PistonEvent.PistonMoveType.EXTEND : PistonEvent.PistonMoveType.RETRACT));
    }
    public static boolean onPistonMovePost(Level level, BlockPos pos, Direction direction, boolean extending) {
        return PistonEvent.Post.BUS.post(new PistonEvent.Post(level, pos, direction, extending ? PistonEvent.PistonMoveType.EXTEND : PistonEvent.PistonMoveType.RETRACT));
    }
    public static void onPlayerChangedDimension(Player player, ResourceKey<Level> fromDim, ResourceKey<Level> toDim) {
        PlayerEvent.PlayerChangedDimensionEvent.BUS.post(new PlayerEvent.PlayerChangedDimensionEvent(player, fromDim, toDim));
    }
    public static void firePlayerRespawnEvent(Player player, boolean endConquered) {
        PlayerEvent.PlayerRespawnEvent.BUS.post(new PlayerEvent.PlayerRespawnEvent(player, endConquered));
    }
    public static void firePlayerCraftingEvent(Player player, ItemStack crafted, Container craftMatrix) {
        PlayerEvent.ItemCraftedEvent.BUS.post(new PlayerEvent.ItemCraftedEvent(player, crafted, craftMatrix));
    }
    public static void firePlayerSmeltedEvent(Player player, ItemStack smelted) {
        PlayerEvent.ItemSmeltedEvent.BUS.post(new PlayerEvent.ItemSmeltedEvent(player, smelted));
    }
    public static int onItemUseStart(LivingEntity entity, ItemStack item, int duration) {
        var event = new LivingEntityUseItemEvent.Start(entity, item, duration);
        return LivingEntityUseItemEvent.Start.BUS.post(event) ? -1 : event.getDuration();
    }
    public static int onItemUseTick(LivingEntity entity, ItemStack item, int duration) {
        var event = new LivingEntityUseItemEvent.Tick(entity, item, duration);
        return LivingEntityUseItemEvent.Tick.BUS.post(event) ? -1 : event.getDuration();
    }
    public static boolean onUseItemStop(LivingEntity entity, ItemStack item, int duration) {
        return LivingEntityUseItemEvent.Stop.BUS.post(new LivingEntityUseItemEvent.Stop(entity, item, duration));
    }
    public static ItemStack onItemUseFinish(LivingEntity entity, ItemStack item, int duration, ItemStack result) {
        var event=new LivingEntityUseItemEvent.Finish(entity,item,duration,result);
        LivingEntityUseItemEvent.Finish.BUS.post(event);
        return event.getResultStack();
    }
    public static int onArrowLoose(ItemStack stack, Level level, Player player, int charge, boolean hasAmmo) {
        var event = new ArrowLooseEvent(player, stack, level, charge, hasAmmo);
        if (ArrowLooseEvent.BUS.post(event))
            return -1;
        return event.getCharge();
    }
    public static InteractionResult onArrowNock(ItemStack item, Level level, Player player, InteractionHand hand, boolean hasAmmo) {
        var event = new ArrowNockEvent(player, item, hand, level, hasAmmo);
        if (ArrowNockEvent.BUS.post(event))
            return InteractionResult.FAIL;
        return event.getAction();
    }
    public static boolean onPlayerPickupXp(Player player, ExperienceOrb orb) {
        return PlayerXpEvent.PickupXp.BUS.post(new PlayerXpEvent.PickupXp(player, orb));
    }
    public static PlayerXpEvent.XpChange onPlayerXpChange(Player player, int xp) {
        var event = new PlayerXpEvent.XpChange(player, xp);
        return PlayerXpEvent.XpChange.BUS.post(event) ? null : event;
    }
    public static PlayerXpEvent.LevelChange onPlayerLevelChange(Player player, int levels) {
        var event = new PlayerXpEvent.LevelChange(player, levels);
        return PlayerXpEvent.LevelChange.BUS.post(event) ? null : event;
    }
    public static net.minecraftforge.common.capabilities.CapabilityDispatcher gatherCapabilities(
            net.minecraftforge.event.AttachCapabilitiesEvent event,net.minecraftforge.common.capabilities.ICapabilityProvider parent){
        return event.getCapabilities().isEmpty() && parent==null?null:
            new net.minecraftforge.common.capabilities.CapabilityDispatcher(event.getCapabilities(),event.getListeners(),parent);
    }
    public static int onApplyBonemeal(Player player, Level level, BlockPos pos, BlockState state, ItemStack stack) {
        if (player == null)
            return 0;

        var event = new BonemealEvent(player, level, pos, state, stack);
        if (BonemealEvent.BUS.post(event)) return -1;
        if (event.getResult() == Result.ALLOW) {
            if (!level.isClientSide())
                stack.shrink(1);
            return 1;
        }
        return 0;
    }
    public static NoteBlockEvent.Play onNotePlay(Level world, BlockPos pos, BlockState state, int note, NoteBlockInstrument instrument) {
        var event = new NoteBlockEvent.Play(world, pos, state, note, instrument);
        NoteBlockEvent.BUS.post(event);
        return NoteBlockEvent.Play.BUS.post(event) ? null : event;
    }
    public static BlockState fireFluidPlaceBlockEvent(LevelAccessor level, BlockPos pos, BlockPos liquidPos, BlockState state) {
        if (!BlockEvent.FluidPlaceBlockEvent.BUS.hasListeners()) return state;
        var event = new BlockEvent.FluidPlaceBlockEvent(level, pos, liquidPos, state);
        return BlockEvent.FluidPlaceBlockEvent.BUS.post(event) ? event.getOriginalState() : event.getNewState();
    }
    public static boolean getMobGriefingEvent(ServerLevel level, Entity entity) {
        if (entity == null)
            return level.getGameRules().get(GameRules.MOB_GRIEFING);

        var event=new EntityMobGriefingEvent(entity);
        EntityMobGriefingEvent.BUS.post(event);
        var result=event.getResult();
        return result == Result.DEFAULT ? level.getGameRules().get(GameRules.MOB_GRIEFING) : result == Result.ALLOW;
    }
    public static boolean onExplosionStart(Level level, Explosion explosion) {
        return ExplosionEvent.Start.BUS.post(new ExplosionEvent.Start(level, explosion));
    }
    public static void onExplosionDetonate(Level level, Explosion explosion, List<BlockPos> blocks, List<Entity> entities, double diameter) {
        ExplosionEvent.Detonate.BUS.post(new ExplosionEvent.Detonate(level, explosion, blocks, entities));
    }
    public static void fireChunkWatch(ServerPlayer entity, LevelChunk chunk, ServerLevel level) {
        ChunkWatchEvent.Watch.BUS.post(new ChunkWatchEvent.Watch(entity, chunk, level));
    }
    public static void fireChunkUnWatch(ServerPlayer entity, ChunkPos chunkpos, ServerLevel level) {
        ChunkWatchEvent.UnWatch.BUS.post(new ChunkWatchEvent.UnWatch(entity, chunkpos, level));
    }
    public static ProjectileImpactEvent.ImpactResult onProjectileImpactResult(Projectile projectile, HitResult ray) {
        var event=new ProjectileImpactEvent(projectile,ray);
        ProjectileImpactEvent.BUS.post(event);return event.getImpactResult();
    }
    public static boolean onProjectileImpact(Projectile projectile, HitResult ray) {
        return onProjectileImpactResult(projectile, ray) != ProjectileImpactEvent.ImpactResult.DEFAULT;
    }
    public static void onEntityEnterSection(Entity entity, long packedOldPos, long packedNewPos) {
        EntityEvent.EnteringSection.BUS.post(new EntityEvent.EnteringSection(entity, packedOldPos, packedNewPos));
    }
    public static boolean canMountEntity(Entity entityMounting, Entity entityBeingMounted, boolean isMounting) {
        boolean isCanceled = EntityMountEvent.BUS.post(new EntityMountEvent(entityMounting, entityBeingMounted, entityMounting.level(), isMounting));

        if (isCanceled) {
            entityMounting.absSnapTo(entityMounting.getX(), entityMounting.getY(), entityMounting.getZ(), entityMounting.yRotO, entityMounting.xRotO);
            return false;
        } else {
            return true;
        }
    }
    public static boolean onAnimalTame(Animal animal, Player tamer) {
        return AnimalTameEvent.BUS.post(new AnimalTameEvent(animal, tamer));
    }
    public static void onLivingEquipmentChange(LivingEntity entity, EquipmentSlot slot, ItemStack from, ItemStack to) {
        LivingEquipmentChangeEvent.BUS.post(new LivingEquipmentChangeEvent(entity, slot, from, to));
    }
    public static LivingFallEvent onLivingFall(LivingEntity entity, double distance, float damageMultiplier) {
        var event = new LivingFallEvent(entity, distance, damageMultiplier);
        return LivingFallEvent.BUS.post(event) ? null : event;
    }
}
