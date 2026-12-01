package mc.unity.adapter.common;
import java.util.*;
import net.minecraft.world.item.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;

public final class DyeTags {
    private static final Map<DyeColor,TagKey<Item>> DYES=tags("dyes/"),DYED=tags("dyed/");
    private static Map<DyeColor,TagKey<Item>> tags(String prefix){
        var result=new EnumMap<DyeColor,TagKey<Item>>(DyeColor.class);
        for(var color:DyeColor.values())result.put(color,TagKey.create(Registries.ITEM,Identifier.fromNamespaceAndPath("c",prefix+color.getSerializedName())));
        return result;
    }
    public static TagKey<Item> getTag(DyeColor color){return DYES.get(color);}
    public static TagKey<Item> getDyedTag(DyeColor color){return DYED.get(color);}
}
