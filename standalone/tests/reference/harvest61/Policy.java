package qa.harvest61;
import java.lang.reflect.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Registered late, after the Bukkit listener. Run both a real game-mode break and a secondary query. */
final class Policy {
    static void verify(ServerPlayer player,BlockPos origin) throws Exception {
        var level=player.level();
        // The full Fabric BEFORE mixin sends a prediction correction when it cancels.
        var corrected=new AtomicInteger();
        player.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(),
            new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),player,
            net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(),false)){
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet){
                if(packet instanceof net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket)corrected.incrementAndGet();
            }
        };
        var callback=Class.forName("net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents$Before");
        var event=Class.forName("net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents").getField("BEFORE").get(null);
        var register=Class.forName("net.fabricmc.fabric.api.event.Event").getMethod("register",Object.class);
        var gameBus=Class.forName("net.neoforged.neoforge.common.NeoForge").getField("EVENT_BUS").get(null);
        var neoBreak=Class.forName("net.neoforged.neoforge.event.level.block.BreakBlockEvent");
        java.util.function.Consumer<Object> neoGate=ev->{
            try{if(((BlockPos)neoBreak.getMethod("getPos").invoke(ev)).getX()==23)neoBreak.getMethod("setCanceled",boolean.class).invoke(ev,true);}
            catch(ReflectiveOperationException ex){throw new AssertionError(ex);}
        };
        Class.forName("net.neoforged.bus.api.IEventBus").getMethod("addListener",Class.class,java.util.function.Consumer.class).invoke(gameBus,neoBreak,neoGate);
        var forgeBreak=Class.forName("net.minecraftforge.event.level.BlockEvent$BreakEvent");
        var forgeBus=forgeBreak.getField("BUS").get(null);
        java.util.function.Predicate<Object> forgeGate=ev->{
            try{return ((BlockPos)forgeBreak.getMethod("getPos").invoke(ev)).getX()==24;}
            catch(ReflectiveOperationException ex){throw new AssertionError(ex);}
        };
        Class.forName("net.minecraftforge.eventbus.api.bus.CancellableEventBus").getMethod("addListener",java.util.function.Predicate.class).invoke(forgeBus,forgeGate);
        int[] first=new int[5],second=new int[5];
        for(int i=0;i<2;i++){
            int index=i;
            Object fn=Proxy.newProxyInstance(callback.getClassLoader(),new Class<?>[]{callback},(proxy,m,args)->{
                if(m.getDeclaringClass()==Object.class)return switch(m.getName()){case "toString"->"Harvest callback";case "hashCode"->System.identityHashCode(proxy);default->proxy==args[0];};
                int at=((BlockPos)args[2]).getX()-20;
                if(at<0 || at>=5)return true;
                (index==0?first:second)[at]++;
                return index!=0 || at!=1;
            });
            register.invoke(event,fn);
        }
        var hook=Class.forName("net.neoforged.neoforge.common.CommonHooks").getMethod("fireBlockBreak",Level.class,GameType.class,Player.class,BlockPos.class,BlockState.class);
        for(int i=0;i<5;i++){
            BlockPos at=new BlockPos(20+i,180,10);level.getChunkAt(at);
            var stone=Blocks.STONE.defaultBlockState();level.setBlockAndUpdate(at,stone);
            var external=hook.invoke(null,level,GameType.SURVIVAL,player,at,stone);
            boolean denied=(boolean)external.getClass().getMethod("isCanceled").invoke(external);
            HarvestContract.check(denied==(i!=2),"secondary decision "+i);
            boolean broken=player.gameMode.destroyBlock(at);
            HarvestContract.check(broken==(i==2) && level.getBlockState(at).isAir()==(i==2),"normal decision "+i);
        }
        var nether=level.getServer().getLevel(Level.NETHER);
        var other=new BlockPos(20,180,10);nether.getChunkAt(other);var state=Blocks.STONE.defaultBlockState();
        nether.setBlockAndUpdate(other,state);
        int beforeCross=corrected.get();
        var cross=hook.invoke(null,nether,GameType.SURVIVAL,player,other,state);
        HarvestContract.check((boolean)cross.getClass().getMethod("isCanceled").invoke(cross) && corrected.get()==beforeCross,"other dimension view/correction");
        HarvestContract.check(java.util.Arrays.equals(first,new int[]{0,2,2,0,0}) && java.util.Arrays.equals(second,new int[]{0,0,2,0,0}),
            "listener counts "+java.util.Arrays.toString(first)+" "+java.util.Arrays.toString(second));
        System.out.println("HARVEST_POLICY protected=0/0 fabricVeto=2/0 permitted=2/2 blockAndSecondary=true crossDimensionPackets=0 neoVeto=0/0 forgeVeto=0/0 correctionPackets="+corrected.get());
    }
}
