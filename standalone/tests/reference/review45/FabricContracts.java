package qa.unity45.fabric;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiLookup;
import net.fabricmc.fabric.api.command.v2.*;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.fabricmc.fabric.api.transfer.v1.item.*;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.resources.Identifier;
import net.minecraft.core.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.synchronization.SingletonArgumentInfo;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
public class FabricContracts implements ModInitializer {
    public static final class Word implements ArgumentType<String> {
        public String parse(StringReader input){return input.readUnquotedString();}
    }
    public void onInitialize(){
        var probe=BlockApiLookup.get(Identifier.parse("unity45fabric:lookup"),String.class,Direction.class);
        probe.registerForBlocks((world,pos,state,tile,side)->side.getName(),Blocks.CHEST);
        ArgumentTypeRegistry.registerArgumentType(Identifier.parse("unity45fabric:word"),Word.class,SingletonArgumentInfo.contextFree(Word::new));
        var loot=new AtomicInteger();
        LootTableEvents.ALL_LOADED.register((resources,registry)->{if(registry.size()>0)System.out.println("U45 FABRIC LOOT "+loot.incrementAndGet());});
        CommandRegistrationCallback.EVENT.register((commands,lookup,environment)->commands.register(Commands.literal("unity45fabric")
            .then(Commands.argument("word",new Word()).executes(ctx->{
                var world=ctx.getSource().getLevel();var pos=new BlockPos(510,82,100);
                if(!"north".equals(probe.find(world,pos,Direction.NORTH)) || loot.get()<1 || !ctx.getArgument("word",String.class).equals("verify"))throw new AssertionError("lookup, loot or command");
                if(FluidVariant.of(Fluids.WATER).getFluid()!=Fluids.WATER)throw new AssertionError("fluid variant");
                var storage=ItemStorage.SIDED.find(world,pos,Direction.UP);
                var emerald=ItemVariant.of(Items.EMERALD);var physical=(net.minecraft.world.Container)world.getBlockEntity(pos);
                int before=physical.countItem(Items.EMERALD);
                try(var tx=Transaction.openOuter()){if(storage.extract(emerald,1,tx)!=1)throw new AssertionError("extraction");}
                if(before!=physical.countItem(Items.EMERALD))throw new AssertionError("rollback");
                try(var tx=Transaction.openOuter()){if(storage.extract(emerald,1,tx)!=1 || storage.insert(emerald,1,tx)!=1)throw new AssertionError("round trip");tx.commit();}
                if(before!=physical.countItem(Items.EMERALD))throw new AssertionError("commit");
                System.out.println("U45 FABRIC OK stock="+before+" loot="+loot.get());return 1;
            }))));
    }
}
