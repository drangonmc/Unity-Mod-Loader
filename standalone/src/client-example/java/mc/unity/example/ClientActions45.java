package mc.unity.example;
import com.google.gson.JsonObject;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

/** Drives native container input and the author screen's own network action. */
final class ClientActions45 {
    private static String id(ItemStack stack){return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();}
    static boolean run(Minecraft mc,String action,JsonObject req,JsonObject out,boolean first,int elapsed) {
        var p=mc.player;var menu=p.containerMenu;
        if(action.equals("qaTooltip45")){
            try{
                var contract=Class.forName("qa.unity45.TooltipContract",true,mc.getClass().getClassLoader());
                if(first)contract.getMethod("start",String.class).invoke(null,req.get("mode").getAsString());
                if(elapsed<18)return false;
                int[] counters=(int[])contract.getMethod("stop").invoke(null);
                var counts=new com.google.gson.JsonArray();for(int count:counters)counts.add(count);out.add("events",counts);
                return true;
            }catch(ReflectiveOperationException e){throw new IllegalStateException(e);}
        }
        if(action.equals("qaCommands45")){
            try {
                for(String type:List.of("net.minecraftforge.client.ClientCommandHandler","net.neoforged.neoforge.client.ClientCommandHandler")){
                    var source=new com.mojang.brigadier.tree.RootCommandNode<Object>();
                    var dest=new com.mojang.brigadier.tree.RootCommandNode<Object>();
                    var target=com.mojang.brigadier.builder.LiteralArgumentBuilder.literal("target").executes(ctx->7).build();
                    var sibling=com.mojang.brigadier.builder.LiteralArgumentBuilder.literal("branch").then(target).build();
                    source.addChild(sibling);source.addChild(target);
                    source.addChild(com.mojang.brigadier.builder.LiteralArgumentBuilder.literal("alias").redirect(target).build());
                    source.addChild(com.mojang.brigadier.builder.LiteralArgumentBuilder.literal("root").redirect(source).build());
                    var node=com.mojang.brigadier.tree.CommandNode.class;
                    var copy=Class.forName(type,true,mc.getClass().getClassLoader()).getDeclaredMethod("copy",node,node);
                    copy.setAccessible(true);copy.invoke(null,source,dest);
                    if(dest.getChild("target")==target || dest.getChild("alias").getRedirect()!=dest.getChild("target")
                        || dest.getChild("root").getRedirect()!=dest || dest.getChild("branch").getChild("target")!=dest.getChild("target"))throw new AssertionError(type);
                    out.addProperty(type,true);
                }
            }catch(ReflectiveOperationException failure){throw new IllegalStateException(failure);}
            return true;
        }
        if(action.equals("qaCraft45")){
            if(!(menu instanceof CraftingMenu))throw new IllegalStateException("Expected workbench");
            if(first){
                java.util.function.BiConsumer<Integer,Integer> click=(slot,button)->mc.gameMode.handleContainerInput(menu.containerId,slot,button,ContainerInput.PICKUP,p);
                ClientActions44.ingredient(p,menu,click,"minecraft:stick",new int[]{1,3,7,9});
                ClientActions44.ingredient(p,menu,click,"minecraft:oak_planks",new int[]{2,8});
                ClientActions44.ingredient(p,menu,click,"minecraft:oak_trapdoor",new int[]{4,6});
                ClientActions44.ingredient(p,menu,click,"minecraft:chest",new int[]{5});
            }
            var result=menu.getSlot(0).getItem();if(elapsed<4||result.isEmpty())return false;
            if(!id(result).equals("toms_storage:inventory_cable")||result.getCount()!=6)throw new AssertionError(result);
            out.addProperty("cable",id(result));out.addProperty("count",result.getCount());
            mc.gameMode.handleContainerInput(menu.containerId,0,0,ContainerInput.QUICK_MOVE,p);return true;
        }
        var screen=mc.gui.screen();
        if(screen==null || !screen.getClass().getName().equals("com.tom.storagemod.screen.StorageTerminalScreen"))
            throw new IllegalStateException("Expected author storage screen: "+screen);
        try{
            Object found=null;long count=0;
            var items=(List<?>)menu.getClass().getField("itemListClient").get(menu);
            String wanted=req.get("id").getAsString();
            for(var entry:items){
                var stack=(ItemStack)entry.getClass().getMethod("getStack").invoke(entry);
                if(id(stack).equals(wanted)){found=entry;count+=((Number)entry.getClass().getMethod("getQuantity").invoke(entry)).longValue();}
            }
            out.addProperty("count",count);out.addProperty("screen",screen.getClass().getName());out.addProperty("cursor",id(menu.getCarried()));
            if(action.equals("qaNetwork45"))return true;
            if(action.equals("qaDeposit45")){
                var source=menu.slots.stream().filter(slot->slot.container==p.getInventory() && id(slot.getItem()).equals(wanted)).findFirst().orElseThrow();
                mc.gameMode.handleContainerInput(menu.containerId,source.index,0,ContainerInput.QUICK_MOVE,p);return true;
            }
            if(action.equals("qaWithdraw45")){
                if(first){
                    if(found==null || !menu.getCarried().isEmpty())throw new IllegalStateException("Expected a visible item and an empty cursor");
                    var owner=screen.getClass().getSuperclass();var click=Arrays.stream(owner.getDeclaredMethods()).filter(method->method.getName().equals("storageSlotClick")).findFirst().orElseThrow();
                    click.setAccessible(true);
                    var one=click.getParameterTypes()[1].getField("PULL_ONE").get(null);
                    click.invoke(screen,found,one,false);
                }
                if(!id(menu.getCarried()).equals(wanted))return false;
                int amount=menu.getCarried().getCount();if(amount!=1)throw new AssertionError("Expected one item on cursor: "+amount);
                var dest=menu.slots.stream().filter(slot->slot.container==p.getInventory() && slot.getItem().isEmpty() && slot.mayPlace(menu.getCarried())).findFirst().orElseThrow();
                mc.gameMode.handleContainerInput(menu.containerId,dest.index,0,ContainerInput.PICKUP,p);out.addProperty("taken",amount);return true;
            }
            throw new IllegalArgumentException(action);
        }catch(ReflectiveOperationException e){throw new IllegalStateException(action,e);}
    }
}
