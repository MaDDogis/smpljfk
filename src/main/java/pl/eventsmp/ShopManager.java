package pl.eventsmp;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.time.LocalDate;
import java.util.*;

/** Sklep i wymiana za diamenty (waluta = bounty.currency, domyślnie diament). */
public class ShopManager {

    public static class Entry {
        public String id;
        public ItemStack item;          // ilość = ile sztuk w jednej transakcji
        public int price = 1;           // w walucie serwera
        public String mode = "BUY";     // BUY = gracz płaci, SELL = gracz oddaje przedmiot i dostaje walutę
        public int cooldown = 0;        // sekundy, na gracza
        public int dailyLimit = 0;      // transakcji na dobę, na gracza (0 = bez limitu)
        public boolean enabled = true;
    }

    private final EventSmpPlugin plugin;
    private final YamlFile file;
    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private final Map<UUID, Map<String, long[]>> usage = new HashMap<>();

    public ShopManager(EventSmpPlugin plugin) {
        this.plugin = plugin;
        this.file = new YamlFile(plugin, "shop.yml");
        load();
    }

    // ------------------------------------------------------------ zapis / odczyt

    private void load() {
        YamlConfiguration y = file.get();
        ConfigurationSection es = y.getConfigurationSection("entries");
        if (es != null) {
            for (String id : es.getKeys(false)) {
                try {
                    ConfigurationSection c = es.getConfigurationSection(id);
                    Entry e = new Entry();
                    e.id = id;
                    e.item = Util.fromB64(c.getString("item", ""));
                    if (e.item == null) continue;
                    e.price = c.getInt("price", 1);
                    e.mode = c.getString("mode", "BUY");
                    e.cooldown = c.getInt("cooldown", 0);
                    e.dailyLimit = c.getInt("daily-limit", 0);
                    e.enabled = c.getBoolean("enabled", true);
                    entries.put(id, e);
                } catch (Exception ex) {
                    plugin.getLogger().warning("Błąd wpisu sklepu " + id + ": " + ex.getMessage());
                }
            }
        }
        ConfigurationSection us = y.getConfigurationSection("usage");
        if (us != null) {
            for (String u : us.getKeys(false)) {
                try {
                    Map<String, long[]> m = new HashMap<>();
                    ConfigurationSection s = us.getConfigurationSection(u);
                    for (String id : s.getKeys(false)) {
                        String[] p = s.getString(id, "0|0|0").split("\\|");
                        m.put(id, new long[]{Long.parseLong(p[0]), Long.parseLong(p[1]), Long.parseLong(p[2])});
                    }
                    usage.put(UUID.fromString(u), m);
                } catch (Exception ignored) {
                }
            }
        }
    }

    public void save() {
        YamlConfiguration y = file.get();
        y.set("entries", null);
        for (Entry e : entries.values()) {
            String p = "entries." + e.id + ".";
            y.set(p + "item", Util.b64(e.item));
            y.set(p + "price", e.price);
            y.set(p + "mode", e.mode);
            y.set(p + "cooldown", e.cooldown);
            y.set(p + "daily-limit", e.dailyLimit);
            y.set(p + "enabled", e.enabled);
        }
        y.set("usage", null);
        for (Map.Entry<UUID, Map<String, long[]>> en : usage.entrySet())
            for (Map.Entry<String, long[]> u : en.getValue().entrySet()) {
                if (!entries.containsKey(u.getKey())) continue;
                long[] v = u.getValue();
                y.set("usage." + en.getKey() + "." + u.getKey(), v[0] + "|" + v[1] + "|" + v[2]);
            }
        file.save();
    }

    // ------------------------------------------------------------ API

    public Collection<Entry> all() { return entries.values(); }
    public Entry get(String id) { return entries.get(id); }

    public Entry create(ItemStack item, int price, String mode, int cooldown, int dailyLimit) {
        Entry e = new Entry();
        e.id = UUID.randomUUID().toString().substring(0, 6);
        e.item = item.clone();
        e.price = price;
        e.mode = mode;
        e.cooldown = cooldown;
        e.dailyLimit = dailyLimit;
        entries.put(e.id, e);
        save();
        return e;
    }

    public void remove(String id) {
        entries.remove(id);
        save();
    }

