package qa.release100;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import mc.unity.core.Actions;
import mc.unity.core.Placement;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;

final class Placement71 {
    static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    static void verify() {
        var server=mc.unity.adapter.forge.GameEvents.server();
        var level=server.overworld();
        var player=new ServerPlayer(server,level,new GameProfile(UUID.randomUUID(),"PlaceQA"),ClientInformation.createDefault());
        var inventory=player.getInventory();
        var pos=new BlockPos(5,210,5);
        var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false);
        var spare=new ItemStack(Items.STONE,4);
        var sword=new ItemStack(Items.NETHERITE_SWORD);
        inventory.setSelectedSlot(0);
        inventory.setItem(0,sword);
        var synthetic=new UseOnContext(level,player,InteractionHand.MAIN_HAND,spare,hit){};
        var first=Placement.begin(Items.STONE,synthetic);
        check(first!=null && level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState()),"no capture");
        spare.shrink(1);
        check(Placement.finish(InteractionResult.SUCCESS,first).consumesAction(),"synthetic result");
        check(inventory.getItem(0)==sword && spare.getCount()==3,"synthetic stack replaced real hand");
        level.removeBlock(pos,false);
        inventory.setItem(0,spare);
        inventory.setItem(1,sword);
        int[] calls={0};
        var detach=Actions.attachScoped(new Actions.Adapter(){
            public boolean handles(Actions.Kind k){return k==Actions.Kind.PLACE;}
            public void accept(Actions.Action a){
                if(a.player!=player)return;
                if(++calls[0]==1){
                    inventory.getItem(0).set(DataComponents.CUSTOM_NAME,Component.literal("kept"));
                } else a.cancelled=true;
            }
        });
        try{
            var second=Placement.begin(Items.STONE,new UseOnContext(player,InteractionHand.MAIN_HAND,hit));
            level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
            spare.shrink(1);
            inventory.setSelectedSlot(1);
            Placement.finish(InteractionResult.SUCCESS,second);
            check(calls[0]==1 && inventory.getItem(0).getCount()==2 && inventory.getItem(0).has(DataComponents.CUSTOM_NAME),"metadata or quantity");
            check(inventory.getItem(1)==sword && inventory.getSelectedSlot()==1,"selection changed");
            level.removeBlock(pos,false);
            inventory.setSelectedSlot(0);
            var last=Placement.begin(Items.STONE,new UseOnContext(player,InteractionHand.MAIN_HAND,hit));
            level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
            inventory.getItem(0).shrink(1);
            check(Placement.finish(InteractionResult.PASS,last)==InteractionResult.FAIL,"PASS must still fire");
            check(calls[0]==2 && level.isEmptyBlock(pos) && inventory.getItem(0).getCount()==2,"failed cancellation");
        }finally{detach.run();level.removeBlock(pos,false);}
    }
}
