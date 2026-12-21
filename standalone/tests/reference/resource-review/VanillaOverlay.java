package qa.resources.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(net.minecraft.client.renderer.ScreenEffectRenderer.class)
abstract class VanillaOverlay {
    private static boolean seenWater, seenTexture;
    @Inject(method="submitWater",at=@At("HEAD"),require=1)
    private static void water(net.minecraft.client.Minecraft mc,com.mojang.blaze3d.vertex.PoseStack pose,net.minecraft.client.renderer.SubmitNodeCollector collector,CallbackInfo ci){
        if(!seenWater){seenWater=true;System.out.println("RESOURCE VANILLA underwater");}
    }
    @Inject(method="renderFluid",at=@At("HEAD"),require=1)
    private static void texture(net.minecraft.client.Minecraft mc,com.mojang.blaze3d.vertex.PoseStack pose,net.minecraft.client.renderer.SubmitNodeCollector collector,net.minecraft.resources.Identifier texture,CallbackInfo ci){
        if(!seenTexture){seenTexture=true;System.out.println("RESOURCE FORGE rendered "+texture);}
    }
}
