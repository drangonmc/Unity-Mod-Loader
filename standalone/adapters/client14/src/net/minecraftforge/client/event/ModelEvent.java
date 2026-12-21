package net.minecraftforge.client.event;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraftforge.eventbus.api.bus.EventBus;
import net.minecraftforge.eventbus.api.event.RecordEvent;
public interface ModelEvent {
    record ModifyBakingResult(ModelBakery getModelBakery, ModelBakery.BakingResult getResults)
            implements RecordEvent, ModelEvent {
        public static final EventBus<ModifyBakingResult> BUS = EventBus.create(ModifyBakingResult.class);
    }
    record BakingCompleted(ModelManager getModelManager, ModelBakery getModelBakery)
            implements RecordEvent, ModelEvent {
        public static final EventBus<BakingCompleted> BUS = EventBus.create(BakingCompleted.class);

        
        public BakingCompleted {}
    }
}
