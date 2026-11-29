package mc.unity.client;
import java.util.*;
import java.util.function.Consumer;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.extensions.IKeyMappingExtension;
import net.neoforged.neoforge.client.settings.*;

public final class KeyBindings {
    private static final ThreadLocal<Integer> input = new ThreadLocal<>();
    private static IKeyMappingExtension ext(KeyMapping k){return (IKeyMappingExtension)(Object)k;}
    private static boolean active(KeyMapping mapping,int mods){
        var e=ext(mapping);var ctx=e.getKeyConflictContext();var modifier=e.getKeyModifier();
        if(!ctx.isActive())return false;
        if(mods<0)return modifier.isActive(ctx);
        return switch(modifier){
            case SHIFT -> (mods&1)!=0; case CONTROL -> (mods&2)!=0; case ALT -> (mods&4)!=0;
            case CONTROL_OR_COMMAND -> (mods&(net.minecraft.util.Util.getPlatform()==net.minecraft.util.Util.OS.OSX?8:2))!=0;
            case NONE -> ctx.conflicts(KeyConflictContext.IN_GAME) || (mods&15)==0;
        };
    }
    public static boolean match(boolean original,KeyMapping k,int mods){return original && active(k,mods);}
    public static boolean same(KeyMapping first,KeyMapping second){
        var a=ext(first);var b=ext(second);var ac=a.getKeyConflictContext();var bc=b.getKeyConflictContext();
        if(!ac.conflicts(bc) && !bc.conflicts(ac))return false;
        var am=a.getKeyModifier();var bm=b.getKeyModifier();
        if(am.matches(b.getKey()) || bm.matches(a.getKey()))return true;
        return a.getKey().equals(b.getKey()) && (am==bm || (ac.conflicts(KeyConflictContext.IN_GAME) && (am==KeyModifier.NONE || bm==KeyModifier.NONE)));
    }
    public static void apply(Map<InputConstants.Key,List<KeyMapping>> map,InputConstants.Key key,Consumer<KeyMapping> action,boolean release){
        var list=map.get(key);if(list==null)return;
        if(release){list.forEach(action);return;}
        var flags=input.get();int mods=flags==null?-1:flags;
        boolean modified=false;
        for(var mapping:list)if(ext(mapping).getKeyModifier()!=KeyModifier.NONE && active(mapping,mods)){action.accept(mapping);modified=true;}
        if(!modified)for(var mapping:list)if(ext(mapping).getKeyModifier()==KeyModifier.NONE && active(mapping,mods))action.accept(mapping);
    }
    public static void click(InputConstants.Key key,int flags){
        var prev=input.get();input.set(flags);
        try{KeyMapping.click(key);}finally{if(prev==null)input.remove();else input.set(prev);}
    }
    public static void set(InputConstants.Key key,boolean down,int flags){
        var prev=input.get();input.set(flags);
        try{KeyMapping.set(key,down);}finally{if(prev==null)input.remove();else input.set(prev);}
    }
    public static Component label(Component original,KeyMapping k){
        var modifier=ext(k).getKeyModifier();
        if(modifier==KeyModifier.NONE)return original;
        boolean command=modifier==KeyModifier.CONTROL_OR_COMMAND && net.minecraft.util.Util.getPlatform()==net.minecraft.util.Util.OS.OSX;
        String suffix=command?"control.mac":modifier==KeyModifier.CONTROL_OR_COMMAND?"control":modifier.name().toLowerCase(Locale.ROOT);
        String fallback=switch(suffix){case "control.mac"->"CMD";case "control"->"CTRL";default->suffix.toUpperCase(Locale.ROOT);};
        return Component.translatableWithFallback("neoforge.controlsgui."+suffix,fallback+" + %s",original);
    }
    public static String save(KeyMapping k){var modifier=ext(k).getKeyModifier();return k.saveString()+(modifier==KeyModifier.NONE?"":":"+modifier.name());}
    public static void restore(KeyMapping mapping,String saved){
        int colon=saved.lastIndexOf(':');var suffix=colon<0?"":saved.substring(colon+1);
        var modifier=KeyModifier.valueFromString(suffix);
        var key=InputConstants.getKey(colon<0?saved:saved.substring(0,colon));
        ext(mapping).setKeyModifierAndCode(modifier,key);
    }
    public static void changeIndex(Map<InputConstants.Key,List<KeyMapping>> map,KeyMapping mapping,InputConstants.Key from,InputConstants.Key to){
        if(from.equals(to))return;
        var old=map.get(from);
        if(old!=null){old.remove(mapping);if(old.isEmpty())map.remove(from);}
        var dest=map.computeIfAbsent(to,k->new ArrayList<>());
        if(!dest.contains(mapping))dest.add(mapping);
    }
}
