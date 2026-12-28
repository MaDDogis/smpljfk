package pl.eventsmp;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** /sklep i /fundusz */
public class EconCommands implements CommandExecutor {

    private final EventSmpPlugin plugin;

    public EconCommands(EventSmpPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (!(s instanceof Player p)) {
            plugin.send(s, "<red>Tylko dla graczy.");
            return true;
        }
        if (c.getName().equalsIgnoreCase("sklep")) plugin.shop().open(p);
        else plugin.fund().open(p);
        return true;
    }
}
