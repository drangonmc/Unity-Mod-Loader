/*
 * Portions copyright Forge Development LLC and NeoForged contributors.
 * SPDX-License-Identifier: LGPL-2.1-only
 */
package net.neoforged.neoforge.event;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.neoforge.event.level.PistonEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.FuelValues;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.furnace.FurnaceFuelBurnTimeEvent;

public final class EventHooks {
    public static net.neoforged.neoforge.event.level.BlockEvent.NeighborNotifyEvent onNeighborNotify(
            net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state, java.util.EnumSet<net.minecraft.core.Direction> sides, boolean force) {
        return NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.BlockEvent.NeighborNotifyEvent(level,pos,state,sides,force));
    }
    private static final net.minecraft.core.Direction[] NONE={};
    /** Null keeps the native iteration, an empty array cancels the entire notification. */
    public static net.minecraft.core.Direction[] neighborOrder(net.minecraft.world.level.Level level,
            net.minecraft.core.BlockPos pos,net.minecraft.core.Direction excluded) {
        var forge=net.minecraftforge.event.level.BlockEvent.NeighborNotifyEvent.BUS;
        boolean neo=mc.unity.adapter.neoforge.NeoBus.clientEvent(net.neoforged.neoforge.event.level.BlockEvent.NeighborNotifyEvent.class);
        if(!forge.hasListeners() && !neo)return null;
        var sides=java.util.EnumSet.allOf(net.minecraft.core.Direction.class);
        if(excluded!=null)sides.remove(excluded);
        var state=level.getBlockState(pos);
        boolean cancelled=forge.hasListeners() && forge.post(new net.minecraftforge.event.level.BlockEvent.NeighborNotifyEvent(level,pos,state,sides,false));
        if(neo){
            var event=new net.neoforged.neoforge.event.level.BlockEvent.NeighborNotifyEvent(level,pos,state,sides,false);
            event.setCanceled(cancelled);cancelled=NeoForge.EVENT_BUS.post(event).isCanceled();
        }
        if(cancelled)return NONE;
        var allowed=sides;
        if(excluded!=null)allowed.remove(excluded);
        if(allowed.size()==(excluded==null?6:5))return null;
        return java.util.Arrays.stream(net.minecraft.world.level.redstone.NeighborUpdater.UPDATE_ORDER)
            .filter(allowed::contains).toArray(net.minecraft.core.Direction[]::new);
    }
    public static boolean unityBreakSpeedListening() {
        return mc.unity.adapter.neoforge.NeoBus.clientEvent(net.neoforged.neoforge.event.entity.player.PlayerEvent.BreakSpeed.class);
    }
    public static float getBreakSpeed(net.minecraft.world.entity.player.Player player, net.minecraft.world.level.block.state.BlockState state,
                                      float original, net.minecraft.core.BlockPos pos) {
        if (!unityBreakSpeedListening()) return original;
        var event=new net.neoforged.neoforge.event.entity.player.PlayerEvent.BreakSpeed(player,state,original,pos);
        NeoForge.EVENT_BUS.post(event);
        return event.isCanceled() ? -1 : event.getNewSpeed();
    }
    public static boolean doPlayerHarvestCheck(net.minecraft.world.entity.player.Player player,net.minecraft.world.level.block.state.BlockState state,
                                               net.minecraft.world.level.BlockGetter level,net.minecraft.core.BlockPos pos){
        boolean vanilla=player.hasCorrectToolForDrops(state);
        if(!mc.unity.adapter.neoforge.NeoBus.clientEvent(net.neoforged.neoforge.event.entity.player.PlayerEvent.HarvestCheck.class))return vanilla;
        return NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.HarvestCheck(player,state,level,pos,vanilla)).canHarvest();
    }
    public static net.neoforged.neoforge.event.entity.player.FluidTooltipEvent onFluidTooltip(
            net.neoforged.neoforge.fluids.FluidStack fluid, net.minecraft.world.entity.player.Player player,
            java.util.List<net.minecraft.network.chat.Component> lines, net.minecraft.world.item.TooltipFlag flags,
            net.minecraft.world.item.Item.TooltipContext context) {
        return NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.FluidTooltipEvent(fluid, player, lines, flags, context));
    }
    public static void onLivingConvert(net.minecraft.world.entity.LivingEntity original,net.minecraft.world.entity.LivingEntity result){
        if(mc.unity.adapter.neoforge.NeoBus.clientEvent(net.neoforged.neoforge.event.entity.living.LivingConversionEvent.Post.class))
            NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.living.LivingConversionEvent.Post(original,result));
    }
    public static void onPlayerDestroyItem(net.minecraft.world.entity.player.Player player,ItemStack stack,net.minecraft.world.InteractionHand hand){
        mc.unity.adapter.common.PlaySignals.destroyed(player,stack,hand);
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent(player,stack,hand));
    }
    public static Object unityMobGriefing(Object rule,net.minecraft.server.level.ServerLevel level,net.minecraft.world.entity.Entity entity){
        if(entity==null || !mc.unity.adapter.neoforge.NeoBus.clientEvent(net.neoforged.neoforge.event.entity.EntityMobGriefingEvent.class))return rule;
        var event=new net.neoforged.neoforge.event.entity.EntityMobGriefingEvent(level,entity);
        event.setCanGrief((Boolean)rule);
        return NeoForge.EVENT_BUS.post(event).canGrief();
    }
    public static boolean canEntityGrief(net.minecraft.server.level.ServerLevel level,net.minecraft.world.entity.Entity entity){
        if(entity==null || !mc.unity.adapter.neoforge.NeoBus.clientEvent(net.neoforged.neoforge.event.entity.EntityMobGriefingEvent.class))return level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING);
        return NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.EntityMobGriefingEvent(level,entity)).canGrief();
    }
    private EventHooks() {}
    public static void firePlayerCraftingEvent(net.minecraft.world.entity.player.Player player,ItemStack item,net.minecraft.world.Container grid){
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent.ItemCraftedEvent(player,item,grid));
    }
    public static int getItemBurnTime(ItemStack stack, int original, RecipeType<?> recipe, FuelValues fuels) {
        return NeoForge.EVENT_BUS.post(new FurnaceFuelBurnTimeEvent(stack, original, recipe, fuels)).getBurnTime();
    }
    public static ItemEntityPickupEvent.Pre fireItemPickupPre(ItemEntity itemEntity, Player player) {
        return NeoForge.EVENT_BUS.post(new ItemEntityPickupEvent.Pre(player, itemEntity));
    }
    public static void fireItemPickupPost(ItemEntity itemEntity, Player player, ItemStack copy) {
        NeoForge.EVENT_BUS.post(new ItemEntityPickupEvent.Post(player, itemEntity, copy));
    }
    public static float onLivingHeal(LivingEntity entity, float amount) {
        LivingHealEvent event = new LivingHealEvent(entity, amount);
        return (NeoForge.EVENT_BUS.post(event).isCanceled() ? 0 : event.getAmount());
    }
    public static boolean onPistonMovePre(Level level, BlockPos pos, Direction direction, boolean extending) {
        return NeoForge.EVENT_BUS.post(new PistonEvent.Pre(level, pos, direction, extending ? PistonEvent.PistonMoveType.EXTEND : PistonEvent.PistonMoveType.RETRACT)).isCanceled();
    }
    public static void onPistonMovePost(Level level, BlockPos pos, Direction direction, boolean extending) {
        NeoForge.EVENT_BUS.post(new PistonEvent.Post(level, pos, direction, extending ? PistonEvent.PistonMoveType.EXTEND : PistonEvent.PistonMoveType.RETRACT));
    }
    public static void firePlayerChangedDimensionEvent(Player player, ResourceKey<Level> fromDim, ResourceKey<Level> toDim) {
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerChangedDimensionEvent(player, fromDim, toDim));
    }
    public static void firePlayerRespawnEvent(ServerPlayer player, boolean fromEndFight) {
        NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerRespawnEvent(player, fromEndFight));
    }
    public static void firePlayerSmeltedEvent(Player player, ItemStack smelted, int amountRemoved) {
        NeoForge.EVENT_BUS.post(new PlayerEvent.ItemSmeltedEvent(player, smelted, amountRemoved));
    }
}
