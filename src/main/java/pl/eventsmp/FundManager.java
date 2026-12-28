package pl.eventsmp;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.util.*;

/** Wspólny fundusz: gracze wpłacają diamenty, a granica świata rośnie. */
public class FundManager {

    private final EventSmpPlugin plugin;
    private final YamlFile file;
    private int total;
    private int stage;
    private final Map<UUID, Integer> donors = new HashMap<>();
    private final Map<UUID, String> names = new HashMap<>();

    public FundManager(EventSmpPlugin plugin) {
        this.plugin = plugin;
        this.file = new YamlFile(plugin, "fund.yml");
        YamlConfiguration y = file.get();
        total = y.getInt("total", 0);
        stage = y.getInt("stage", 0);
        ConfigurationSection ds = y.getConfigurationSection("donors");
        if (ds != null) {
            for (String u : ds.getKeys(false)) {
                try {
                    UUID id = UUID.fromString(u);
                    donors.put(id, ds.getInt(u + ".amount"));
                    names.put(id, ds.getString(u + ".name", "?"));
                } catch (Exception ignored) {
                }
            }
        }
    }

    public void save() {
        YamlConfiguration y = file.get();
        y.set("total", total);
        y.set("stage", stage);
        y.set("donors", null);
        for (Map.Entry<UUID, Integer> en : donors.entrySet()) {
            y.set("donors." + en.getKey() + ".amount", en.getValue());
            y.set("donors." + en.getKey() + ".name", names.getOrDefault(en.getKey(), "?"));
        }
        file.save();
    }

    public boolean enabled() { return plugin.getConfig().getBoolean("fund.enabled", true); }
    public int cost() { return Math.max(1, plugin.getConfig().getInt("fund.cost", 256)); }
    public int blocks() { return Math.max(1, plugin.getConfig().getInt("fund.blocks", 50)); }
    public int seconds() { return Math.max(0, plugin.getConfig().getInt("fund.seconds", 300)); }
    public int total() { return total; }
    public int stage() { return stage; }

    public void reset() {
        total = 0;
        save();
    }

    public List<Map.Entry<UUID, Integer>> top(int n) {
        List<Map.Entry<UUID, Integer>> l = new ArrayList<>(donors.entrySet());
        l.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        return l.size() > n ? new ArrayList<>(l.subList(0, n)) : l;
    }

    public String name(UUID u) { return names.getOrDefault(u, "?"); }

    public void donate(Player p, int amount) {
        if (!enabled()) {
            plugin.send(p, "<red>Fundusz granicy jest wyłączony.");
            return;
        }
        Material cur = plugin.bounty().currency();
        amount = Math.min(amount, plugin.bounty().count(p, cur));
        if (amount <= 0) {
            plugin.send(p, "<red>Nie masz <white>" + cur.name() + "<red> do wpłaty.");
            return;
        }
        plugin.bounty().take(p, cur, amount);
        total += amount;
        donors.merge(p.getUniqueId(), amount, Integer::sum);
        names.put(p.getUniqueId(), p.getName());
        plugin.stats().add(p, "donated", amount);
        plugin.send(p, "<green>Wpłacono <white>" + amount + " " + cur.name() + "<green> do funduszu granicy.");

        int steps = 0;
        while (total >= cost()) {
            total -= cost();
            steps++;
        }
        if (steps > 0) {
            stage += steps;
            plugin.broadcast("<gold>⛏ Fundusz granicy jest pełny! Dzięki wpłatom graczy granica świata rośnie o <white>"
                    + (blocks() * steps) + "<gold> bloków.");
            plugin.border().expand((double) blocks() * steps, seconds());
        }
        plugin.logs().log("border", p.getName() + " wpłacił " + amount + " do funduszu granicy (stan " + total + "/" + cost() + ")");
        save();
    }

    public void open(Player p) {
        if (!enabled()) {
            plugin.send(p, "<red>Fundusz granicy jest wyłączony.");
            return;
        }
        new FundGui(plugin, p).open();
    }
}
