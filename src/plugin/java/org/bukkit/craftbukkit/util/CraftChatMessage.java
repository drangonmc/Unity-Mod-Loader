package org.bukkit.craftbukkit.util;
import net.minecraft.network.chat.Component;
import mc.unity.plugins.StackMeta;
import java.util.Arrays;

public final class CraftChatMessage {
    private static final com.google.gson.Gson GSON = new com.google.gson.Gson();
    private CraftChatMessage() {}
    public static Component fromJSON(String value) throws com.google.gson.JsonParseException {
        var json = GSON.fromJson(value, com.google.gson.JsonElement.class);
        if (json == null) return null;
        var ops = org.bukkit.craftbukkit.CraftRegistry.getMinecraftRegistry()
            .createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
        return net.minecraft.network.chat.ComponentSerialization.CODEC.parse(ops, json)
            .getOrThrow(com.google.gson.JsonParseException::new);
    }
    public static String fromComponent(Component value) { return value==null?"":StackMeta.legacy(value); }
    public static Component fromStringOrNull(String value) { return value==null||value.isEmpty()?null:StackMeta.fromLegacy(value); }
    public static Component[] fromString(String value) { return fromString(value,false); }
    public static Component[] fromString(String value,boolean keepNewlines) {
        if(value==null)return new Component[]{Component.empty()};
        if(keepNewlines)return new Component[]{StackMeta.fromLegacy(value)};
        return Arrays.stream(value.split("\\n",-1)).map(StackMeta::fromLegacy).toArray(Component[]::new);
    }
}
