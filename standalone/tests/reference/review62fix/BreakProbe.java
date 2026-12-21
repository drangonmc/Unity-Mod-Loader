package qa.review62;
import com.mojang.authlib.GameProfile;
import java.util.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;

public final class BreakProbe implements ModInitializer {
    private static final List<String> observed = new ArrayList<>();
    private boolean veto, pending;
    public void onInitialize() {
        var first=net.minecraft.resources.Identifier.parse("breakprobe:earlier");
        var second=net.minecraft.resources.Identifier.parse("breakprobe:later");
        PlayerBlockBreakEvents.BEFORE.register(second,(w,p,pos,s,be)->{observed.add("second");return true;});
        PlayerBlockBreakEvents.BEFORE.addPhaseOrdering(first,second);
        PlayerBlockBreakEvents.BEFORE.register(first,(w,p,pos,s,be)->{observed.add("first");return !veto;});
        PlayerBlockBreakEvents.CANCELED.register((w,p,pos,s,be) -> {
            if (!s.is(Blocks.BARREL) || be == null || w.getBlockEntity(pos) != be) throw new AssertionError("canceled snapshot");
            observed.add("canceled");
        });
        PlayerBlockBreakEvents.AFTER.register((w,p,pos,s,be) -> {
            if (!s.is(Blocks.BARREL) || be == null || !w.getBlockState(pos).isAir()) throw new AssertionError("after snapshot");
            observed.add("after");
        });
        ServerLifecycleEvents.SERVER_STARTED.register(s -> {s.overworld().setChunkForced(0,0,true);pending=true;});
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            var level=server.overworld();var at=new BlockPos(6,160,8);
            if(!pending || !level.isPositionEntityTicking(at))return;
            pending=false;
            var p=new ServerPlayer(server,level,new GameProfile(new UUID(0,682),"BreakWitness"),ClientInformation.createDefault());
            p.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(server,
                new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),p,
                net.minecraft.server.network.CommonListenerCookie.createInitial(p.getGameProfile(),false)) {
                @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
            };
            p.getAbilities().mayBuild=true;p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.DIAMOND_AXE));
            level.setBlockAndUpdate(at,Blocks.BARREL.defaultBlockState());
            p.getAbilities().instabuild=true;
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.DIAMOND_SWORD));
            if(p.getMainHandItem().canDestroyBlock(level.getBlockState(at),level,at,p) || p.gameMode.destroyBlock(at) ||
                !level.getBlockState(at).is(Blocks.BARREL) || !observed.isEmpty())
                throw new AssertionError("Creative sword ignored denial: "+observed);
            p.getAbilities().instabuild=false;
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.DIAMOND_AXE));
            veto=true;
            if(p.gameMode.destroyBlock(at) || !level.getBlockState(at).is(Blocks.BARREL)) throw new AssertionError("veto");
            veto=false;
            if(!p.gameMode.destroyBlock(at) || !observed.equals(List.of("first","canceled","first","second","after"))) throw new AssertionError(observed);
            System.out.println("BREAK62 " + String.join(",",observed) + " swordDenied=true bus=" + PlayerBlockBreakEvents.AFTER.getClass().getName());
        });
    }
}
