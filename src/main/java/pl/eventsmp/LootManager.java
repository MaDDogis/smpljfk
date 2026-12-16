package pl.eventsmp;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/** Tabele lootu używane przez airdropy i bossów. */
public class LootManager {

    public static class Entry {
        public ItemStack item;      // zawsze ilość 1
        public double chance = 100; // %
        public int min = 1, max = 1;
    }

    public static class Table {
        public final String id;
        public final List<Entry> entries = new ArrayList<>();
        public Table(String id) { this.id = id; }
    }

    private final EventSmpPlugin plugin;
    private final YamlFile file;
    private final Map<String, Table> tables = new LinkedHashMap<>();

    public LootManager(EventSmpPlugin plugin) {
        this.plugin = plugin;
        this.file = new YamlFile(plugin, "loot.yml");
        boolean fresh = !file.exists();
        load();
        if (fresh && tables.isEmpty()) {
            createDefaults();
            save();
        }
    }

    public void load() {
        file.load();
        tables.clear();
        YamlConfiguration y = file.get();
        ConfigurationSection s = y.getConfigurationSection("tables");
        if (s == null) return;
        for (String id : s.getKeys(false)) {
            Table t = new Table(id);
            for (Map<?, ?> m : y.getMapList("tables." + id + ".entries")) {
                Object b = m.get("item");
                if (b == null) continue;
                ItemStack it = Util.fromB64(String.valueOf(b));
                if (it == null) continue;
                Entry e = new Entry();
                e.item = it;
                e.chance = m.get("chance") instanceof Number n ? n.doubleValue() : 100;
                e.min = m.get("min") instanceof Number n ? n.intValue() : 1;
                e.max = m.get("max") instanceof Number n ? n.intValue() : e.min;
                t.entries.add(e);
            }
            tables.put(id, t);
        }
    }

    public void save() {
        YamlConfiguration y = file.get();
        y.set("tables", null);
        for (Table t : tables.values()) {
            List<Map<String, Object>> list = new ArrayList<>();
            for (Entry e : t.entries) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("item", Util.b64(e.item));
                m.put("chance", e.chance);
                m.put("min", e.min);
                m.put("max", e.max);
                list.add(m);
            }
            y.set("tables." + t.id + ".entries", list);
        }
        file.save();
    }

    private void createDefaults() {
        Table air = new Table("airdrop");
        add(air, Material.DIAMOND, 50, 1, 4);
        add(air, Material.GOLDEN_APPLE, 40, 1, 3);
        add(air, Material.EXPERIENCE_BOTTLE, 60, 8, 24);
        add(air, Material.NETHERITE_SCRAP, 15, 1, 2);
        add(air, Material.TOTEM_OF_UNDYING, 5, 1, 1);
        tables.put(air.id, air);

        Table boss = new Table("boss");
        add(boss, Material.DIAMOND, 100, 4, 10);
        add(boss, Material.NETHERITE_INGOT, 25, 1, 2);
        add(boss, Material.ENCHANTED_GOLDEN_APPLE, 20, 1, 1);
        add(boss, Material.TOTEM_OF_UNDYING, 30, 1, 1);
        tables.put(boss.id, boss);
    }

    private void add(Table t, Material m, double chance, int min, int max) {
        Entry e = new Entry();
        e.item = new ItemStack(m);
        e.chance = chance;
        e.min = min;
        e.max = max;
        t.entries.add(e);
    }

    // ------------------------------------------------------------ API

    public Collection<Table> all() { return tables.values(); }
    public Table get(String id) { return id == null ? null : tables.get(id); }
    public List<String> ids() { return new ArrayList<>(tables.keySet()); }

    public Table create(String id) {
        Table t = new Table(id);
        tables.put(id, t);
        save();
        return t;
    }

    public void remove(String id) {
        tables.remove(id);
        save();
    }

    /** Dodaje przedmiot (np. trzymany w ręce, razem z całymi danymi). */
    public void addFromStack(Table t, ItemStack hand) {
        Entry e = new Entry();
        e.item = hand.clone();
        e.item.setAmount(1);
        e.min = Math.max(1, hand.getAmount());
        e.max = e.min;
        e.chance = 100;
        t.entries.add(e);
        save();
    }

    public List<ItemStack> roll(String tableId) {
        List<ItemStack> out = new ArrayList<>();
        Table t = get(tableId);
        if (t == null) return out;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (Entry e : t.entries) {
            if (r.nextDouble() * 100.0 >= e.chance) continue;
            int amt = e.max <= e.min ? e.min : r.nextInt(e.min, e.max + 1);
            int stack = Math.max(1, e.item.getMaxStackSize());
            while (amt > 0) {
                int n = Math.min(amt, stack);
                ItemStack s = e.item.clone();
                s.setAmount(n);
                out.add(s);
                amt -= n;
            }
        }
        return out;
    }
}
