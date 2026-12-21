package qa.review62;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
public final class DeathObserver implements ModInitializer {
    public void onInitialize() {
        ServerLivingEntityEvents.AFTER_DEATH.register((entity,source) -> {
            if (entity.entityTags().contains("review-death")) System.out.println("REVIEW_DEATH_NOTIFICATION");
        });
    }
}
