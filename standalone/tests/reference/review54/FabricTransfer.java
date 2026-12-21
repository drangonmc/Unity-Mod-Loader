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
    public static final class Contributor implements Runnable{
        public void run(){
            var share=net.fabricmc.loader.api.FabricLoader.getInstance().getObjectShare();
            if(share.putIfAbsent("transferwitness:proof","first")!=null || !"first".equals(share.putIfAbsent("transferwitness:proof","second")))throw new AssertionError("share replacement");
        }
    }
    public void onInitialize(){
        var loader=net.fabricmc.loader.api.FabricLoader.getInstance();
        var share=loader.getObjectShare();
        try{
            loader.invokeEntrypoints("callbacks",Runnable.class,unused->{throw new IllegalArgumentException("u61-failure");});
            throw new AssertionError("expected Fabric entrypoint exception");
        }catch(net.fabricmc.loader.api.EntrypointException expected){
            if(!expected.getKey().equals("callbacks") || !(expected.getCause() instanceof IllegalArgumentException))
                throw new AssertionError("lost entrypoint key or cause",expected);
            System.out.println("U61 FABRIC caught entrypoint failure, retained key and cause");
        }
        var received=new java.util.ArrayList<String>();
        share.whenAvailable("transferwitness:proof",(key,value)->received.add(key+"="+value));
        loader.invokeEntrypoints("callbacks",Runnable.class,Runnable::run);
        if(!received.equals(java.util.List.of("transferwitness:proof=first"))||!"first".equals(share.remove("transferwitness:proof"))||
            share.get("transferwitness:proof")!=null || !loader.getGameDir().equals(loader.getGameDirectory().toPath())
            || !loader.getConfigDir().equals(loader.getConfigDirectory().toPath()))throw new AssertionError("session share or paths");
        var meta=net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("transferwitness").orElseThrow().getMetadata();
        try{
            var actual=net.fabricmc.loader.api.Version.parse("0.161.0");
            if(meta.getDepends().size()!=2 || meta.getBreaks().size()!=2 || meta.getConflicts().size()!=1 ||
                !meta.getSuggests().isEmpty() || meta.getDependencies().size()!=5 ||
                meta.getBreaks().stream().filter(d->d.getModId().equals("fabric-api")).anyMatch(d->d.matches(actual)))
                throw new AssertionError("metadata dependency predicates");
            var module=meta.getBreaks().stream().filter(d->d.getModId().equals("fabric-api-base")).findFirst().orElseThrow();
            if(!module.matches(net.fabricmc.loader.api.Version.parse("0.5"))||!module.matches(net.fabricmc.loader.api.Version.parse("99"))||
                module.matches(net.fabricmc.loader.api.Version.parse("5"))||module.getVersionIntervals().size()!=2)throw new AssertionError("disjoint dependency intervals");
            System.out.println("U60 FABRIC share and callbacks, metadata=5 kinds ranges=2");
        }catch(net.fabricmc.loader.api.VersionParsingException invalid){throw new AssertionError(invalid);}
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
