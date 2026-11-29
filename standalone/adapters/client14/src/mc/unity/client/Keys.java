package mc.unity.client;
import java.util.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
public final class Keys {
    private static final java.lang.invoke.VarHandle BINDING;
    static{try{BINDING=java.lang.invoke.MethodHandles.privateLookupIn(KeyMapping.class,java.lang.invoke.MethodHandles.lookup()).findVarHandle(KeyMapping.class,"key",InputConstants.Key.class);}
        catch(ReflectiveOperationException e){throw new ExceptionInInitializerError(e);}}

    private static Options options;
    private static final List<KeyMapping> pending=new ArrayList<>();
    public static synchronized KeyMapping registerKeyMapping(KeyMapping mapping){
        Objects.requireNonNull(mapping);
        if(options==null)pending.add(mapping);
        else new RegisterKeyMappingsEvent(options).register(mapping);
        return mapping;
    }
    public static InputConstants.Key getBoundKeyOf(KeyMapping mapping){return (InputConstants.Key)BINDING.get(mapping);}
    public static synchronized void applyTo(Options current){
        options=current;
        var event=new RegisterKeyMappingsEvent(current);
        pending.forEach(event::register);pending.clear();
    }
    public static synchronized void clear(){options=null;pending.clear();}
}
