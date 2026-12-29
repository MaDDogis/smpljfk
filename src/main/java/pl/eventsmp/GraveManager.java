package pl.eventsmp;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

/** Groby po śmierci z limitem czasu. */
public class GraveManager implements Listener {

    public static class Grave {
        public String id;
        public UUID owner;
        public String ownerName;
        public String world;
        public int x, y, z;
        public long created;
        public Material mat = Material.CHEST;
        public int xp;
        public UUID holo;
        public boolean anon;
        public List<ItemStack> items = new ArrayList<>();

        public Location loc() {
            World w = Bukkit.getWorld(world);
            return w == null ? null : new Location(w, x, y, z);
        }
    }

    private final EventSmpPlugin plugin;
    private final YamlFile file;
    private final Map<String, Grave> graves = new LinkedHashMap<>();
    private final Map<String, String> byLoc = new HashMap<>();

    public GraveManager(EventSmpPlugin plugin) {
        this.plugin = plugin;
        this.file = new YamlFile(plugin, "graves.yml");
        load();
    }

    // ------------------------------------------------------------ zapis / odczyt

    private void load() {
        graves.clear();
        byLoc.clear();
        ConfigurationSection s = file.get().getConfigurationSection("graves");
        if (s == null) return;
        for (String id : s.getKeys(false)) {
            try {
                ConfigurationSection c = s.getConfigurationSection(id);
                Grave g = new Grave();
                g.id = id;
                g.owner = UUID.fromString(c.getString("owner"));
                g.ownerName = c.getString("name", "?");
                g.world = c.getString("world");
                g.x = c.getInt("x");
                g.y = c.getInt("y");
                g.z = c.getInt("z");
                g.created = c.getLong("created");
                g.xp = c.getInt("xp");
                g.anon = c.getBoolean("anon", false);
                Material m = Material.matchMaterial(c.getString("mat", "CHEST"));
                g.mat = m == null ? Material.CHEST : m;
                String h = c.getString("holo");
                if (h != null && !h.isEmpty()) g.holo = UUID.fromString(h);
                for (String b : c.getStringList("items")) {
                    ItemStack it = Util.fromB64(b);
                    if (it != null) g.items.add(it);
                }
                graves.put(id, g);
                byLoc.put(g.world + ";" + g.x + ";" + g.y + ";" + g.z, id);
            } catch (Exception ex) {
                plugin.getLogger().warning("Błąd wczytywania grobu " + id + ": " + ex.getMessage());
            }
        }
    }

    public void save() {
        YamlConfiguration y = file.get();
        y.set("graves", null);
        for (Grave g : graves.values()) {
            String p = "graves." + g.id + ".";
            y.set(p + "owner", g.owner.toString());
            y.set(p + "name", g.ownerName);
            y.set(p + "world", g.world);
            y.set(p + "x", g.x);
            y.set(p + "y", g.y);
            y.set(p + "z", g.z);
            y.set(p + "created", g.created);
            y.set(p + "mat", g.mat.name());
            y.set(p + "xp", g.xp);
            y.set(p + "anon", g.anon);
            y.set(p + "holo", g.holo == null ? "" : g.holo.toString());
            List<String> items = new ArrayList<>();
            for (ItemStack it : g.items) items.add(Util.b64(it));
            y.set(p + "items", items);
        }
        file.save();
    }

    // ------------------------------------------------------------ API

    private String label(Grave g) {
        return g.anon ? "<obfuscated>XXXXXXXX</obfuscated>" : g.ownerName;
    }

    public boolean has(Block b) {
        return byLoc.containsKey(Util.key(b));
    }

    public Collection<Grave> all() { return graves.values(); }

    public List<Grave> of(UUID owner) {
        List<Grave> out = new ArrayList<>();
        for (Grave g : graves.values()) if (g.owner.equals(owner)) out.add(g);
        return out;
    }

    public Set<UUID> holoIds() {
        Set<UUID> s = new HashSet<>();
        for (Grave g : graves.values()) if (g.holo != null) s.add(g.holo);
        return s;
    }

