/* Copyright Forge Development LLC and contributors. SPDX-License-Identifier: LGPL-2.1-only */
package net.minecraftforge.event;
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
import net.minecraftforge.event.level.BlockEvent.BlockToolModificationEvent;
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
}
