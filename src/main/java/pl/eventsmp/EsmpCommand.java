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
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

public class EsmpCommand implements CommandExecutor, TabCompleter {

    private final EventSmpPlugin plugin;

    public EsmpCommand(EventSmpPlugin plugin) {
        this.plugin = plugin;
    }

    private boolean admin(CommandSender s) {
        if (!s.hasPermission("eventsmp.admin")) {
            plugin.send(s, "<red>Brak uprawnień.");
            return false;
        }
        return true;
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (a.length == 0) {
            help(s);
            return true;
        }
        switch (a[0].toLowerCase()) {
            case "admin", "panel" -> {
                if (!admin(s)) return true;
                if (!(s instanceof Player p)) { plugin.send(s, "<red>Tylko dla graczy."); return true; }
                Menus.main(plugin, p).open();
            }
            case "top" -> {
                if (!(s instanceof Player p)) { plugin.send(s, "<red>Tylko dla graczy."); return true; }
                new RankingGui(plugin, p, a.length > 1 ? a[1].toLowerCase() : "mined").open();
            }
            case "stats" -> stats(s, a);
            case "grave", "groby" -> grave(s);
            case "season" -> { if (admin(s)) season(s, a); }
            case "border" -> { if (admin(s)) border(s, a); }
            case "boss" -> { if (admin(s)) boss(s, a); }
            case "airdrop" -> { if (admin(s)) airdrop(s, a); }
            case "compass" -> { if (admin(s)) giveItem(s, a, true); }
            case "board" -> { if (admin(s)) giveItem(s, a, false); }
            case "pack" -> { if (admin(s)) pack(s, a); }
            case "newyear", "nowyrok" -> { if (admin(s)) newyear(s, a); }
            case "event", "eventy" -> { if (admin(s)) event(s, a); }
            case "hook" -> hook(s, a);
            case "reload" -> {
                if (!admin(s)) return true;
                plugin.reload();
                plugin.send(s, "<green>Przeładowano.");
            }
            default -> help(s);
        }
        return true;
    }

    private void help(CommandSender s) {
        plugin.send(s, "<gold>Komendy EventSMP:");
        String[] lines = {
                "/esmp top [kategoria] <dark_gray>- ranking",
                "/esmp stats [gracz] <dark_gray>- statystyki",
                "/esmp grave <dark_gray>- Twoje aktywne groby",
                "/bounty set <gracz> <kwota> <dark_gray>- zlecenie na głowę",
                "/bounty list <dark_gray>- lista zleceń"};
        for (String l : lines) s.sendMessage(EventSmpPlugin.MM.deserialize("<yellow>" + l));
        if (s.hasPermission("eventsmp.admin")) {
            String[] adm = {
                    "/esmp admin <dark_gray>- PANEL ADMINA (wszystko w grze)",
                    "/esmp event start <id>|stop|list <dark_gray>- eventy cykliczne",
                    "/esmp season start <nazwa>|end|info",
                    "/esmp border set|expand <ilość> [sekundy] | center | info",
                    "/esmp boss spawn <id> | list | killall",
                    "/esmp airdrop now | here",
                    "/esmp compass [gracz] | /esmp board [gracz]",
                    "/esmp pack zima <dark_gray>- paczka: Zimowa Wioska (NPC + questy)",
                    "/esmp newyear test|countdown|fireworks",
                    "/esmp reload"};
            for (String l : adm) s.sendMessage(EventSmpPlugin.MM.deserialize("<red>" + l));
        }
    }

    private void stats(CommandSender s, String[] a) {
        UUID u;
        String name;
        if (a.length > 1) {
            OfflinePlayer op = Bukkit.getPlayerExact(a[1]);
            if (op == null) op = Bukkit.getOfflinePlayerIfCached(a[1]);
            if (op == null) { plugin.send(s, "<red>Nie znam takiego gracza."); return; }
            u = op.getUniqueId();
            name = op.getName() != null ? op.getName() : a[1];
        } else if (s instanceof Player p) {
            u = p.getUniqueId();
            name = p.getName();
        } else {
            plugin.send(s, "<red>Podaj gracza.");
            return;
        }
        plugin.send(s, "<gold>Statystyki <white>" + name + "<gold> (sezon: " + (plugin.stats().seasonActive() ? plugin.stats().season() : "brak") + "):");
        for (Map.Entry<String, String> en : StatsManager.LABELS.entrySet())
            s.sendMessage(EventSmpPlugin.MM.deserialize("<gray> " + en.getValue() + ": <white>" + plugin.stats().get(u, en.getKey())));
    }

