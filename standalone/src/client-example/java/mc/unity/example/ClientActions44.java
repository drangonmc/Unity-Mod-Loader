package mc.unity.example;

import com.google.gson.JsonObject;
import java.util.List;
import java.nio.file.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.inventory.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.*;

final class ClientActions44 {
    private static CompletableFuture<Boolean> saved;
    static boolean run(Minecraft mc,String action,JsonObject req,JsonObject out,boolean first,int elapsed){
        try{
            if(action.equals("qaMap44")){
                var observer=Class.forName("qa.unity44.MapObservation",true,mc.getClass().getClassLoader());
                if(first){observer.getMethod("start").invoke(null);mc.options.keyShift.isDown();}
                if(elapsed<24)return false;
                for(String field:List.of("submitted","rendered","hooks","x","y","width","height"))out.addProperty(field,observer.getField(field).getInt(null));
                observer.getField("active").setBoolean(null,false);out.addProperty("scale",mc.getWindow().getGuiScale());return true;
            }
            if(action.equals("qaShot44")){
                if(first){
                    String name=req.get("label").getAsString();if(!name.matches("[a-z0-9-]+"))throw new IllegalArgumentException(name);
                    var path=Path.of(System.getProperty("unity.qa.io")).resolve(name+".png");
                    saved=new CompletableFuture<>();
                    Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(),img->{try(img){img.writeToFile(path);saved.complete(true);}catch(Throwable e){saved.completeExceptionally(e);}});
                }
                if(!saved.isDone())return false;out.addProperty("saved",saved.join());return true;
            }
            if(action.equals("qaHotbar44")){
                var player=mc.player;var inventory=player.inventoryMenu;int hot=req.get("hot").getAsInt();String id=req.get("id").getAsString();
                if(first){
                    var from=inventory.slots.stream().filter(slot->slot.container==player.getInventory() && !slot.getItem().isEmpty() && BuiltInRegistries.ITEM.getKey(slot.getItem().getItem()).toString().equals(id)).findFirst().orElseThrow();
                    if(from.getContainerSlot()!=hot)mc.gameMode.handleContainerInput(inventory.containerId,from.index,hot,ContainerInput.SWAP,player);
                }
                var stack=player.getInventory().getItem(hot);
                if(!BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(id) || elapsed<3)return false;
                out.addProperty("count",stack.getCount());return true;
            }
            if(action.equals("qaCraft44")){
                var p=mc.player;var menu=p.containerMenu;
                if(!(menu instanceof CraftingMenu))throw new IllegalStateException("Expected the crafting table");
                String type=req.get("kind").getAsString();String wanted=type.equals("full")?"tinypipes:full_item_pipe":"tinypipes:item_pipe";
                if(first){
                    if(!menu.getCarried().isEmpty())throw new IllegalStateException("Occupied cursor");
                    java.util.function.BiConsumer<Integer,Integer> click=(slot,button)->mc.gameMode.handleContainerInput(menu.containerId,slot,button,ContainerInput.PICKUP,p);
                    if(type.equals("full")){
                        ingredient(p,menu,click,"minecraft:iron_ingot",new int[]{1,2,3,4,6,8});
                        ingredient(p,menu,click,"minecraft:chest",new int[]{5});
                    }else{
                        ingredient(p,menu,click,"tinypipes:full_item_pipe",new int[]{1,3});
                        ingredient(p,menu,click,req.get("silicon").getAsString(),new int[]{2});
                    }
                }
                var result=menu.getSlot(0).getItem();
                if(elapsed<4||result.isEmpty())return false;
                var id=BuiltInRegistries.ITEM.getKey(result.getItem()).toString();
                if(!wanted.equals(id)||result.getCount()!=8)throw new IllegalStateException("Unexpected crafting result "+result);
                out.addProperty("result",id);out.addProperty("count",result.getCount());
                mc.gameMode.handleContainerInput(menu.containerId,0,0,ContainerInput.QUICK_MOVE,p);
                return true;
            }
            throw new IllegalArgumentException(action);
        }catch(ReflectiveOperationException e){throw new IllegalStateException(action,e);}
    }
    private static void ingredient(net.minecraft.world.entity.player.Player player,AbstractContainerMenu m,java.util.function.BiConsumer<Integer,Integer> click,String id,int[] pattern){
        var source=m.slots.stream().filter(s->s.container==player.getInventory() && !s.getItem().isEmpty() && s.getItem().getCount()>=pattern.length && BuiltInRegistries.ITEM.getKey(s.getItem().getItem()).toString().equals(id)).findFirst().orElseThrow(()->new IllegalStateException("Missing ingredient "+id));
        click.accept(source.index,0);for(int index:pattern)click.accept(index,1);
        if(!m.getCarried().isEmpty())click.accept(source.index,0);
    }
}
