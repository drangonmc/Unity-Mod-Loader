package qa.unity41.mod;

import java.util.*;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.*;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.minecraft.commands.Commands;

@Mod("unity41channel")
public class ForgeWitness {
    public record Ping(int sequence){}
    public record Reply(int sequence){}
    @AutoRegisterCapability public interface Meter {}
    private static final Map<UUID,Integer> waiting=new HashMap<>();
    private final SimpleChannel channel;
    public ForgeWitness(FMLJavaModLoadingContext context){
        channel=ChannelBuilder.named(Identifier.parse("unity41channel:test")).networkProtocolVersion(1).simpleChannel();
        channel.messageBuilder(Ping.class,0).direction(PacketFlow.CLIENTBOUND)
           .encoder((m,b)->b.writeVarInt(m.sequence())).decoder(b->new Ping(b.readVarInt()))
           .consumerMainThread((m,ctx)->channel.send(new Reply(m.sequence()+1),PacketDistributor.SERVER.noArg())).add();
        channel.messageBuilder(Reply.class,1).direction(PacketFlow.SERVERBOUND)
           .encoder((m,b)->b.writeVarInt(m.sequence())).decoder(b->new Reply(b.readVarInt()))
           .consumerMainThread((m,ctx)->{
               var p=Objects.requireNonNull(ctx.getSender());var token=waiting.remove(p.getUUID());
               if(!p.level().getServer().isSameThread() || token==null || m.sequence()!=token+1)throw new AssertionError("Reply/owner/thread mismatch");
               System.out.println("U41 NET acknowledged "+p.getGameProfile().name()+" "+token);
           }).add();
        var cap=CapabilityManager.get(new CapabilityToken<Meter>(){});
        var hits=new int[1];
        if(cap.isRegistered())throw new AssertionError("Early capability registration");
        cap.addListener(c->hits[0]++);
        FMLCommonSetupEvent.getBus(context.getModBusGroup()).addListener(e->{
            if(hits[0]!=1 || !cap.isRegistered())throw new AssertionError("Pending registration callback");
            for(boolean evaluate:List.of(false,true)){
                var parent=LazyOptional.of(()->42);var child=parent.lazyMap(i->i+1);var invalid=new int[1];
                child.addListener(v->invalid[0]++);
                if(evaluate && child.resolve().orElseThrow()!=43)throw new AssertionError("Mapped value");
                parent.invalidate();
                if(child.isPresent() || child.resolve().isPresent() || invalid[0]!=1)throw new AssertionError("Stale mapped capability");
            }
            System.out.println("U41 capability lifecycle passed");
        });
        RegisterCommandsEvent.BUS.addListener(e->e.getDispatcher().register(Commands.literal("unity41net").executes(c->{
            if(net.minecraftforge.items.ItemHandlerHelper.canItemStacksStack(ItemStack.EMPTY,ItemStack.EMPTY) ||
               net.minecraftforge.items.ItemHandlerHelper.copyStackWithSize(new ItemStack(net.minecraft.world.item.Items.STONE),-2)!=ItemStack.EMPTY)
                throw new AssertionError("Empty stack policy");
            var p=c.getSource().getPlayerOrException();int sequence=c.getSource().getServer().getTickCount();
            waiting.put(p.getUUID(),sequence);channel.send(new Ping(sequence),PacketDistributor.PLAYER.with(p));return 1;
        })));
    }
}
