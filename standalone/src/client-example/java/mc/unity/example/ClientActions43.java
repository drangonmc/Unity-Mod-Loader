package mc.unity.example;

import java.lang.invoke.*;
import java.util.*;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.client.extensions.IKeyMappingExtension;

final class ClientActions43 {
    private static IKeyMappingExtension extension(KeyMapping value){return (IKeyMappingExtension)(Object)value;}
    private static void key(Minecraft mc,int code,int action,int flags)throws Throwable{
        var handle=MethodHandles.privateLookupIn(KeyboardHandler.class,MethodHandles.lookup()).findVirtual(KeyboardHandler.class,"keyPress",MethodType.methodType(void.class,long.class,int.class,KeyEvent.class));
        handle.invoke(mc.keyboardHandler,mc.getWindow().handle(),action,new KeyEvent(code,0,flags));
    }
    static boolean run(Minecraft mc,String action,JsonObject req,JsonObject out,boolean first,int elapsed){
        try{
            if(action.equals("qaLocal43")){
                var cls=Class.forName("qa.unity42.screens.ScreenWitness",true,mc.getClass().getClassLoader());
                out.addProperty("commands",cls.getField("clientCommands").getInt(null));
                out.addProperty("rawKeys",cls.getField("rawKeys").getInt(null));out.addProperty("hud",cls.getField("hudFrames").getInt(null));return true;
            }
            if(action.equals("qaChord43")){
                var mod=KeyModifier.valueOf(req.get("modifier").getAsString());int modifierCode=mod==KeyModifier.SHIFT?340:341,flags=mod==KeyModifier.SHIFT?1:2,code=80;
                var main=Objects.requireNonNull(KeyMapping.get("zoomify.key.zoom"));
                var plain=Objects.requireNonNull(KeyMapping.get("zoomify.key.zoom.secondary"));
                var ext=extension(main);
                if(req.get("configure").getAsBoolean()){
                    mc.gui.setScreen(new KeyBindsScreen(null,mc.options));
                    var keys=(KeyBindsScreen)mc.gui.screen();if(!keys.getClass().getName().startsWith("com.blamejared.controlling."))throw new AssertionError("Controlling screen missing");
                    keys.selectedKey=main;
                    key(mc,modifierCode,1,flags);key(mc,code,1,flags);key(mc,code,0,flags);key(mc,modifierCode,0,0);
                    keys.selectedKey=plain;key(mc,code,1,0);key(mc,code,0,0);mc.gui.setScreen(null);mc.options.save();
                }
                if(ext.getKeyModifier()!=mod || extension(plain).getKeyModifier()!=KeyModifier.NONE || ext.getKey().getValue()!=code || extension(plain).getKey().getValue()!=code)
                    throw new AssertionError("Wrong persisted keys: "+ext.getKeyModifier()+" "+ext.getKey()+" / "+extension(plain).getKey());
                while(main.consumeClick()){}while(plain.consumeClick()){}
                key(mc,code,1,0);out.addProperty("plainMain",main.consumeClick());out.addProperty("plainSecondary",plain.consumeClick());key(mc,code,0,0);
                key(mc,modifierCode,1,flags);key(mc,code,1,flags);out.addProperty("chordMain",main.consumeClick());out.addProperty("chordSecondary",plain.consumeClick());key(mc,modifierCode,0,0);key(mc,code,0,0);
                out.addProperty("matchesPlain",main.matches(new KeyEvent(code,0,0)));out.addProperty("matchesChord",main.matches(new KeyEvent(code,0,flags)));
                out.addProperty("clashWithPlain",main.same(plain));
                var label=main.getTranslatedKeyMessage().getString();if(!label.toUpperCase(Locale.ROOT).contains("P") || !label.contains("+"))throw new AssertionError("Unreadable modifier label "+label);out.addProperty("text",label);out.addProperty("modifier",ext.getKeyModifier().name());
                var tmp=extension(plain);var bound=tmp.getKey();try{
                    tmp.setKeyModifierAndCode(mod==KeyModifier.SHIFT?KeyModifier.ALT:KeyModifier.SHIFT,bound);
                    out.addProperty("otherModifierConflict",main.same(plain));
                    tmp.setKeyModifierAndCode(mod,InputConstants.Type.MOUSE.getOrCreate(3));
                    out.addProperty("mousePlain",plain.matchesMouse(new MouseButtonEvent(4,4,new MouseButtonInfo(3,0))));
                    out.addProperty("mouseChord",plain.matchesMouse(new MouseButtonEvent(4,4,new MouseButtonInfo(3,flags))));
                }finally{tmp.setKeyModifierAndCode(null,bound);}
                return true;
            }
            var type=Class.forName("qa.unity43.HudTrace",true,mc.getClass().getClassLoader());
            if(action.equals("qaEffects43")){
                if(first){
                    type.getField("effectPre").setInt(null,0);type.getField("effectDraws").setInt(null,0);
                    type.getField("measureEffects").setBoolean(null,true);type.getField("vetoEffects").setBoolean(null,req.get("veto").getAsBoolean());
                    if(!(mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen))
                        mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
                }
                if(elapsed<10)return false;
                for(String k:List.of("effectPre","effectDraws","effectX","effectWidth"))out.addProperty(k,type.getField(k).getInt(null));
                type.getField("measureEffects").setBoolean(null,false);
                if(mc.gui.screen()!=null)mc.gui.screen().onClose();
                if(mc.player.containerMenu!=mc.player.inventoryMenu)throw new AssertionError("Inventory did not close normally");return true;
            }
            if(action.equals("qaLayers43")){
                if(first)type.getMethod("start").invoke(null);if(elapsed<10)return false;
                out.addProperty("order",type.getMethod("finish").invoke(null).toString());return true;
            }
            if(action.equals("qaScreen43")){
                var check=Class.forName("qa.unity43.ScreenChecks",true,mc.getClass().getClassLoader());
                // The probe needs real rendered frames while its special screen is current.
                if(first)check.getMethod("start").invoke(null);if(elapsed<7)return false;
                out.addProperty("checked",check.getMethod("finish").invoke(null).toString());return true;
            }
            throw new IllegalArgumentException(action);
        }catch(Throwable e){if(e instanceof Error err)throw err;throw new IllegalStateException(action,e);}
    }
}
