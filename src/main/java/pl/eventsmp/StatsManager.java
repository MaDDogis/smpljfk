package pl.eventsmp;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.time.LocalDate;
import java.util.*;

/** Statystyki graczy i sezony. */
public class StatsManager implements Listener {

    public static final Map<String, String> LABELS = new LinkedHashMap<>();

    static {
        LABELS.put("mined", "Wykopane bloki");
        LABELS.put("mobs", "Zabite moby");
        LABELS.put("pvp", "Zabici gracze");
        LABELS.put("deaths", "Śmierci");
        LABELS.put("playtime", "Czas gry (min)");
        LABELS.put("bosses", "Pokonani bossowie");
        LABELS.put("airdrops", "Otwarte airdropy");
        LABELS.put("bounties", "Odebrane zlecenia");
        LABELS.put("crafts", "Wytworzone eventówki");
        LABELS.put("quests", "Ukończone questy");
        LABELS.put("donated", "Wpłacone diamenty");
        LABELS.put("events", "Wygrane eventy");
    }

    private final EventSmpPlugin plugin;
    private final YamlFile file;
    private final Map<UUID, Map<String, Long>> data = new HashMap<>();
    private final Map<UUID, String> names = new HashMap<>();
    private String season = "";
    private long seasonStart = 0;

    public StatsManager(EventSmpPlugin plugin) {
        this.plugin = plugin;
        this.file = new YamlFile(plugin, "stats.yml");
        load();
    }

    private void load() {
        YamlConfiguration y = file.get();
        season = y.getString("season", "");
        seasonStart = y.getLong("started", 0);
        ConfigurationSection ps = y.getConfigurationSection("players");
        if (ps == null) return;
        for (String u : ps.getKeys(false)) {
            try {
                UUID id = UUID.fromString(u);
                ConfigurationSection s = ps.getConfigurationSection(u);
                Map<String, Long> m = new HashMap<>();
                for (String k : LABELS.keySet()) m.put(k, s.getLong(k, 0));
                data.put(id, m);
                names.put(id, s.getString("name", u));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public void save() {
        YamlConfiguration y = file.get();
        y.set("season", season);
        y.set("started", seasonStart);
        y.set("players", null);
        for (Map.Entry<UUID, Map<String, Long>> en : data.entrySet()) {
            String p = "players." + en.getKey() + ".";
            y.set(p + "name", names.getOrDefault(en.getKey(), "?"));
            for (Map.Entry<String, Long> st : en.getValue().entrySet()) y.set(p + st.getKey(), st.getValue());
        }
        file.save();
    }

    // ------------------------------------------------------------ API

    public void add(Player p, String key, long n) {
        add(p.getUniqueId(), p.getName(), key, n);
    }

    public void add(UUID u, String name, String key, long n) {
        data.computeIfAbsent(u, x -> new HashMap<>()).merge(key, n, Long::sum);
        if (name != null) names.put(u, name);
    }

    public long get(UUID u, String key) {
        Map<String, Long> m = data.get(u);
        return m == null ? 0 : m.getOrDefault(key, 0L);
    }

    public String name(UUID u) {
        return names.getOrDefault(u, "?");
    }

    public List<Map.Entry<UUID, Long>> top(String key, int limit) {
        List<Map.Entry<UUID, Long>> out = new ArrayList<>();
        for (UUID u : data.keySet()) {
            long v = get(u, key);
            if (v > 0) out.add(Map.entry(u, v));
        }
        out.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        return out.size() > limit ? new ArrayList<>(out.subList(0, limit)) : out;
    }

    public boolean seasonActive() { return !season.isEmpty(); }
    public String season() { return season; }
    public long seasonStart() { return seasonStart; }

    public boolean startSeason(String name) {
        if (seasonActive()) return false;
        season = name;
        seasonStart = System.currentTimeMillis();
        data.clear();
        save();
        plugin.logs().log("season", "Rozpoczęto sezon: " + name);
        return true;
    }

    public List<String> summary() {
        List<String> lines = new ArrayList<>();
        lines.add("<gold><bold>★ Podsumowanie sezonu: <white>" + (season.isEmpty() ? "(brak)" : season));
        for (Map.Entry<String, String> l : LABELS.entrySet()) {
            List<Map.Entry<UUID, Long>> top = top(l.getKey(), 3);
            if (top.isEmpty()) continue;
            StringBuilder sb = new StringBuilder("<yellow>" + l.getValue() + ": ");
            int i = 1;
            for (Map.Entry<UUID, Long> en : top) {
                sb.append("<white>").append(i++).append(". ").append(name(en.getKey()))
                        .append(" <gray>(").append(en.getValue()).append(") ");
            }
            lines.add(sb.toString());
        }
        return lines;
    }

    public void endSeason() {
        if (!seasonActive()) return;
        List<String> lines = summary();
        File dir = new File(plugin.getDataFolder(), "seasons");
        dir.mkdirs();
        save();
        try {
            file.get().save(new File(dir, season.replaceAll("[^a-zA-Z0-9_-]", "_") + "_" + LocalDate.now() + ".yml"));
        } catch (Exception ex) {
            plugin.getLogger().warning("Nie udało się zarchiwizować sezonu: " + ex.getMessage());
        }
        for (String l : lines) plugin.broadcast(l);
        plugin.logs().log("season", "Zakończono sezon: " + season);
        season = "";
        seasonStart = 0;
        data.clear();
        save();
    }

    public void tick(int t) {
        if (t % 60 == 0) {
            for (Player p : Bukkit.getOnlinePlayers()) add(p, "playtime", 1);
        }
    }

    // ------------------------------------------------------------ zdarzenia

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (e.getPlayer().getGameMode() == GameMode.CREATIVE) return;
        add(e.getPlayer(), "mined", 1);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerDeath(PlayerDeathEvent e) {
        Player v = e.getEntity();
        add(v, "deaths", 1);
        Player k = v.getKiller();
        if (k != null && !k.equals(v)) add(k, "pvp", 1);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onMobDeath(EntityDeathEvent e) {
        LivingEntity v = e.getEntity();
        if (v instanceof Player) return;
        Player k = v.getKiller();
        if (k == null) return;
        if (v.getPersistentDataContainer().has(plugin.keyMinion, PersistentDataType.STRING)) return;
        add(k, "mobs", 1);
    }
}
