package mc.unity.plugins;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.Locale;
import org.bukkit.NamespacedKey;

record BukkitAttribute(NamespacedKey keyValue,net.minecraft.world.entity.ai.attributes.Attribute handle,int ordinal)
        implements org.bukkit.attribute.Attribute {
    private static final VarHandle SENTIMENT;
    static {
        var type=net.minecraft.world.entity.ai.attributes.Attribute.class;
        try {
            SENTIMENT=MethodHandles.privateLookupIn(type,MethodHandles.lookup()).unreflectVarHandle(type.getDeclaredField("sentiment"));
        } catch(ReflectiveOperationException error){throw new ExceptionInInitializerError(error);}
    }
    public NamespacedKey getKey(){return keyValue;}
    public String name(){return keyValue.getNamespace().equals("minecraft") ? keyValue.getKey().toUpperCase(Locale.ROOT) : keyValue.toString();}
    public int compareTo(org.bukkit.attribute.Attribute other){return Integer.compare(ordinal,other.ordinal());}
    public Sentiment getSentiment(){return Sentiment.valueOf(((Enum<?>)SENTIMENT.get(handle)).name());}
    public double getDefaultValue(){return handle.getDefaultValue();}
    public String getTranslationKey(){return handle.getDescriptionId();}
    public String translationKey(){return handle.getDescriptionId();}
}
