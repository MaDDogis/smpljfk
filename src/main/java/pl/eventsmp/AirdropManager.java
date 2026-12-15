package pl.eventsmp;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

/** Airdropy: planowane i na żądanie, z konfigurowalnym lootem. */
public class AirdropManager implements Listener {

    public static class Drop {
        public String id;
        public String world;
        public int x, y, z;
        public long expires;
        public UUID holo;
        public String claimedBy;
        public Material mat = Material.CHEST;

        public Location loc() {
            World w = Bukkit.getWorld(world);
            return w == null ? null : new Location(w, x, y, z);
        }
    }

    private static class Pending {
        Location loc;
        long spawnAt;
        String table;
        String shown;
    }

    private final EventSmpPlugin plugin;
    private final YamlFile file;
    private final Map<String, Drop> drops = new LinkedHashMap<>();
    private final Map<String, String> byLoc = new HashMap<>();
    private Pending pending;
    private long nextAt = 0;

    public AirdropManager(EventSmpPlugin plugin) {
        this.plugin = plugin;
        this.file = new YamlFile(plugin, "airdrops.yml");
        load();
    }

    private void load() {
        ConfigurationSection s = file.get().getConfigurationSection("drops");
        if (s == null) return;
        for (String id : s.getKeys(false)) {
            ConfigurationSection c = s.getConfigurationSection(id);
            if (c == null) continue;
            Drop d = new Drop();
            d.id = id;
            d.world = c.getString("world");
            d.x = c.getInt("x");
            d.y = c.getInt("y");
            d.z = c.getInt("z");
            d.expires = c.getLong("expires");
            d.claimedBy = c.getString("claimed");
            Material m = Material.matchMaterial(c.getString("mat", "CHEST"));
            d.mat = m == null ? Material.CHEST : m;
            String h = c.getString("holo", "");
            if (!h.isEmpty()) d.holo = UUID.fromString(h);
            drops.put(id, d);
            byLoc.put(d.world + ";" + d.x + ";" + d.y + ";" + d.z, id);
        }
    }

    public void save() {
        YamlConfiguration y = file.get();
        y.set("drops", null);
        for (Drop d : drops.values()) {
            String p = "drops." + d.id + ".";
            y.set(p + "world", d.world);
            y.set(p + "x", d.x);
            y.set(p + "y", d.y);
            y.set(p + "z", d.z);
            y.set(p + "expires", d.expires);
            y.set(p + "claimed", d.claimedBy);
            y.set(p + "mat", d.mat.name());
            y.set(p + "holo", d.holo == null ? "" : d.holo.toString());
        }
        file.save();
    }

    // ------------------------------------------------------------ API

    public boolean has(Block b) { return byLoc.containsKey(Util.key(b)); }

    public Collection<Drop> all() { return drops.values(); }

    public boolean hasPending() { return pending != null; }

    public Set<UUID> holoIds() {
        Set<UUID> s = new HashSet<>();
        for (Drop d : drops.values()) if (d.holo != null) s.add(d.holo);
        return s;
    }

    /** Zapowiada airdrop (z odliczaniem), lokalizacja losowa. */
    public boolean schedule(String table) {
        if (pending != null) return false;
        Location loc = LocationPicker.pick(plugin);
        if (loc == null || loc.getWorld() == null) return false;
        FileConfiguration c = plugin.getConfig();
        String t = table != null ? table : c.getString("airdrops.loot-table", "airdrop");
        String shown = LocationPicker.reveal(c.getString("airdrops.reveal-mode", "APPROX"), loc,
                c.getInt("airdrops.approx-radius", 150));
        long warn = c.getLong("airdrops.warning-seconds", 120);
        if (warn <= 0) {
            spawn(loc, t, shown);
            return true;
        }
        pending = new Pending();
        pending.loc = loc;
        pending.table = t;
        pending.shown = shown;
        pending.spawnAt = System.currentTimeMillis() + warn * 1000L;
        plugin.broadcast("<gold><bold>✦ AIRDROP ✦ <yellow>Lądowanie za <white>" + Util.dur(warn) + "<yellow> " + shown + "<yellow>!");
        for (Player p : Bukkit.getOnlinePlayers()) p.playSound(p.getLocation(), Sound.EVENT_RAID_HORN, 1f, 1f);
        plugin.logs().log("airdrop", "Zapowiedziano airdrop (tabela " + t + ") na " + Util.coords(loc));
        return true;
    }

    /** Airdrop natychmiast w podanym miejscu. */
    public void spawn(Location loc, String table, String shown) {
        if (loc == null || loc.getWorld() == null) return;
        FileConfiguration c = plugin.getConfig();
        Material mat = Material.matchMaterial(c.getString("airdrops.block", "CHEST"));
        if (mat == null || !mat.isBlock()) mat = Material.CHEST;
        Block b = loc.getBlock();
        b.setType(mat);
        if (!(b.getState() instanceof Container)) {
            b.setType(Material.CHEST);
            mat = Material.CHEST;
        }
        Container cont = (Container) b.getState();
        Inventory inv = cont.getInventory();
        List<ItemStack> loot = plugin.loot().roll(table);
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < inv.getSize(); i++) slots.add(i);
        Collections.shuffle(slots);
        for (ItemStack it : loot) {
            if (slots.isEmpty()) break;
            inv.setItem(slots.remove(0), it);
        }

