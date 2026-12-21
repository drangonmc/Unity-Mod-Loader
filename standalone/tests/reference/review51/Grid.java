package qa.unity51;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Items;
public final class Grid implements ModInitializer {
    public void onInitialize(){CommandRegistrationCallback.EVENT.register((d,ctx,env)->d.register(Commands.literal("unity51grid").requires(s->s.getEntity()==null)
        .then(Commands.argument("player",EntityArgument.player()).executes(c->{
            var p=EntityArgument.getPlayer(c,"player");var menu=p.containerMenu;
            boolean ready=menu instanceof CraftingMenu && menu.getSlot(0).getItem().is(Items.IRON_BLOCK);
            for(int i=1;ready&&i<=9;i++)ready=menu.getSlot(i).getItem().is(Items.IRON_INGOT)&&menu.getSlot(i).getItem().getCount()==1;
            System.out.println("U51 GRID "+p.getPlainTextName()+" filled="+ready+" ingots="+p.getInventory().countItem(Items.IRON_INGOT)+" blocks="+p.getInventory().countItem(Items.IRON_BLOCK));
            return 1;
        }))));}
}
