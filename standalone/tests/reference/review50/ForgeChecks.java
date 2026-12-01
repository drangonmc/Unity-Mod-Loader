package qa.unity50.forge;
import net.minecraft.commands.Commands;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.registries.ForgeRegistries;
@Mod("unity50forge")
public final class ForgeChecks {
    static int pre,post;
    public ForgeChecks(){
        var container=ModLoadingContext.get().getContainer();var b=new ForgeConfigSpec.Builder();
        var option=b.defineInRange("slots",7,1,10);var config=new ModConfig(ModConfig.Type.COMMON,b.build(),container,"unity50-forge.toml");container.addConfig(config);
        TickEvent.LevelTickEvent.Pre.BUS.addListener(e->{if(e.side().isServer())pre++;});
        TickEvent.LevelTickEvent.Post.BUS.addListener(e->{if(e.side().isServer())post++;});
        LivingDeathEvent.BUS.addListener((java.util.function.Predicate<LivingDeathEvent>)e->{
            if(!e.getEntity().entityTags().contains("unity50death"))return false;
            System.out.println("U50 FORGE death cancelled");return true;
        });
        RegisterCommandsEvent.BUS.addListener(e->e.getDispatcher().register(Commands.literal("unity50forge").requires(s->s.getEntity()==null).executes(ctx->{
            var registry=ForgeRegistries.ITEMS;var key=Identifier.withDefaultNamespace("stick");
            if(!registry.getKeys().contains(key) || registry.getEntries().stream().noneMatch(v->v.getKey().identifier().equals(key)&&v.getValue()==Items.STICK)
                || option.get()!=7 || pre==0 || post==0 || !config.getModId().equals("unity50forge"))throw new AssertionError("Forge config, registry or tick");
            System.out.println("U50 FORGE config=7 registry=stick ticks="+pre+"/"+post);return 1;
        })));
    }
}
