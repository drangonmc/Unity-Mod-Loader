/* Copyright NeoForged and contributors. SPDX-License-Identifier: LGPL-2.1-only */
package net.neoforged.neoforge.client.event;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelManager;
import java.util.Collections;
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
    public static class BakingCompleted extends ModelEvent implements IModBusEvent {
        private final ModelManager modelManager;
        private final ModelBakery.BakingResult bakingResult;
        private final ModelBakery modelBakery;

        
        public BakingCompleted(ModelManager modelManager, ModelBakery.BakingResult bakingResult, ModelBakery modelBakery) {
            this.modelManager = modelManager;
            this.bakingResult = new ModelBakery.BakingResult(
                    bakingResult.missingModels(),
                    Collections.unmodifiableMap(bakingResult.blockStateModels()),
                    Collections.unmodifiableMap(bakingResult.itemStackModels()),
                    Collections.unmodifiableMap(bakingResult.itemProperties()));
            this.modelBakery = modelBakery;
        }

        /**
         * @return the model manager
         */
        public ModelManager getModelManager() {
            return modelManager;
        }

        /**
         * @return The result of the model baking
         */
        public ModelBakery.BakingResult getBakingResult() {
            return bakingResult;
        }

        /**
         * @return the model loader
         */
        public ModelBakery getModelBakery() {
            return modelBakery;
        }
    }
}
