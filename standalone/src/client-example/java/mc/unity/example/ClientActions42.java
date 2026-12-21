package mc.unity.example;

import com.google.gson.JsonObject;
import java.lang.invoke.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.components.events.*;
import net.minecraft.core.registries.BuiltInRegistries;

final class ClientActions42 {
    static boolean run(Minecraft mc,String action,JsonObject request,JsonObject out,boolean first,int elapsed){
        try{
            switch(action){
                case "qaHud42" -> {
                    var probe=Class.forName("qa.unity42.Observation",true,mc.getClass().getClassLoader());
                    if(first)probe.getMethod("start").invoke(null);
                    if(elapsed<15)return false;
                    var counts=(Map<?,?>)probe.getMethod("stop").invoke(null);
                    var json=new JsonObject();counts.forEach((k,v)->json.addProperty(k.toString(),(Number)v));out.add("drawn",json);
                }
                case "qaConfigOpen42" -> {
                    if(first){
                        var owner=net.neoforged.fml.ModList.get().getModContainerById(request.get("id").getAsString()).orElseThrow();
                        var factory=net.neoforged.neoforge.client.gui.IConfigScreenFactory.getForMod(owner.getModInfo()).orElseThrow();
                        mc.gui.setScreen(factory.createScreen(owner,new net.minecraft.client.gui.screens.TitleScreen()));
                    }
                    if(elapsed<5)return false;
                    var screen=mc.gui.screen();
                    if(screen==null||screen.children().isEmpty())throw new AssertionError("Configuration screen did not initialize");
                    out.addProperty("class",screen.getClass().getName());out.addProperty("controls",screen.children().size());
                    mc.gui.setScreen(null);
                }
                case "qaScreen42" -> {
                    if(first && request.has("openKeys")) mc.gui.setScreen(new KeyBindsScreen(mc.gui.screen(),mc.options));
                    if(first && request.has("close")) mc.gui.setScreen(null);
                    if(elapsed<5)return false;
                    var screen=mc.gui.screen();out.addProperty("class",screen==null?"":screen.getClass().getName());
                    if(screen!=null){out.addProperty("title",screen.getTitle().getString());out.addProperty("controls",screen.children().size());}
                }
                case "qaKey42" -> {
                    if(first){
                        var lookup=MethodHandles.privateLookupIn(KeyboardHandler.class,MethodHandles.lookup());
                        var key=new net.minecraft.client.input.KeyEvent(298,0,0);
                        var press=lookup.findVirtual(KeyboardHandler.class,"keyPress",MethodType.methodType(void.class,long.class,int.class,key.getClass()));
                        press.invoke(mc.keyboardHandler,mc.getWindow().handle(),1,key);
                        press.invoke(mc.keyboardHandler,mc.getWindow().handle(),0,key);
                    }
                    if(elapsed<5)return false;
                    var counters=Class.forName("qa.unity42.screens.ScreenWitness",true,mc.getClass().getClassLoader());
                    for(String name:List.of("initPre","initPost","renderPre","renderPost","background","foreground","blocked","released"))
                        out.addProperty(name,counters.getField(name).getInt(null));
                }
                case "qaSearch42" -> {
                    var screen=mc.gui.screen();var field=screen.getClass().getDeclaredField("search");field.setAccessible(true);
                    var box=(EditBox)field.get(screen);
                    if(first)box.setValue(request.get("query").getAsString());
                    if(elapsed<12)return false;
                    var list=screen.getClass().getDeclaredField("newKeyList");list.setAccessible(true);
                    var widget=(AbstractSelectionList<?>)((java.util.function.Supplier<?>)list.get(screen)).get();
                    out.addProperty("entries",widget.children().size());out.addProperty("text",box.getValue());out.addProperty("widget",box.getClass().getName());
                }
                case "qaWheel42" -> {
                    var screen=(AbstractContainerScreen<?>)mc.gui.screen();var index=request.get("menuSlot").getAsInt();
                    var target=screen.getMenu().getSlot(index);var window=mc.getWindow();
                    var lookup=MethodHandles.privateLookupIn(AbstractContainerScreen.class,MethodHandles.lookup());
                    int x=(int)lookup.findGetter(AbstractContainerScreen.class,"leftPos",int.class).invoke(screen)+target.x+8;
                    int y=(int)lookup.findGetter(AbstractContainerScreen.class,"topPos",int.class).invoke(screen)+target.y+8;
                    var mouse=MethodHandles.privateLookupIn(MouseHandler.class,MethodHandles.lookup());var sig=MethodType.methodType(void.class,long.class,double.class,double.class);
                    if(first)mouse.findVirtual(MouseHandler.class,"onMove",sig).invoke(mc.mouseHandler,window.handle(),x*window.getScreenWidth()/(double)window.getGuiScaledWidth(),y*window.getScreenHeight()/(double)window.getGuiScaledHeight());
                    if(elapsed==3)mouse.findVirtual(MouseHandler.class,"onScroll",sig).invoke(mc.mouseHandler,window.handle(),0d,request.get("delta").getAsDouble());
                    if(elapsed<13)return false;
                    out.addProperty("count",target.getItem().getCount());out.addProperty("item",BuiltInRegistries.ITEM.getKey(target.getItem().getItem()).toString());
                }
                default -> throw new IllegalArgumentException(action);
            }
        }catch(Throwable t){if(t instanceof Error e)throw e;throw new IllegalStateException(action,t);}
        return true;
    }
}