    /** Punkty XP wyliczone z poziomu i paska (getTotalExperience bywa nieaktualne po /xp, enchancie, kowadle). Wzór z wiki Minecrafta. */
    static int xpPoints(Player p) {
        int lvl = Math.max(0, p.getLevel());
        double base;
        int next;
        if (lvl <= 16) { base = lvl * lvl + 6.0 * lvl; next = 2 * lvl + 7; }
        else if (lvl <= 31) { base = 2.5 * lvl * lvl - 40.5 * lvl + 360; next = 5 * lvl - 38; }
        else { base = 4.5 * lvl * lvl - 162.5 * lvl + 2220; next = 9 * lvl - 158; }
        return (int) Math.round(base + Math.max(0f, Math.min(1f, p.getExp())) * next);
    }

    // ------------------------------------------------------------ śmierć

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent e) {
        FileConfiguration c = plugin.getConfig();
        if (!c.getBoolean("graves.enabled", true) || e.getKeepInventory()) return;
        Player p = e.getEntity();
        if (p.getKiller() != null && !c.getBoolean("graves.on-pvp", true)) return;

        List<ItemStack> items = new ArrayList<>();
        for (ItemStack s : e.getDrops()) if (s != null && !s.getType().isAir()) items.add(s.clone());
        boolean storeXp = c.getBoolean("graves.store-xp", true);
        int xp = storeXp ? (c.getBoolean("graves.xp-all", true) ? Math.max(xpPoints(p), e.getDroppedExp()) : e.getDroppedExp()) : 0;
        if (items.isEmpty() && xp <= 0) return;

        Location spot = findSpot(p.getLocation());
        if (spot == null) return; // nie udało się postawić grobu -> zwykły drop

        e.getDrops().clear();
        if (storeXp) {
            e.setDroppedExp(0);
            e.setKeepLevel(false);
        }

        Material mat = Material.matchMaterial(c.getString("graves.block", "CHEST"));
        if (mat == null || !mat.isBlock()) mat = Material.CHEST;
        spot.getBlock().setType(mat);

        Grave g = new Grave();
        g.id = UUID.randomUUID().toString().substring(0, 8);
        g.owner = p.getUniqueId();
        g.ownerName = p.getName();
        g.world = spot.getWorld().getName();
        g.x = spot.getBlockX();
        g.y = spot.getBlockY();
        g.z = spot.getBlockZ();
        g.created = System.currentTimeMillis();
        g.mat = mat;
        g.anon = plugin.invis().anonGrave(p);
        g.xp = xp;
        g.items = items;
        graves.put(g.id, g);
        byLoc.put(g.world + ";" + g.x + ";" + g.y + ";" + g.z, g.id);
        save();

        long life = c.getLong("graves.lifetime-seconds", 1800);
        plugin.send(p, "<gray>Twoje rzeczy są w grobie: <white>" + Util.coords(spot)
                + (life > 0 ? " <gray>(zniknie za <white>" + Util.dur(life) + "<gray>)" : ""));
        plugin.logs().log("grave", p.getName() + " zginął – grób na " + Util.coords(spot)
                + " (" + items.size() + " stacków)");
    }

    private Location findSpot(Location loc) {
        World w = loc.getWorld();
        int minY = w.getMinHeight() + 1;
        int maxY = w.getMaxHeight() - 2;
        int x = loc.getBlockX(), z = loc.getBlockZ();
        int y = loc.getBlockY();

        if (y < minY) { // śmierć w próżni -> spawn świata
            Location sp = w.getSpawnLocation();
            x = sp.getBlockX();
            z = sp.getBlockZ();
            y = w.getHighestBlockYAt(x, z) + 1;
        }
        y = Math.max(minY, Math.min(maxY, y));

        for (int dy = 0; dy < 8; dy++) {
            Block b = w.getBlockAt(x, Math.min(maxY, y + dy), z);
            if (canPlace(b)) return b.getLocation();
        }
        for (int dy = 1; dy < 4; dy++) {
            Block b = w.getBlockAt(x, Math.max(minY, y - dy), z);
            if (canPlace(b)) return b.getLocation();
        }
        return null;
    }

    private boolean canPlace(Block b) {
        if (has(b)) return false;
        return b.getType().isAir() || b.isLiquid() || b.isReplaceable();
    }

    // ------------------------------------------------------------ otwieranie

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block b = e.getClickedBlock();
        if (b == null) return;
        String id = byLoc.get(Util.key(b));
        if (id == null) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) return;

        Grave g = graves.get(id);
        if (g == null) return;
        Player p = e.getPlayer();
        boolean owner = p.getUniqueId().equals(g.owner);
        boolean admin = p.hasPermission("eventsmp.admin");
        long lock = plugin.getConfig().getLong("graves.owner-only-seconds", 300) * 1000L;
        long left = g.created + lock - System.currentTimeMillis();
        if (!owner && !admin && left > 0) {
            plugin.send(p, "<red>Ten grób należy do <white>" + label(g) + "<red>. Otworzysz go za <white>"
                    + Util.dur(left / 1000) + "<red>.");
            return;
        }
        for (ItemStack it : g.items) Util.give(p, it);
        if (g.xp > 0) p.giveExp(g.xp);
        Location loc = g.loc();
        if (loc != null) loc.getBlock().setType(Material.AIR);
        remove(g);
        plugin.send(p, "<green>Odebrano zawartość grobu" + (owner ? "." : " gracza <white>" + label(g) + "<green>."));
        plugin.logs().log("grave", p.getName() + " otworzył grób gracza " + g.ownerName);
    }

    // ------------------------------------------------------------ usuwanie

    private void remove(Grave g) {
        removeHolo(g);
        graves.remove(g.id);
        byLoc.remove(g.world + ";" + g.x + ";" + g.y + ";" + g.z);
        save();
    }

    private void removeHolo(Grave g) {
        if (g.holo != null) {
            Entity en = Bukkit.getEntity(g.holo);
            if (en != null) en.remove();
            g.holo = null;
        }
    }

    private void dropItems(Grave g, Location loc) {
        for (ItemStack it : g.items) loc.getWorld().dropItemNaturally(loc.clone().add(0.5, 0.5, 0.5), it);
        if (g.xp > 0) {
            int xp = g.xp;
            loc.getWorld().spawn(loc.clone().add(0.5, 0.5, 0.5), org.bukkit.entity.ExperienceOrb.class, o -> o.setExperience(xp));
        }
    }

    // ------------------------------------------------------------ cykliczne

    public void tick() {
        if (graves.isEmpty()) return;
        FileConfiguration c = plugin.getConfig();
        long now = System.currentTimeMillis();
        long life = c.getLong("graves.lifetime-seconds", 1800) * 1000L;
        long lock = c.getLong("graves.owner-only-seconds", 300) * 1000L;
        boolean holo = c.getBoolean("graves.hologram", true);
        String onExpire = c.getString("graves.on-expire", "DROP");

        for (Grave g : new ArrayList<>(graves.values())) {
            Location loc = g.loc();
            if (loc == null || !loc.getWorld().isChunkLoaded(g.x >> 4, g.z >> 4)) continue;
            Block b = loc.getBlock();

            if (b.getType() != g.mat) { // ktoś (admin) zniszczył blok
                dropItems(g, loc);
                remove(g);
                continue;
            }
            if (life > 0 && now - g.created >= life) {
                if (onExpire.equalsIgnoreCase("DROP")) dropItems(g, loc);
                b.setType(Material.AIR);
                Player o = Bukkit.getPlayer(g.owner);
                if (o != null) plugin.send(o, "<yellow>Twój grób wygasł" + (onExpire.equalsIgnoreCase("DROP") ? " (rzeczy wypadły)." : "."));
                plugin.logs().log("grave", "Grób gracza " + g.ownerName + " wygasł (" + onExpire + ")");
                remove(g);
                continue;
            }
            if (!holo) {
                removeHolo(g);
                continue;
            }
            StringBuilder sb = new StringBuilder("<gray>Grób <white>" + label(g));
            if (life > 0) sb.append("<newline><yellow>").append(Util.dur((g.created + life - now) / 1000));
            if (lock > 0 && now - g.created < lock)
                sb.append("<newline><red>🔒 ").append(Util.dur((g.created + lock - now) / 1000));
            updateHolo(g, loc, sb.toString());
        }
    }

    private void updateHolo(Grave g, Location loc, String text) {
        TextDisplay td = null;
        if (g.holo != null) {
            Entity en = Bukkit.getEntity(g.holo);
            if (en instanceof TextDisplay t && t.isValid()) td = t;
        }
        if (td == null) {
            td = loc.getWorld().spawn(loc.clone().add(0.5, 1.3, 0.5), TextDisplay.class, t -> {
                t.setBillboard(Display.Billboard.CENTER);
                t.getPersistentDataContainer().set(plugin.keyHolo, PersistentDataType.STRING, "g:" + g.id);
            });
            g.holo = td.getUniqueId();
        }
        td.text(Util.mm(text));
    }
}