    private void grave(CommandSender s) {
        if (!(s instanceof Player p)) { plugin.send(s, "<red>Tylko dla graczy."); return; }
        List<GraveManager.Grave> list = plugin.graves().of(p.getUniqueId());
        if (list.isEmpty()) { plugin.send(p, "<gray>Nie masz aktywnych grobów."); return; }
        long life = plugin.getConfig().getLong("graves.lifetime-seconds", 1800) * 1000L;
        for (GraveManager.Grave g : list) {
            String left = life > 0 ? " <gray>(zniknie za <white>" + Util.dur((g.created + life - System.currentTimeMillis()) / 1000) + "<gray>)" : "";
            plugin.send(p, "<gray>Grób: <white>" + g.x + ", " + g.y + ", " + g.z + " <gray>(" + g.world + ")" + left);
        }
    }

    private void season(CommandSender s, String[] a) {
        if (a.length < 2) { help(s); return; }
        switch (a[1].toLowerCase()) {
            case "start" -> {
                if (a.length < 3) { plugin.send(s, "<red>Podaj nazwę sezonu."); return; }
                String name = String.join(" ", java.util.Arrays.copyOfRange(a, 2, a.length));
                if (plugin.stats().startSeason(name)) plugin.broadcast("<gold>Rozpoczął się sezon: <white>" + name + "<gold>!");
                else plugin.send(s, "<red>Sezon już trwa – zakończ go najpierw.");
            }
            case "end" -> {
                if (!plugin.stats().seasonActive()) { plugin.send(s, "<red>Żaden sezon nie trwa."); return; }
                plugin.stats().endSeason();
            }
            case "info" -> {
                plugin.send(s, "<gray>Sezon: <white>" + (plugin.stats().seasonActive() ? plugin.stats().season() : "brak"));
                for (String l : plugin.stats().summary()) plugin.send(s, l);
            }
            default -> help(s);
        }
    }

    private void border(CommandSender s, String[] a) {
        if (a.length < 2) { help(s); return; }
        try {
            switch (a[1].toLowerCase()) {
                case "set" -> plugin.border().setSize(Double.parseDouble(a[2]), a.length > 3 ? Long.parseLong(a[3]) : 0);
                case "expand" -> plugin.border().expand(Double.parseDouble(a[2]),
                        a.length > 3 ? Long.parseLong(a[3]) : plugin.getConfig().getLong("border.seconds", 0));
                case "center" -> {
                    if (!(s instanceof Player p)) { plugin.send(s, "<red>Tylko dla graczy."); return; }
                    plugin.border().setCenter(p.getLocation());
                    plugin.send(s, "<green>Ustawiono środek granicy.");
                }
                case "info" -> plugin.send(s, "<gray>Rozmiar granicy: <white>" + Util.num(plugin.border().size()));
                default -> help(s);
            }
        } catch (ArrayIndexOutOfBoundsException | NumberFormatException ex) {
            plugin.send(s, "<red>Podaj poprawną liczbę.");
        }
    }

    private void boss(CommandSender s, String[] a) {
        if (a.length < 2) { help(s); return; }
        switch (a[1].toLowerCase()) {
            case "list" -> {
                for (BossManager.BossDef d : plugin.bosses().all())
                    plugin.send(s, "<gray>" + d.id + " – " + d.name);
            }
            case "killall" -> {
                plugin.bosses().killAll();
                plugin.send(s, "<green>Usunięto aktywnych bossów.");
            }
            case "spawn" -> {
                if (!(s instanceof Player p)) { plugin.send(s, "<red>Tylko dla graczy."); return; }
                BossManager.BossDef d = a.length > 2 ? plugin.bosses().get(a[2]) : null;
                if (d == null) { plugin.send(s, "<red>Nie ma takiego bossa."); return; }
                if (plugin.bosses().spawn(d, p.getLocation(), null) == null) plugin.send(s, "<red>Nie udało się przywołać.");
            }
            default -> help(s);
        }
    }

    private void airdrop(CommandSender s, String[] a) {
        if (a.length < 2) { help(s); return; }
        switch (a[1].toLowerCase()) {
            case "now" -> {
                if (plugin.airdrops().schedule(null)) plugin.send(s, "<green>Airdrop zapowiedziany.");
                else plugin.send(s, "<red>Nie udało się (trwa inny albo brak miejsca).");
            }
            case "here" -> {
                if (!(s instanceof Player p)) { plugin.send(s, "<red>Tylko dla graczy."); return; }
                org.bukkit.Location l = p.getLocation().add(p.getLocation().getDirection().setY(0).normalize().multiply(2));
                l.setY(p.getLocation().getBlockY());
                plugin.airdrops().spawn(l, plugin.getConfig().getString("airdrops.loot-table", "airdrop"), null);
            }
            default -> help(s);
        }
    }

