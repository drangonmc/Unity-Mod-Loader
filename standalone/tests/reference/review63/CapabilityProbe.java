package qa.review63;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.storage.*;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod("capreview")
public final class CapabilityProbe {
    private static final Capability<java.util.concurrent.atomic.AtomicInteger> COUNTER=CapabilityManager.get(new CapabilityToken<java.util.concurrent.atomic.AtomicInteger>(){});
    private static final class Provider implements ICapabilitySerializable<CompoundTag> {
        final java.util.concurrent.atomic.AtomicInteger value=new java.util.concurrent.atomic.AtomicInteger(1);
        final LazyOptional<java.util.concurrent.atomic.AtomicInteger> ref=LazyOptional.of(()->value);
        public <T> LazyOptional<T> getCapability(Capability<T> type,Direction side){
            return type==COUNTER?ref.cast():LazyOptional.empty();
        }
        public CompoundTag serializeNBT(HolderLookup.Provider lookup){
            var tag=new CompoundTag();tag.putInt("counter",value.get());return tag;
        }
        public void deserializeNBT(HolderLookup.Provider lookup,CompoundTag data){value.set(data.getIntOr("counter",0));}
    }
    @Mod.EventBusSubscriber(modid="capreview",bus=Mod.EventBusSubscriber.Bus.FORGE)
    public static final class Subscriber {
        @net.minecraftforge.eventbus.api.listener.SubscribeEvent
        public static void ready(ServerStartedEvent event){if(event.getServer()==null)throw new AssertionError("Missing server");}
        static {
            String owner=net.minecraftforge.fml.ModLoadingContext.get().getActiveNamespace();
            if(!owner.equals("capreview"))throw new AssertionError("Wrong subscriber owner "+owner);
            System.out.println("U64_SUBSCRIBER owner="+owner);
        }
    }
    public CapabilityProbe(FMLJavaModLoadingContext ctx){
        AttachCapabilitiesEvent.Entities.BUS.addListener(e->{
            if(e.getObject().getType()!=EntityTypes.COW)return;
            var provider=new Provider();
            e.addCapability(Identifier.parse("capreview:counter"),provider);
            e.addListener(provider.ref::invalidate);
        });
        ServerStartedEvent.BUS.addListener(e->{
            var level=e.getServer().overworld();
            var first=EntityTypes.COW.create(level,EntitySpawnReason.COMMAND);
            var capability=((ICapabilityProvider)first).getCapability(COUNTER);
            capability.resolve().orElseThrow().set(37);
            var output=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            first.saveWithoutId(output);
            var tag=output.buildResult();
            int saved=tag.getCompoundOrEmpty("ForgeCaps").getCompoundOrEmpty("capreview:counter").getIntOr("counter",0);
            first.discard();
            tag.getCompoundOrEmpty("ForgeCaps").getCompoundOrEmpty("capreview:counter").putString("obsolete","previous serializer");
            var copy=EntityTypes.COW.create(level,EntitySpawnReason.COMMAND);
            copy.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),tag));
            int recovered=((ICapabilityProvider)copy).getCapability(COUNTER).resolve().orElseThrow().get();
            if(saved!=37 || recovered!=37 || capability.isPresent())throw new AssertionError("Capability save/load/invalidate "+saved+" "+recovered);
            var updated=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            copy.saveWithoutId(updated);
            if(updated.buildResult().getCompoundOrEmpty("ForgeCaps").getCompoundOrEmpty("capreview:counter").contains("obsolete"))
                throw new AssertionError("Removed data reappeared");
            System.out.println("U64_CAP oldKeyAbsent=true");
            System.out.println("CAP63 stored=37 loaded=37 invalidated=true");
        });
    }
}