        Drop d = new Drop();
        d.id = UUID.randomUUID().toString().substring(0, 8);
        d.world = loc.getWorld().getName();
        d.x = loc.getBlockX();
        d.y = loc.getBlockY();
        d.z = loc.getBlockZ();
        d.mat = mat;
        long life = c.getLong("airdrops.lifetime-seconds", 600);
        d.expires = life > 0 ? System.currentTimeMillis() + life * 1000L : 0;
        drops.put(d.id, d);
        byLoc.put(d.world + ";" + d.x + ";" + d.y + ";" + d.z, d.id);
        save();

        loc.getWorld().spawnParticle(Particle.EXPLOSION, loc.clone().add(0.5, 1, 0.5), 3, 0.3, 0.3, 0.3, 0);
        plugin.broadcast("<gold><bold>✦ AIRDROP ✦ <yellow>Wylądował " + (shown == null ? "" : shown + "<yellow>")
                + "! Zniknie za <white>" + (life > 0 ? Util.dur(life) : "∞") + "<yellow>.");
        for (Player p : Bukkit.getOnlinePlayers()) p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 1f, 1f);
        plugin.logs().log("airdrop", "Airdrop wylądował na " + Util.coords(loc) + " (tabela " + table + ", " + loot.size() + " stacków)");
    }

    private void removeDrop(Drop d, boolean removeBlock) {
        Location loc = d.loc();
        if (d.holo != null) {
            Entity en = Bukkit.getEntity(d.holo);
            if (en != null) en.remove();
        }
        if (removeBlock && loc != null) loc.getBlock().setType(Material.AIR);
        drops.remove(d.id);
        byLoc.remove(d.world + ";" + d.x + ";" + d.y + ";" + d.z);
        save();
    }

    // ------------------------------------------------------------ zdarzenia

    private Drop dropAt(Inventory inv) {
        Location l = inv.getLocation();
        if (l == null || l.getWorld() == null) return null;
        String id = byLoc.get(Util.key(l));
        return id == null ? null : drops.get(id);
    }

    @EventHandler
    public void onOpen(InventoryOpenEvent e) {
        Drop d = dropAt(e.getInventory());
        if (d == null || d.claimedBy != null) return;
        if (!(e.getPlayer() instanceof Player p)) return;
        d.claimedBy = p.getName();
        save();
        plugin.stats().add(p, "airdrops", 1);
        plugin.broadcast("<gold>✦ <white>" + p.getName() + "<yellow> otworzył airdrop!");
        plugin.logs().log("airdrop", p.getName() + " otworzył airdrop na " + d.x + ", " + d.y + ", " + d.z);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        Drop d = dropAt(e.getInventory());
        if (d == null) return;
        for (ItemStack it : e.getInventory().getContents()) {
            if (it != null && !it.getType().isAir()) return;
        }
        removeDrop(d, true);
        plugin.broadcast("<gray>Airdrop został opróżniony.");
        plugin.logs().log("airdrop", "Airdrop opróżniony przez " + e.getPlayer().getName());
    }

    // ------------------------------------------------------------ cykliczne

    public void tick() {
        FileConfiguration c = plugin.getConfig();
        long now = System.currentTimeMillis();

        if (c.getBoolean("airdrops.enabled", false)) {
            long interval = c.getLong("airdrops.interval-minutes", 60) * 60000L;
            if (interval > 0) {
                if (nextAt == 0) nextAt = now + interval;
                if (pending == null && now >= nextAt) {
                    int min = c.getInt("airdrops.min-players", 1);
                    if (Bukkit.getOnlinePlayers().size() >= min && schedule(null)) nextAt = now + interval;
                    else nextAt = now + 60000L;
                }
            }
        }

        if (pending != null && now >= pending.spawnAt) {
            Pending p = pending;
            pending = null;
            spawn(p.loc, p.table, p.shown);
        }

        for (Drop d : new ArrayList<>(drops.values())) {
            Location loc = d.loc();
            if (loc == null || !loc.getWorld().isChunkLoaded(d.x >> 4, d.z >> 4)) continue;
            Block b = loc.getBlock();
            if (b.getType() != d.mat) {
                removeDrop(d, false);
                continue;
            }
            if (d.expires > 0 && now >= d.expires) {
                removeDrop(d, true);
                plugin.broadcast("<gray>Airdrop zniknął.");
                plugin.logs().log("airdrop", "Airdrop wygasł na " + d.x + ", " + d.y + ", " + d.z);
                continue;
            }
            for (int i = 2; i <= 40; i += 4) {
                loc.getWorld().spawnParticle(Particle.END_ROD, new Location(loc.getWorld(), d.x + 0.5, d.y + i, d.z + 0.5),
                        1, 0.0, 0.0, 0.0, 0.0, (Object) null, true);
            }
            String text = "<gold><bold>✦ AIRDROP ✦"
                    + (d.expires > 0 ? "<newline><yellow>" + Util.dur((d.expires - now) / 1000) : "")
                    + (d.claimedBy != null ? "<newline><gray>otwarty: " + d.claimedBy : "");
            updateHolo(d, loc, text);
        }
    }

    private void updateHolo(Drop d, Location loc, String text) {
        TextDisplay td = null;
        if (d.holo != null) {
            Entity en = Bukkit.getEntity(d.holo);
            if (en instanceof TextDisplay t && t.isValid()) td = t;
        }
        if (td == null) {
            td = loc.getWorld().spawn(loc.clone().add(0.5, 1.4, 0.5), TextDisplay.class, t -> {
                t.setBillboard(Display.Billboard.CENTER);
                t.getPersistentDataContainer().set(plugin.keyHolo, PersistentDataType.STRING, "a:" + d.id);
            });
            d.holo = td.getUniqueId();
        }
        td.text(Util.mm(text));
    }
}
