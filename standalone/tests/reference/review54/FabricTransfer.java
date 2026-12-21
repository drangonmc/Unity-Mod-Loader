package qa.fabric54;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.transfer.v1.item.*;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.commands.Commands;
import net.minecraft.core.*;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

public final class FabricTransfer implements ModInitializer {
    public void onInitialize(){
        CommandRegistrationCallback.EVENT.register((dispatcher,access,selection)->dispatcher.register(
            Commands.literal("u54transfer").requires(s->s.getEntity()==null).executes(ctx->{
                var level=ctx.getSource().getLevel();var pos=new BlockPos(8,84,8);
                level.getChunkAt(pos);level.setBlockAndUpdate(pos,Blocks.CHEST.defaultBlockState());
                var chest=(ChestBlockEntity)level.getBlockEntity(pos);
                var storage=ItemStorage.SIDED.find(level,pos,Direction.UP);
                if(storage==null)throw new AssertionError("no storage");
                var item=ItemVariant.of(Items.DIAMOND);
                try(var tx=Transaction.openOuter()){if(storage.insert(item,9,tx)!=9)throw new AssertionError("test insert");}
                if(!chest.isEmpty())throw new AssertionError("rollback");
                try(var tx=Transaction.openOuter()){if(storage.insert(item,9,tx)!=9)throw new AssertionError("insert");tx.commit();}
                try(var tx=Transaction.openOuter()){if(storage.extract(item,4,tx)!=4)throw new AssertionError("extract");tx.commit();}
                if(chest.countItem(Items.DIAMOND)!=5)throw new AssertionError("native chest quantity");
                System.out.println("U54 FABRIC lookup/transfer rollback=0 inserted=9 extracted=4 remaining=5");return 1;
            })));
    }
}
