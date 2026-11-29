package mc.unity.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import net.minecraft.client.gui.*;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import mc.unity.client.NeoHud;
import static net.neoforged.neoforge.client.gui.VanillaGuiLayers.*;

@Mixin(Hud.class)
abstract class HudHealth {
    @WrapOperation(method="extractPlayerHealth",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/Hud;extractArmor(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/entity/player/Player;IIII)V"))
    private void unityextractArmor(GuiGraphicsExtractor g, Player p, int v0, int v1, int v2, int v3,Operation<Void> draw){
        if(!NeoHud.hasHealth(ARMOR_LEVEL))draw.call(g, p, v0, v1, v2, v3);
        else NeoHud.health(ARMOR_LEVEL,g,()->draw.call(g, p, v0, v1, v2, v3));
    }
    @WrapOperation(method="extractPlayerHealth",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/Hud;extractHearts(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/entity/player/Player;IIIIFIIIZ)V"))
    private void unityextractHearts(Hud hud, GuiGraphicsExtractor g, Player p, int v0, int v1, int v2, int v3, float v4, int v5, int v6, int v7, boolean v8,Operation<Void> draw){
        if(!NeoHud.hasHealth(PLAYER_HEALTH))draw.call(hud, g, p, v0, v1, v2, v3, v4, v5, v6, v7, v8);
        else NeoHud.health(PLAYER_HEALTH,g,()->draw.call(hud, g, p, v0, v1, v2, v3, v4, v5, v6, v7, v8));
    }
    @WrapOperation(method="extractPlayerHealth",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/Hud;extractFood(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/entity/player/Player;II)V"))
    private void unityextractFood(Hud hud, GuiGraphicsExtractor g, Player p, int v0, int v1,Operation<Void> draw){
        if(!NeoHud.hasHealth(FOOD_LEVEL))draw.call(hud, g, p, v0, v1);
        else NeoHud.health(FOOD_LEVEL,g,()->draw.call(hud, g, p, v0, v1));
    }
    @WrapOperation(method="extractPlayerHealth",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/Hud;extractAirBubbles(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/entity/player/Player;III)V"))
    private void unityextractAirBubbles(Hud hud, GuiGraphicsExtractor g, Player p, int v0, int v1, int v2,Operation<Void> draw){
        if(!NeoHud.hasHealth(AIR_LEVEL))draw.call(hud, g, p, v0, v1, v2);
        else NeoHud.health(AIR_LEVEL,g,()->draw.call(hud, g, p, v0, v1, v2));
    }
}
