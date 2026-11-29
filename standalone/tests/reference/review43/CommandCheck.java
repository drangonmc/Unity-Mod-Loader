package qa.unity42;
import org.bukkit.command.*;
import org.bukkit.plugin.java.JavaPlugin;
public final class CommandCheck extends JavaPlugin {
    public boolean onCommand(CommandSender source,Command command,String label,String[] args) {
        getLogger().info("U42 SERVER COMMAND "+command.getName()+" "+source.getName());
        return true;
    }
}