    private void pack(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) { plugin.send(s, "<red>Tylko dla graczy."); return; }
        if (a.length < 2 || !a[1].equalsIgnoreCase("zima")) {
            plugin.send(s, "<gray>Dostępna paczka: <white>zima <gray>(Zimowa Wioska). Użycie: /esmp pack zima [reset]");
            return;
        }
        plugin.send(p, StarterPack.installWinter(plugin, p, a.length > 2 && a[2].equalsIgnoreCase("reset")));
    }

    private void newyear(CommandSender s, String[] a) {
        String sub = a.length > 1 ? a[1].toLowerCase() : "";
        switch (sub) {
            case "test" -> plugin.newYear().celebrate(java.time.Year.now().getValue() + 1);
            case "countdown" -> plugin.newYear().testCountdown();
            case "fireworks" -> {
                if (!(s instanceof Player p)) { plugin.send(s, "<red>Tylko dla graczy."); return; }
                plugin.newYear().show(p, 10);
            }
            default -> plugin.send(s, "<gray>Użycie: /esmp newyear test | countdown | fireworks");
        }
    }

    private void event(CommandSender s, String[] a) {
        SmpEvents ev = plugin.events();
        if (a.length < 2) {
            plugin.send(s, "<gray>Aktywny: <white>" + (ev.active() != null ? ev.active().label : ev.pendingKind() != null ? "zapowiedź: " + ev.pendingKind().label : "brak"));
            plugin.send(s, "<yellow>/esmp event start <id> | stop | list");
            return;
        }
        switch (a[1].toLowerCase()) {
            case "list" -> {
                for (SmpEvents.Kind k : SmpEvents.Kind.values())
                    s.sendMessage(EventSmpPlugin.MM.deserialize("<gray> " + k.key + " <dark_gray>- <white>" + k.label));
            }
            case "stop" -> {
                ev.stop(false);
                plugin.send(s, "<green>Zatrzymano.");
            }
            case "start" -> {
                SmpEvents.Kind k = a.length > 2 ? SmpEvents.Kind.of(a[2]) : null;
                if (k == null) { plugin.send(s, "<red>Podaj id eventu (/esmp event list)."); return; }
                if (!ev.announce(k, true)) plugin.send(s, "<red>Inny event już trwa albo jest zapowiedziany.");
                else plugin.send(s, "<green>Zapowiedziano: " + k.label);
            }
            default -> plugin.send(s, "<yellow>/esmp event start <id> | stop | list");
        }
    }

    private void giveItem(CommandSender s, String[] a, boolean compass) {
        Player t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : (s instanceof Player p ? p : null);
        if (t == null) { plugin.send(s, "<red>Podaj gracza online."); return; }
        Util.give(t, compass ? plugin.bounty().trackerItem() : plugin.bounty().boardItem());
        plugin.send(s, "<green>Dano " + (compass ? "Kompas Tropiciela" : "Tablicę Zleceń") + " graczowi " + t.getName() + ".");
    }

    /** Hook dla innych pluginów: /esmp hook craft <gracz> <id> [łącznie] (konsola lub admin). */
    private void hook(CommandSender s, String[] a) {
        if (!s.hasPermission("eventsmp.admin") && !(s instanceof org.bukkit.command.ConsoleCommandSender)) return;
        if (a.length < 4 || !a[1].equalsIgnoreCase("craft")) return;
        Player online = Bukkit.getPlayerExact(a[2]);
        if (online != null) plugin.stats().add(online, "crafts", 1);
        plugin.logs().log("craft", a[2] + " wytworzył eventówkę " + a[3] + (a.length > 4 ? " (łącznie wytworzono: " + a[4] + ")" : ""));
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        List<String> out = new ArrayList<>();
        boolean adm = s.hasPermission("eventsmp.admin");
        if (a.length == 1) {
            out.addAll(List.of("top", "stats", "grave"));
            if (adm) out.addAll(List.of("admin", "season", "border", "boss", "airdrop", "compass", "board", "pack", "newyear", "event", "reload"));
        } else if (a.length == 2) {
            switch (a[0].toLowerCase()) {
                case "top" -> out.addAll(StatsManager.LABELS.keySet());
                case "season" -> out.addAll(List.of("start", "end", "info"));
                case "border" -> out.addAll(List.of("set", "expand", "center", "info"));
                case "boss" -> out.addAll(List.of("spawn", "list", "killall"));
                case "airdrop" -> out.addAll(List.of("now", "here"));
                case "pack" -> out.add("zima");
                case "event", "eventy" -> out.addAll(List.of("start", "stop", "list"));
                case "newyear" -> out.addAll(List.of("test", "countdown", "fireworks"));
                case "stats", "compass", "board" -> Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
                default -> { }
            }
        } else if (a.length == 3 && a[0].equalsIgnoreCase("event") && a[1].equalsIgnoreCase("start")) {
            for (SmpEvents.Kind k : SmpEvents.Kind.values()) out.add(k.key);
        } else if (a.length == 3 && a[0].equalsIgnoreCase("boss") && a[1].equalsIgnoreCase("spawn")) {
            plugin.bosses().all().forEach(d -> out.add(d.id));
        }
        String last = a[a.length - 1].toLowerCase();
        return out.stream().filter(x -> x.toLowerCase().startsWith(last)).collect(Collectors.toList());
    }
}
