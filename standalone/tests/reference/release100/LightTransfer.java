package qa.release100;

import java.util.*;
import net.fabricmc.fabric.api.transfer.v1.item.*;
import net.fabricmc.fabric.api.transfer.v1.fluid.*;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.fabric.api.event.player.*;
import net.fabricmc.fabric.api.entity.event.v1.effect.*;
import net.fabricmc.fabric.api.serialization.v1.value.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.*;
import net.minecraft.world.phys.*;

final class LightTransfer {
    private static void check(boolean value,String detail){if(!value)throw new AssertionError(detail);}
    static void run(ServerLevel world,ServerPlayer player){
        var original=new ItemStack(Items.IRON_INGOT,32);
        original.set(DataComponents.CUSTOM_NAME,Component.literal("batch"));
        var variant=ItemVariant.of(original);
        var ops=world.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var data=ItemVariant.CODEC.encodeStart(ops,variant).getOrThrow();
        check(ItemVariant.CODEC.parse(ops,data).getOrThrow().matches(original),"variant codec");
        check(variant.toStack(6).getCount()==6 && !variant.matches(new ItemStack(Items.IRON_INGOT)),"variant identity");
        check(ItemVariant.of(Items.GOLD_INGOT)==ItemVariant.of(Items.GOLD_INGOT),"cached item");
        var water=FluidVariant.of(Fluids.WATER);
        check(water==FluidVariant.of(Fluids.FLOWING_WATER) && !water.isBlank() && FluidVariant.blank().isBlank(),"fluid source");
        check(water.equals(FluidVariant.CODEC.parse(ops,FluidVariant.CODEC.encodeStart(ops,water).getOrThrow()).getOrThrow()),"fluid codec");
        var box=new SimpleContainer(2);
        var view=ContainerStorage.of(box,null);
        try(var outer=Transaction.openOuter()){
            check(view.insert(variant,200,outer)==128,"container capacity");
            try(var inner=outer.openNested()){
                check(view.extract(variant,68,inner)==68,"nested extraction");
                inner.commit();
            }
        }
        check(box.isEmpty(),"container rollback");
        try(var outer=Transaction.openOuter()){
            check(view.insert(variant,73,outer)==73,"container fill");
            try(var inner=outer.openNested()){check(view.extract(variant,11,inner)==11,"inner rollback");}
            outer.commit();
        }
        check(box.getItem(0).getCount()==64 && box.getItem(1).getCount()==9 && variant.matches(box.getItem(1)),"stored items");
        var old=player.getMainHandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.DIAMOND,4));
        var hand=ContainerItemContext.ofPlayerHand(player,InteractionHand.MAIN_HAND);
        check(hand.getItemVariant().matches(player.getMainHandItem()) && hand.getAmount()==4,"player hand");
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.WATER_BUCKET));
        var filled=ContainerItemContext.ofPlayerHand(player,InteractionHand.MAIN_HAND);
        var fluids=FluidStorage.ITEM.find(player.getMainHandItem(),filled);
        check(fluids!=null,"bucket lookup");
        try(var tx=Transaction.openOuter()){
            check(fluids.extract(water,FluidConstants.BUCKET,tx)==FluidConstants.BUCKET,"water extraction");
        }
        check(player.getMainHandItem().is(Items.WATER_BUCKET),"water rollback");
        try(var tx=Transaction.openOuter()){
            check(fluids.extract(water,FluidConstants.BUCKET,tx)==FluidConstants.BUCKET,"committed extraction");
            tx.commit();
        }
        check(player.getMainHandItem().is(Items.BUCKET),"empty bucket");
        player.setItemInHand(InteractionHand.MAIN_HAND,old);
        var location=new BlockPos(14,201,14);
        check(world.isEmptyBlock(location),"clean container fixture");
        world.setBlockAndUpdate(location,net.minecraft.world.level.block.Blocks.BARREL.defaultBlockState());
        var container=(net.minecraft.world.Container)world.getBlockEntity(location);
        var sided=ItemStorage.SIDED.find(world,location,Direction.UP);
        check(sided!=null && container!=null,"sided barrel lookup");
        try(var tx=Transaction.openOuter()){
            check(sided.insert(variant,90,tx)==90,"barrel simulation");
        }
        check(container.isEmpty(),"sided rollback");
        try(var tx=Transaction.openOuter()){
            check(sided.insert(variant,90,tx)==90,"barrel commit");
            tx.commit();
        }
        check(container.getItem(0).getCount()==64 && container.getItem(1).getCount()==26,"barrel contents");
        try(var tx=Transaction.openOuter()){
            check(sided.extract(variant,128,tx)==90,"barrel extraction");
            tx.commit();
        }
        check(container.isEmpty(),"barrel empty");
        world.removeBlock(location,false);
        var output=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,world.registryAccess());
        var writer=(FabricValueOutput)(Object)output;
        writer.putByteArray("bytes",new byte[]{1,2});
        writer.putLongArray("longs",new long[]{Long.MAX_VALUE,-5});
        var input=(FabricValueInput)(Object)TagValueInput.create(ProblemReporter.DISCARDING,world.registryAccess(),output.buildResult());
        check(input.keySet().containsAll(List.of("bytes","longs")) && input.contains("longs") &&
            input.getOptionalByteArray("bytes").orElseThrow()[1]==2 && input.getOptionalLongArray("longs").orElseThrow()[1]==-5,
            "tag arrays");
        var record=new ArrayList<String>();
        var mob=new net.minecraft.world.entity.monster.zombie.Zombie(EntityTypes.ZOMBIE,world);
        ServerMobEffectEvents.ALLOW_ADD.register((effect,target,context)->{
            if(target!=mob)return true;
            record.add("allow");return effect.getDuration()!=51;
        });
        ServerMobEffectEvents.BEFORE_ADD.register((effect,target,context)->{if(target==mob)record.add("before");});
        ServerMobEffectEvents.AFTER_ADD.register((effect,target,context)->{if(target==mob)record.add("after");});
        ServerMobEffectEvents.ALLOW_EARLY_REMOVE.register((effect,target,context)->{
            if(target==mob)record.add("remove");return true;
        });
        ServerMobEffectEvents.BEFORE_REMOVE.register((effect,target,context)->{if(target==mob)record.add("removing");});
        ServerMobEffectEvents.AFTER_REMOVE.register((effect,target,context)->{if(target==mob)record.add("removed");});
        check(!mob.addEffect(new MobEffectInstance(MobEffects.SPEED,51)) && !mob.hasEffect(MobEffects.SPEED),"veto effect "+record);
        check(mob.addEffect(new MobEffectInstance(MobEffects.SPEED,50)) && mob.removeEffect(MobEffects.SPEED),"remove effect "+record);
        check(record.equals(List.of("allow","allow","before","after","remove","removing","removed")),"effect order "+record);
        var calls=new ArrayList<String>();
        var pos=new BlockPos(12,200,10);
        var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false);
        ItemEvents.USE_ON.register(ctx->{if(ctx.getPlayer()!=player)return null;calls.add("item");return InteractionResult.FAIL;});
        BlockEvents.USE_ITEM_ON.register((stack,state,level,p,user,selected,result)->{
            if(user!=player)return null;calls.add("block");return InteractionResult.FAIL;
        });
        var stack=new ItemStack(Items.PAPER);player.setItemInHand(InteractionHand.MAIN_HAND,stack);
        check(stack.useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,hit))==InteractionResult.FAIL,"item callback");
        check(world.getBlockState(pos).useItemOn(stack,world,player,InteractionHand.MAIN_HAND,hit)==InteractionResult.FAIL,"block callback");
        check(calls.equals(List.of("item","block")),"interactions "+calls);
        player.setItemInHand(InteractionHand.MAIN_HAND,old);
        System.out.println("U100_FABRIC capacity=128 rolledBack=0 committed=64+9 bucket=rollback/empty barrel=0/90/0 components=match fluid=source hand=4 arrays=2 effects="+record+" item="+calls);
    }
}
