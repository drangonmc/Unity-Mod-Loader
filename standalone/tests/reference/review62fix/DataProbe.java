package qa.review62;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.builtin.*;

@Mod("dataprobe")
public final class DataProbe {
    public DataProbe(ModContainer container) {
        var builder = new ModConfigSpec.Builder();
        var value = builder.define("flag", true);
        container.registerConfig(ModConfig.Type.COMMON, builder.build());
        NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, e -> e.getDispatcher().register(
            Commands.literal("reviewdatamap").executes(context -> {
                try {
                    var entry = (Compostable)Holder.class.getMethod("getData", DataMapType.class)
                        .invoke(new net.minecraft.world.item.ItemStack(Items.DIAMOND).typeHolder(), NeoForgeDataMaps.COMPOSTABLES);
                    System.out.println("REVIEW_MAP chance=" + (entry == null ? "absent" : entry.chance()) + " flag=" + value.get());
                } catch (ReflectiveOperationException ex) { throw new IllegalStateException(ex); }
                return 1;
            })));
    }
}
