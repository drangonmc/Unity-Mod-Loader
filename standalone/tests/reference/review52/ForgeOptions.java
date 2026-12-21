package qa.unity52.forge;
import java.util.*;
import com.electronwill.nightconfig.core.EnumGetMethod;
import net.minecraft.commands.Commands;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

@Mod("unity52config")
public class ForgeOptions {
    enum Choice { FIRST, SECOND }
    public ForgeOptions(){
        var builder=new ForgeConfigSpec.Builder();
        var choice=builder.defineEnum(List.of("options","mode"),Choice.FIRST,EnumGetMethod.NAME_IGNORECASE,List.of(Choice.FIRST,Choice.SECOND));
        var range=builder.defineInRange(List.of("options","max"),()->7L,1L,99L);
        var allowed=builder.defineInList(List.of("options","team"),()->"red",List.of("red","blue"));
        var nums=builder.defineListAllowEmpty(List.of("options","items"),()->List.of(1,2),v->v instanceof Integer);
        var spec=builder.build();ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON,spec,"unity52-forge.toml");
        RegisterCommandsEvent.BUS.addListener(e->e.getDispatcher().register(Commands.literal("unity52forgeconfig").requires(s->s.getEntity()==null).executes(ctx->{
            if(!spec.isLoaded() || !nums.get().equals(List.of(1,2)))throw new AssertionError("list defaults");
            System.out.println("U52 CONFIG "+choice.get()+" "+range.get()+" "+allowed.get()+" "+nums.get());
            choice.set(Choice.SECOND);range.set(41L);allowed.set("blue");range.save();return 1;
        })));
    }
}
