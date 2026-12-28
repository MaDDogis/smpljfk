package pl.eventsmp;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class QuestCommand implements CommandExecutor {

    private final EventSmpPlugin plugin;

    public QuestCommand(EventSmpPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (!(s instanceof Player p)) {
            plugin.send(s, "<red>Tylko dla graczy.");
            return true;
        }
        QuestGuis.journal(plugin, p).open();
        return true;
    }
}
