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
            if(original.getCompoundOrEmpty("neoforge:attachments").contains("unity:bukkit_pdc"))
                throw new AssertionError("Duplicated entity PDC");
            for(String format:new String[]{"paper","external-clear","unity-legacy"}){
                var record=original.copy();
                if(format.equals("paper"))record.remove("neoforge:attachments");
                else {
                    var pdc=record.getCompoundOrEmpty("BukkitValues").copy();record.remove("BukkitValues");
                    var attachments=new CompoundTag();attachments.put("unity:bukkit_pdc",pdc);
                    if(format.equals("unity-legacy")){
                        record.remove("neoforge:attachments");record.put("unity:attachments",attachments);
                    }else record.put("neoforge:attachments",attachments);
                }
                var copy=EntityTypes.COW.create(level,EntitySpawnReason.COMMAND);
                copy.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),record));
                var next=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
                copy.saveWithoutId(next);
                int expected=format.equals("external-clear")?0:39;
                if(next.buildResult().getCompoundOrEmpty("BukkitValues").getIntOr("savepolicy:counter",0)!=expected)
                    throw new AssertionError("Incorrect "+format);
            }
            System.out.println("SAVE63 gzip=true paper=39 externalClear=0 legacy=39");
        });
    }
}
