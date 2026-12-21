package qa.reference61;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/** Observe the two requested edge cases identically under both original command implementations. */
@Mod("commandcontract")
public final class CommandContract {
    public CommandContract(){
        NeoForge.EVENT_BUS.addListener(CommandEvent.class,event->{
            var parse=event.getParseResults();
            var source=parse.getContext().getSource();
            switch(parse.getReader().getString()){
                case "setblock 18 210 18 dirt" -> event.setParseResults(source.getServer().getCommands().getDispatcher()
                    .parse("setblock ~ ~ ~ gold_block",source.withPosition(new Vec3(19,210,18))));
                case "setblock 21 210 18 emerald_block" -> {
                    event.setException(new IllegalStateException("U61 cancelled with cause"));
                    event.setCanceled(true);
                }
                case "setblock 20 210 18 glass" -> event.setException(new IllegalArgumentException("reference command failure"));
            }
        });
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class,event->{
            var server=event.getServer();
            var world=server.overworld();
            var initial=new BlockPos(18,210,18);
            world.getChunkAt(initial);
            for(int x=18;x<=21;x++)world.setBlockAndUpdate(new BlockPos(x,210,18),Blocks.AIR.defaultBlockState());
            var source=server.createCommandSourceStack().withPosition(new Vec3(18,210,18));
            server.getCommands().performPrefixedCommand(source,"setblock 18 210 18 dirt");
            server.getCommands().performPrefixedCommand(source,"setblock 20 210 18 glass");
            server.getCommands().performPrefixedCommand(source,"setblock 21 210 18 emerald_block");
            if(!world.getBlockState(initial.east(3)).isAir())throw new AssertionError("cancelled command changed world");
            System.out.println("U61 REFERENCE originalGold="+world.getBlockState(initial).is(Blocks.GOLD_BLOCK)+
                " replacementGold="+world.getBlockState(initial.east()).is(Blocks.GOLD_BLOCK)+
                " exceptionExecuted="+world.getBlockState(initial.east(2)).is(Blocks.GLASS));
        });
    }
}
