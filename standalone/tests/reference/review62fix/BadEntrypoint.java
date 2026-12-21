package qa.review62;
public final class BadEntrypoint implements net.fabricmc.api.ModInitializer {
    public void onInitialize() {throw new IllegalStateException("Intentional fixture initialization failure");}
}
