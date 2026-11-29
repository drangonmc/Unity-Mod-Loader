package net.fabricmc.fabric.api.client.keymapping.v1;
import net.minecraft.client.KeyMapping;
import com.mojang.blaze3d.platform.InputConstants;
public final class KeyMappingHelper {
    public static KeyMapping registerKeyMapping(KeyMapping mapping){return mc.unity.client.Keys.registerKeyMapping(mapping);}
    public static InputConstants.Key getBoundKeyOf(KeyMapping mapping){return mc.unity.client.Keys.getBoundKeyOf(mapping);}
}
