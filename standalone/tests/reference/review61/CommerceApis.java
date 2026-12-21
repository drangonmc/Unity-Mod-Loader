package qa.target54;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.world.item.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.codec.*;
import net.minecraft.resources.Identifier;
import net.minecraftforge.network.*;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.*;

public final class CommerceApis {
    record Ping(int id){}
    record Reply(int id){}
    static SimpleChannel channel;
    static void install(){
        channel=ChannelBuilder.named(Identifier.parse("nativeevents:commerce")).networkProtocolVersion(1).simpleChannel();
        var builder=channel.play();
        builder.clientbound().addMain(Ping.class,ByteBufCodecs.VAR_INT.map(Ping::new,Ping::id).cast(),(msg,ctx)->{
            if(!channel.isRemotePresent(ctx.getConnection()))throw new AssertionError("absent registered Forge channel");
            channel.send(new Reply(msg.id()+1),ctx.getConnection());
        });
        builder.serverbound().addMain(Reply.class,ByteBufCodecs.VAR_INT.map(Reply::new,Reply::id).cast(),(msg,ctx)->{
            if(msg.id()!=62 || ctx.getSender()==null || !ctx.getSender().level().getServer().isSameThread())
                throw new AssertionError("incorrect PLAY routing");
            System.out.println("U61 PLAY roundtrip 61/62 main thread and negotiated channel");
        }).build();
    }
    public static void joined(ServerPlayer p){
        var access=p.registryAccess();
        var forge=new net.minecraftforge.items.ItemStackHandler(2);
        var neo=new net.neoforged.neoforge.items.ItemStackHandler(2);
        for(boolean simulate:List.of(true,false)){
            if(!forge.insertItem(1,new ItemStack(Items.IRON_INGOT,11),simulate).isEmpty()||
               !neo.insertItem(1,new ItemStack(Items.IRON_INGOT,11),simulate).isEmpty())
                throw new AssertionError("insertion remainder");
            if(forge.getStackInSlot(1).getCount()!=(simulate?0:11)||neo.getStackInSlot(1).getCount()!=(simulate?0:11))
                throw new AssertionError("simulated insertion modified inventory");
        }
        if(forge.extractItem(1,4,false).getCount()!=4 || neo.extractItem(1,4,false).getCount()!=4)throw new AssertionError("extract");
        var copy=new net.minecraftforge.items.ItemStackHandler(2);
        copy.deserializeNBT(access,forge.serializeNBT(access));
        var save=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,access);
        neo.serialize(save);
        var copyN=new net.neoforged.neoforge.items.ItemStackHandler(2);
        copyN.deserialize(TagValueInput.create(ProblemReporter.DISCARDING,access,save.buildResult()));
        if(copy.getStackInSlot(1).getCount()!=7 || copyN.getStackInSlot(1).getCount()!=7)throw new AssertionError("persisted inventory");
        var e1=new net.minecraftforge.energy.EnergyStorage(100,13,7,20);
        var e2=new net.neoforged.neoforge.energy.EnergyStorage(100,13,7,20);
        if(e1.receiveEnergy(100,true)!=13||e2.receiveEnergy(100,true)!=13||e1.getEnergyStored()!=20||e2.getEnergyStored()!=20)throw new AssertionError("simulated energy");
        e1.receiveEnergy(100,false);e2.receiveEnergy(100,false);e1.extractEnergy(10,false);e2.extractEnergy(10,false);
        var f=new net.minecraftforge.energy.EnergyStorage(100);f.deserializeNBT(access,e1.serializeNBT(access));
        var n=new net.neoforged.neoforge.energy.EnergyStorage(100);
        var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,access);e2.serialize(out);
        n.deserialize(TagValueInput.create(ProblemReporter.DISCARDING,access,out.buildResult()));
        if(f.getEnergyStored()!=26||n.getEnergyStored()!=26)throw new AssertionError("energy persistence");
        for(var map:List.of(net.minecraftforge.common.util.ItemStackMap.<String>createTypeAndTagMap(),
                            net.neoforged.neoforge.common.util.ItemStackMap.<String>createTypeAndTagMap())){
            map.put(new ItemStack(Items.IRON_INGOT),"metal");
            if(!"metal".equals(map.get(new ItemStack(Items.IRON_INGOT,7))))throw new AssertionError("component equality");
        }
        List<Predicate<String>> tests=List.of(x->true,x->x.equals("a"));var values=List.of("a","b");
        if(!Arrays.equals(net.minecraftforge.common.util.RecipeMatcher.findMatches(values,tests),new int[]{1,0})||
           !Arrays.equals(net.neoforged.neoforge.common.util.RecipeMatcher.findMatches(values,tests),new int[]{1,0}))
            throw new AssertionError("recipe matching");
        System.out.println("U61 STORAGE dual inventory 11-4=7, dual energy 20+13-7=26, persistence and recipe matching");
        channel.send(new Ping(61),PacketDistributor.PLAYER.with(p));
    }
}
