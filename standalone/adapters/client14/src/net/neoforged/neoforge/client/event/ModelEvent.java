package net.neoforged.neoforge.client.event;
import net.minecraft.client.resources.model.ModelBakery;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
public abstract class ModelEvent extends Event {
    public static final class ModifyBakingResult extends ModelEvent implements IModBusEvent {
        private final ModelBakery.BakingResult result;
        private final ModelBakery bakery;
        private final java.util.function.Function<net.minecraft.resources.Identifier,net.minecraft.client.renderer.texture.TextureAtlasSprite> textures;
        public java.util.function.Function<net.minecraft.resources.Identifier,net.minecraft.client.renderer.texture.TextureAtlasSprite> getTextureGetter(){return textures;}
        public ModifyBakingResult(ModelBakery.BakingResult result,java.util.function.Function<net.minecraft.resources.Identifier,net.minecraft.client.renderer.texture.TextureAtlasSprite> textures,ModelBakery bakery){this.textures=textures;this.result=result;this.bakery=bakery;}
        public ModelBakery.BakingResult getBakingResult(){return result;}
        public ModelBakery getModelBakery(){return bakery;}
    }
}
