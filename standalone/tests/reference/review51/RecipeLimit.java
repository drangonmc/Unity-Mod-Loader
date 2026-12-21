package qa.unity51.limit;
import com.mojang.brigadier.arguments.BoolArgumentType;
import net.fabricmc.api.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.recipe.v1.sync.RecipeSynchronization;
import net.fabricmc.fabric.api.client.recipe.v1.sync.ClientRecipeSynchronizedEvent;
import net.minecraft.commands.Commands;
import net.minecraft.world.item.crafting.*;
public class RecipeLimit implements ModInitializer {
    public static final ThreadLocal<Boolean> expand=new ThreadLocal<>();
    public void onInitialize(){
        RecipeSynchronization.synchronizeRecipeSerializer(SmeltingRecipe.SERIALIZER);
        CommandRegistrationCallback.EVENT.register((d,r,env)->d.register(Commands.literal("unity51limit").requires(s->s.getEntity()==null)
            .then(Commands.argument("large",BoolArgumentType.bool()).executes(ctx->{
                expand.set(BoolArgumentType.getBool(ctx,"large"));
                try{mc.unity.adapter.fabric.LightRecipes.send(ctx.getSource().getServer().getPlayerList(),null);}
                finally{expand.remove();}
                System.out.println("U51 LIMIT SENT");return 1;
            }))));
    }
    public static class Client implements ClientModInitializer{
        public void onInitializeClient(){ClientRecipeSynchronizedEvent.EVENT.register((mc,recipes)->System.out.println("U51 LIMIT RECIPES "+recipes.recipes().size()));}
    }
}
