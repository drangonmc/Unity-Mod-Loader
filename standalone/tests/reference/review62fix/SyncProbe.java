package qa.review62;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.event.*;
import net.minecraftforge.event.server.ServerStartedEvent;

@Mod("syncprobe")
public final class SyncProbe {
    private boolean synchronizedAll, reloaded;
    public SyncProbe(FMLJavaModLoadingContext context) {
        OnDatapackSyncEvent.BUS.addListener(event -> {
            if (event.getPlayer() == null) {
                if (!event.getPlayers().equals(event.getPlayerList().getPlayers())) throw new AssertionError("players");
                synchronizedAll=true;
            }
        });
        ServerStartedEvent.BUS.addListener(event -> {
            var server = event.getServer();
            server.reloadResources(server.getPackRepository().getSelectedIds())
                .thenRunAsync(()->reloaded=true,server);
        });
        TickEvent.ServerTickEvent.Post.BUS.addListener(e->{
            if (reloaded && synchronizedAll) {
                reloaded=false;
                System.out.println("FORGESYNC62 reload=true player=null");
            }
        });
    }
}
