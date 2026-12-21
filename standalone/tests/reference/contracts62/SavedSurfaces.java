import com.google.gson.*;
import java.nio.file.*;

final class SavedSurfaces {
    public static void main(String[] args) throws Exception {
        SavedHarvest.main(args);
        Path file = Path.of(args[1]);
        var data = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        var cells = data.getAsJsonObject("blocks");
        for (int x : new int[]{9,29})
            cells.addProperty(x+",220,10", SavedWorld.block(Path.of(args[0]),x,220,10));
        Files.writeString(file,data.toString());
    }
}
