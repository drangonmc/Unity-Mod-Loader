package qa.unity45;
import java.util.concurrent.atomic.AtomicBoolean;
import com.mojang.serialization.MapCodec;
import net.minecraft.resources.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.commands.Commands;
import net.minecraft.world.item.crafting.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.registries.*;
import net.neoforged.neoforge.event.*;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
@Mod("unity45checks")
public class ContractMod {
    public record Enabled() implements ICondition {
        static final MapCodec<Enabled> CODEC=MapCodec.unit(new Enabled());
        public boolean test(IContext context){return true;}
        public MapCodec<Enabled> codec(){return CODEC;}
    }
    public ContractMod(IEventBus bus){
        var reg=DeferredRegister.create(NeoForgeRegistries.Keys.CONDITION_CODECS,"unity45checks");
        reg.register("enabled",()->Enabled.CODEC);reg.register(bus);
        var events=NeoForge.EVENT_BUS;
        events.addListener(OnDatapackSyncEvent.class,e->{e.sendRecipes(RecipeType.SMELTING);System.out.println("U45 SYNC "+(e.getPlayer()==null?"reload":e.getPlayer().getPlainTextName()));});
        var tick=new AtomicBoolean();events.addListener(PlayerTickEvent.Post.class,e->{if(!e.getEntity().level().isClientSide() && tick.compareAndSet(false,true))System.out.println("U45 PLAYER TICK");});
        if(net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()){Client.listen(events);TooltipContract.install(bus,events);}
        events.addListener(RegisterCommandsEvent.class,e->e.getDispatcher().register(Commands.literal("unity45conditions").requires(s->s.getEntity()==null).executes(ctx->{
            var manager=ctx.getSource().getServer().getRecipeManager();
            boolean empty=present(manager,"empty"),filled=present(manager,"filled");
            if(empty==filled || present(manager,"unknown") || !present(manager,"registered"))throw new IllegalStateException("Conditional recipe isolation");
            System.out.println("U45 CONDITIONS empty="+empty+" filled="+filled+" registered=true unknown=false");return 1;
        })));
    }
    private static boolean present(RecipeManager manager,String id){
        return manager.byKey(ResourceKey.create(Registries.RECIPE,Identifier.parse("unity45checks:"+id))).isPresent();
    }
    private static class Client {
        static void listen(IEventBus events){
            events.addListener(net.neoforged.neoforge.client.event.RecipesReceivedEvent.class,e->{
                if(!e.getRecipeTypes().contains(RecipeType.SMELTING) || e.getRecipeMap().values().stream().noneMatch(r->r.value().getType()==RecipeType.SMELTING))throw new AssertionError("Missing selected recipes");
                System.out.println("U45 CLIENT RECIPE SUBSET "+e.getRecipeMap().values().size());
            });
        }
    }
}
