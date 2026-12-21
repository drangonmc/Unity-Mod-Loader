package qa.unity51;
import java.util.*;
import java.lang.reflect.*;
import com.google.gson.JsonObject;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.runtime.IJeiRuntime;
import mezz.jei.gui.elements.IconButton;
import mezz.jei.gui.recipes.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;

@mezz.jei.api.JeiPlugin
public final class JeiUi implements IModPlugin {
    private static volatile IJeiRuntime runtime;
    public Identifier getPluginUid(){return Identifier.parse("unity51qa:observer");}
    public void onRuntimeAvailable(IJeiRuntime active){runtime=active;System.out.println("U53 JEI observer received runtime");}
    public void onRuntimeUnavailable(){runtime=null;}
    private static Object field(Object owner,String name)throws ReflectiveOperationException{
        var field=owner.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(owner);
    }
    private static boolean toastAreaClear(Minecraft client)throws ReflectiveOperationException {
        var manager=client.gui.toastManager();
        return ((Collection<?>)field(manager,"visibleToasts")).isEmpty() && ((Collection<?>)field(manager,"queued")).isEmpty();
    }
    private static void click(Minecraft mc,double x,double y)throws ReflectiveOperationException{
        var mouse=mc.mouseHandler;var w=mc.getWindow();
        var move=mouse.getClass().getDeclaredMethod("onMove",long.class,double.class,double.class);
        var button=mouse.getClass().getDeclaredMethod("onButton",long.class,MouseButtonInfo.class,int.class);
        move.setAccessible(true);button.setAccessible(true);
        move.invoke(mouse,w.handle(),x*w.getScreenWidth()/w.getGuiScaledWidth(),y*w.getScreenHeight()/w.getGuiScaledHeight());
        var left=new MouseButtonInfo(0,0);button.invoke(mouse,w.handle(),left,1);button.invoke(mouse,w.handle(),left,0);
    }
    public static boolean action(Minecraft mc,String action,JsonObject req,JsonObject out,boolean first,int elapsed)throws Exception{
        var api=runtime;
        if(api==null){if(elapsed==25)System.out.println("U53 JEI runtime still missing");return false;}
        var menu=mc.player.containerMenu;
        switch(action){
        case "qaJeiSearch51" -> {
            var overlay=api.getIngredientListOverlay();
            if(!overlay.isListDisplayed()){if(elapsed==25)System.out.println("U53 JEI overlay hidden "+mc.gui.screen());return false;}
            var input=(EditBox)field(overlay,"searchField");
            if(first){
                api.getIngredientFilter().setFilterText("");
                click(mc,input.getX()+input.getWidth()/2d,input.getY()+input.getHeight()/2d);
                var typed=mc.keyboardHandler.getClass().getDeclaredMethod("charTyped",long.class,net.minecraft.client.input.CharacterEvent.class);
                typed.setAccessible(true);
                for(int c:"block of iron".toCharArray())typed.invoke(mc.keyboardHandler,mc.getWindow().handle(),new net.minecraft.client.input.CharacterEvent(c));
                return false;
            }
            if(elapsed==25)System.out.println("U53 JEI search field="+input.getValue()+" filter="+api.getIngredientFilter().getFilterText()+" visible="+overlay.getVisibleIngredients(VanillaTypes.ITEM_STACK).size());
            if(!input.getValue().equals("block of iron") || !api.getIngredientFilter().getFilterText().equals(input.getValue()))return false;
            var visible=overlay.getVisibleIngredients(VanillaTypes.ITEM_STACK);
            if(visible.stream().noneMatch(stack->stack.is(Items.IRON_BLOCK)))return false;
            if(!toastAreaClear(mc))return false;
            out.addProperty("field",input.getValue());out.addProperty("visibleResults",visible.size());out.addProperty("match","minecraft:iron_block");
        }
        case "qaJeiRecipe51" -> {
            if(first){var focus=api.getJeiHelpers().getFocusFactory().createFocus(RecipeIngredientRole.OUTPUT,VanillaTypes.ITEM_STACK,new ItemStack(Items.IRON_BLOCK));
                api.getRecipesGui().show(focus);return false;}
            if(!(mc.gui.screen() instanceof RecipesGui gui))return false;
            var layout=ironLayout(gui);if(layout==null)return false;
            if(!toastAreaClear(mc))return false;
            out.addProperty("screen",gui.getClass().getName());out.addProperty("inputSlots",9);out.addProperty("output","minecraft:iron_block");
        }
        case "qaJeiTransfer51" -> {
            if(first){
                var screen=(RecipesGui)mc.gui.screen();var chosen=ironLayout(screen);
                if(chosen==null)throw new AssertionError("Missing iron compression recipe");
                var transfer=field(chosen,"transferButton");var buttons=(List<?>)field(chosen,"buttons");
                IconButton target=null;
                for(var button:buttons)if(field(button,"controller")==transfer)target=(IconButton)button;
                if(target==null||!target.isVisible())throw new AssertionError("No visible JEI transfer button");
                var rect=target.getArea();click(mc,rect.getX()+rect.getWidth()/2d,rect.getY()+rect.getHeight()/2d);return false;
            }
            if(!(menu instanceof CraftingMenu) || !menu.getSlot(0).getItem().is(Items.IRON_BLOCK))return false;
            for(int i=1;i<=9;i++)if(!menu.getSlot(i).getItem().is(Items.IRON_INGOT) || menu.getSlot(i).getItem().getCount()!=1)return false;
            out.addProperty("gridIron",9);out.addProperty("screenAfterClick",mc.gui.screen().getClass().getSimpleName());
        }
        case "qaJeiTake51" -> {
            if(first){mc.gameMode.handleContainerInput(menu.containerId,0,0,ContainerInput.QUICK_MOVE,mc.player);return false;}
            if(mc.player.getInventory().countItem(Items.IRON_BLOCK)!=1 || !menu.getSlot(0).getItem().isEmpty())return false;
            out.addProperty("ingots",mc.player.getInventory().countItem(Items.IRON_INGOT));out.addProperty("ironBlocks",1);
        }
        case "qaJeiClose51" -> {
            if(mc.gui.screen() instanceof RecipesGui gui)gui.onClose();
            if(mc.player.containerMenu!=mc.player.inventoryMenu)mc.player.closeContainer();
        }
        case "qaJeiStore51" -> {
            if(first){
                var slot=menu.slots.stream().filter(v->v.container==mc.player.getInventory() && v.getItem().is(Items.IRON_BLOCK)).findFirst().orElseThrow();
                mc.gameMode.handleContainerInput(menu.containerId,slot.index,0,ContainerInput.QUICK_MOVE,mc.player);
            }
            if(mc.player.getInventory().countItem(Items.IRON_BLOCK)!=0)return false;
        }
        case "qaJeiChest51" -> {
            int count=menu.slots.stream().filter(v->v.container!=mc.player.getInventory() && v.getItem().is(Items.IRON_BLOCK)).mapToInt(v->v.getItem().getCount()).sum();
            if(count!=1)return false;out.addProperty("ironBlocks",count);
        }
        default -> throw new IllegalArgumentException(action);
        }
        return true;
    }
    private static IRecipeLayoutWithButtons<?> ironLayout(RecipesGui gui)throws ReflectiveOperationException{
        var layouts=(List<?>)field(gui.getRecipeLayouts(),"recipeLayoutsWithButtons");
        for(Object node:layouts){
            var row=(IRecipeLayoutWithButtons<?>)node;
            var slots=row.getRecipeLayout().getRecipeSlotsView();
            var inputs=slots.getSlotViews(RecipeIngredientRole.INPUT);var outputs=slots.getSlotViews(RecipeIngredientRole.OUTPUT);
            if(inputs.size()==9 && inputs.stream().allMatch(s->s.getItemStacks().anyMatch(v->v.is(Items.IRON_INGOT))) &&
               outputs.stream().anyMatch(s->s.getItemStacks().anyMatch(v->v.is(Items.IRON_BLOCK))))return row;
        }
        return null;
    }
}