    private long[] usageOf(Player p, Entry e) {
        return usage.computeIfAbsent(p.getUniqueId(), x -> new HashMap<>()).computeIfAbsent(e.id, x -> new long[3]);
    }

    private int todayCount(Player p, Entry e) {
        long[] u = usageOf(p, e);
        return u[1] == LocalDate.now().toEpochDay() ? (int) u[2] : 0;
    }

    public void trade(Player p, Entry e) {
        Material cur = plugin.bounty().currency();
        long now = System.currentTimeMillis();
        long today = LocalDate.now().toEpochDay();
        long[] u = usageOf(p, e);
        if (u[1] != today) {
            u[1] = today;
            u[2] = 0;
        }
        if (e.cooldown > 0 && now - u[0] < e.cooldown * 1000L) {
            plugin.send(p, "<red>Ta oferta odnowi się za <white>" + Util.dur((u[0] + e.cooldown * 1000L - now) / 1000) + "<red>.");
            return;
        }
        if (e.dailyLimit > 0 && u[2] >= e.dailyLimit) {
            plugin.send(p, "<red>Wykorzystałeś dzienny limit tej oferty (<white>" + e.dailyLimit + "<red>). Wróć jutro.");
            return;
        }
        String name = e.item.getAmount() + "x " + Util.stripTags(Util.itemName(e.item));
        if (e.mode.equals("BUY")) {
            if (plugin.bounty().count(p, cur) < e.price) {
                plugin.send(p, "<red>Potrzebujesz <white>" + e.price + " " + cur.name() + "<red>.");
                return;
            }
            plugin.bounty().take(p, cur, e.price);
            Util.give(p, e.item.clone());
            plugin.send(p, "<green>Kupiono <white>" + name + "<green> za <white>" + e.price + " " + cur.name());
        } else {
            int need = e.item.getAmount();
            int have = 0;
            for (ItemStack s : p.getInventory().getStorageContents())
                if (s != null && s.isSimilar(e.item)) have += s.getAmount();
            if (have < need) {
                plugin.send(p, "<red>Potrzebujesz <white>" + name + "<red>.");
                return;
            }
            ItemStack[] cont = p.getInventory().getStorageContents();
            int left = need;
            for (int i = 0; i < cont.length && left > 0; i++) {
                ItemStack s = cont[i];
                if (s == null || !s.isSimilar(e.item)) continue;
                int t = Math.min(left, s.getAmount());
                left -= t;
                if (t >= s.getAmount()) cont[i] = null;
                else s.setAmount(s.getAmount() - t);
            }
            p.getInventory().setStorageContents(cont);
            plugin.bounty().giveCurrency(p, e.price);
            plugin.send(p, "<green>Sprzedano <white>" + name + "<green> za <white>" + e.price + " " + cur.name());
        }
        u[0] = now;
        u[2]++;
        save();
        plugin.logs().log("bounty", p.getName() + " (" + e.mode + ") " + name + " za " + e.price + " " + cur.name());
    }

    public void open(Player p) {
        gui(p).open();
    }

    public ListGui gui(Player p) {
        return new ListGui(plugin, p, "<aqua>Sklep za diamenty",
                () -> {
                    List<ListGui.Entry> out = new ArrayList<>();
                    Material cur = plugin.bounty().currency();
                    for (Entry e : entries.values()) {
                        if (!e.enabled) continue;
                        boolean buy = e.mode.equals("BUY");
                        List<String> lore = new ArrayList<>();
                        lore.add("");
                        lore.add(buy ? "<gray>Cena: <aqua>" + e.price + " " + cur.name()
                                : "<gray>Dostaniesz: <aqua>" + e.price + " " + cur.name());
                        lore.add(buy ? "<green>▶ Kliknij, aby kupić" : "<green>▶ Kliknij, aby sprzedać");
                        if (e.cooldown > 0) lore.add("<gray>Odnowienie: <white>" + Util.dur(e.cooldown));
                        if (e.dailyLimit > 0) lore.add("<gray>Limit dzienny: <white>" + todayCount(p, e) + "/" + e.dailyLimit);
                        ItemStack icon = AdminGui.withLore(e.item.clone(), lore.toArray(new String[0]));
                        out.add(new ListGui.Entry(icon, ev -> trade(p, e), true));
                    }
                    return out;
                }, null, null, null, false);
    }
}
