package qa.unity46;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.minecraft.world.item.crafting.RecipeType;

@Mod("unity46server")
public final class VanillaListener {
    private static volatile boolean request=Boolean.getBoolean("unity46.requestRecipes");
    private static final java.util.Map<String,Integer> sent=new java.util.concurrent.ConcurrentHashMap<>();
    public static void sent(String name){sent.merge(name,1,Integer::sum);}
    public VanillaListener(){
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.RegisterCommandsEvent.class,event->{
            var root=net.minecraft.commands.Commands.literal("unity46wire").requires(source->source.getEntity()==null);
            root.executes(ctx->{System.out.println("U46 WIRE stock="+sent.getOrDefault("Vanilla46",0)+" unity="+sent.getOrDefault("Unity46",0));return 1;});
            root.then(net.minecraft.commands.Commands.argument("requested",com.mojang.brigadier.arguments.BoolArgumentType.bool()).executes(ctx->{
                request=com.mojang.brigadier.arguments.BoolArgumentType.getBool(ctx,"requested");System.out.println("U46 REQUEST "+request);return 1;
            }));
            event.getDispatcher().register(root);
        });
        NeoForge.EVENT_BUS.addListener(OnDatapackSyncEvent.class,event->{
            boolean requested=request;
            if(requested)event.sendRecipes(RecipeType.SMELTING);
            System.out.println("U46 RECIPE "+(event.getPlayer()==null?"reload":"join")+" requested="+requested);
        });
    }
}

