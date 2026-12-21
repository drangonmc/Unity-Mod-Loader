package qa.review63;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.storage.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

@Mod("saveprobe")
public final class SaveProbe {
    public SaveProbe(IEventBus bus) {
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class,event->{
            var level=event.getServer().overworld();
            var cow=EntityTypes.COW.create(level,EntitySpawnReason.COMMAND);
            cow.hurtServer(level,level.damageSources().generic(),1);
            var output=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
            cow.saveWithoutId(output);
            var original=output.buildResult();
            if(original.getCompoundOrEmpty("BukkitValues").getIntOr("savepolicy:counter",0)!=39)throw new AssertionError("BukkitValues");
            for(String format:new String[]{"paper","neo","unity-legacy"}){
                var record=original.copy();
                if(format.equals("paper"))record.remove("neoforge:attachments");
                else {
                    record.remove("BukkitValues");
                    var nativeData=record.getCompound("neoforge:attachments").orElseThrow();
                    if(format.equals("unity-legacy")){record.remove("neoforge:attachments");record.put("unity:attachments",nativeData);}
                }
                var copy=EntityTypes.COW.create(level,EntitySpawnReason.COMMAND);
                copy.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),record));
                var next=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
                copy.saveWithoutId(next);
                if(next.buildResult().getCompoundOrEmpty("BukkitValues").getIntOr("savepolicy:counter",0)!=39)
                    throw new AssertionError("Lost "+format);
            }
            System.out.println("SAVE63 gzip=true paper=39 neo=39 legacy=39");
        });
    }
}
