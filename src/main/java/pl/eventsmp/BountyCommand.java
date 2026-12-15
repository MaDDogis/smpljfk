package pl.eventsmp;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class BountyCommand implements CommandExecutor, TabCompleter {

    private final EventSmpPlugin plugin;

    public BountyCommand(EventSmpPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (!(s instanceof Player p)) {
            plugin.send(s, "<red>Tylko dla graczy.");
            return true;
        }
        if (a.length == 0) {
            help(p);
            return true;
        }
        switch (a[0].toLowerCase()) {
            case "set", "dodaj" -> {
                if (a.length < 3) { help(p); return true; }
                int amount;
                try {
                    amount = Integer.parseInt(a[2]);
                } catch (NumberFormatException ex) {
                    plugin.send(p, "<red>Kwota musi być liczbą.");
                    return true;
                }
                String err = plugin.bounty().place(p, a[1], amount);
                if (err != null) plugin.send(p, err);
            }
            case "list", "lista" -> plugin.bounty().openBoard(p);
            case "info" -> {
                OfflinePlayer t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : p;
                if (t == null) t = Bukkit.getOfflinePlayerIfCached(a[1]);
                if (t == null) { plugin.send(p, "<red>Nie znam takiego gracza."); return true; }
                int total = plugin.bounty().total(t.getUniqueId());
                plugin.send(p, "<gray>Nagroda za <white>" + (t.getName() != null ? t.getName() : a[1]) + "<gray>: <gold>"
                        + total + " " + plugin.bounty().currency().name());
            }
            default -> help(p);
        }
        return true;
    }

    private void help(Player p) {
        plugin.send(p, "<gold>Zlecenia na głowy:");
        for (String l : new String[]{
                "/bounty set <gracz> <kwota> <dark_gray>- wystaw zlecenie (płacisz walutą z ekwipunku)",
                "/bounty list <dark_gray>- lista aktywnych zleceń",
                "/bounty info [gracz] <dark_gray>- łączna nagroda"})
            p.sendMessage(EventSmpPlugin.MM.deserialize("<yellow>" + l));
        p.sendMessage(EventSmpPlugin.MM.deserialize("<gray>Zabij cel, weź jego głowę i zanieś na Tablicę Zleceń."));
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) out.addAll(List.of("set", "list", "info"));
        else if (a.length == 2 && (a[0].equalsIgnoreCase("set") || a[0].equalsIgnoreCase("info")))
            Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
        String last = a[a.length - 1].toLowerCase();
        return out.stream().filter(x -> x.toLowerCase().startsWith(last)).collect(Collectors.toList());
    }
}
