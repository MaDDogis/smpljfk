package pl.eventsmp;

import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/** Bossowie eventowi z własnymi dropami, paskiem życia i zdolnościami. */
public class BossManager implements Listener {

    public static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.HAND, EquipmentSlot.OFF_HAND, EquipmentSlot.HEAD,
            EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    public static final List<String> TYPES = List.of("ZOMBIE", "HUSK", "SKELETON", "STRAY", "WITHER_SKELETON",
            "ZOMBIFIED_PIGLIN", "PIGLIN_BRUTE", "VINDICATOR", "EVOKER", "RAVAGER", "IRON_GOLEM", "BLAZE",
            "SPIDER", "CAVE_SPIDER", "CREEPER", "ENDERMAN", "WITCH", "PILLAGER", "DROWNED", "PHANTOM", "SLIME");

    public static class BossDef {
        public String id;
        public EntityType type = EntityType.ZOMBIE;
        public String name;
        public double health = 300, damage = 8, speedMult = 1.0, scale = 1.5;
        public boolean glowing = true;
        public String effects = "";
        public Map<EquipmentSlot, ItemStack> equipment = new LinkedHashMap<>();
        public int lightningInterval = 0;
        public double lightningDamage = 6;
        public int minionsInterval = 0, minionsCount = 3;
        public EntityType minionType = EntityType.ZOMBIE;
        public double enrageHp = 0;
        public String lootTable = "boss";
        public int xp = 500;
        public String barColor = "RED";
        public int barRadius = 80;
        public boolean announce = true;
        public boolean inSchedule = true;
        public int borderBlocks = 0, borderSeconds = 300;

        public BossDef(String id) {
            this.id = id;
            this.name = "<red><bold>" + id;
        }
    }

    private static class Active {
        BossDef def;
        UUID id;
        BossBar bar;
        long spawned;
        Map<UUID, Double> dmg = new HashMap<>();
        Set<UUID> minions = new HashSet<>();
        Set<UUID> viewers = new HashSet<>();
        int ltCd, mnCd;
        boolean enraged;
        String world;
        int cx, cz;
    }

    private final EventSmpPlugin plugin;
    private final YamlFile file;
    private final Map<String, BossDef> defs = new LinkedHashMap<>();
    private final Map<UUID, Active> active = new HashMap<>();
    private long nextAt = 0;

    public BossManager(EventSmpPlugin plugin) {
        this.plugin = plugin;
        this.file = new YamlFile(plugin, "bosses.yml");
        boolean fresh = !file.exists();
        load();
        if (fresh && defs.isEmpty()) {
            BossDef t = new BossDef("tytan");
            t.name = "<dark_red><bold>Tytan Pustkowi";
            t.health = 400;
            t.damage = 12;
            t.scale = 1.6;
            t.lightningInterval = 12;
            t.minionsInterval = 20;
            t.enrageHp = 30;
            t.effects = "resistance:1";
            defs.put(t.id, t);
            save();
        }
    }

    // ------------------------------------------------------------ zapis / odczyt

    public void load() {
        file.load();
        defs.clear();
        ConfigurationSection s = file.get().getConfigurationSection("bosses");
        if (s == null) return;
        for (String id : s.getKeys(false)) {
            try {
                ConfigurationSection c = s.getConfigurationSection(id);
                BossDef d = new BossDef(id);
                d.type = parseType(c.getString("type"), EntityType.ZOMBIE);
                d.name = c.getString("name", d.name);
                d.health = c.getDouble("health", 300);
                d.damage = c.getDouble("damage", 8);
                d.speedMult = c.getDouble("speed-mult", 1);
                d.scale = c.getDouble("scale", 1);
                d.glowing = c.getBoolean("glowing", true);
                d.effects = c.getString("effects", "");
                d.lightningInterval = c.getInt("lightning-interval", 0);
                d.lightningDamage = c.getDouble("lightning-damage", 6);
                d.minionsInterval = c.getInt("minions-interval", 0);
                d.minionsCount = c.getInt("minions-count", 3);
                d.minionType = parseType(c.getString("minion-type"), EntityType.ZOMBIE);
                d.enrageHp = c.getDouble("enrage-hp", 0);
                d.lootTable = c.getString("loot-table", "boss");
                d.xp = c.getInt("xp", 0);
                d.barColor = c.getString("bar-color", "RED");
                d.barRadius = c.getInt("bar-radius", 80);
                d.announce = c.getBoolean("announce", true);
                d.inSchedule = c.getBoolean("in-schedule", true);
                d.borderBlocks = c.getInt("border-blocks", 0);
                d.borderSeconds = c.getInt("border-seconds", 300);
                ConfigurationSection eq = c.getConfigurationSection("equipment");
                if (eq != null) {
                    for (String k : eq.getKeys(false)) {
                        ItemStack it = Util.fromB64(eq.getString(k, ""));
                        if (it != null) d.equipment.put(EquipmentSlot.valueOf(k), it);
                    }
                }
                defs.put(id, d);
            } catch (Exception ex) {
                plugin.getLogger().warning("Błąd bossa " + id + ": " + ex.getMessage());
            }
        }
    }

    public void save() {
        YamlConfiguration y = file.get();
        y.set("bosses", null);
        for (BossDef d : defs.values()) {
            String p = "bosses." + d.id + ".";
            y.set(p + "type", d.type.name());
            y.set(p + "name", d.name);
            y.set(p + "health", d.health);
            y.set(p + "damage", d.damage);
            y.set(p + "speed-mult", d.speedMult);
            y.set(p + "scale", d.scale);
            y.set(p + "glowing", d.glowing);
            y.set(p + "effects", d.effects);
            y.set(p + "lightning-interval", d.lightningInterval);
            y.set(p + "lightning-damage", d.lightningDamage);
            y.set(p + "minions-interval", d.minionsInterval);
            y.set(p + "minions-count", d.minionsCount);
            y.set(p + "minion-type", d.minionType.name());
            y.set(p + "enrage-hp", d.enrageHp);
            y.set(p + "loot-table", d.lootTable);
            y.set(p + "xp", d.xp);
            y.set(p + "bar-color", d.barColor);
            y.set(p + "bar-radius", d.barRadius);
            y.set(p + "announce", d.announce);
            y.set(p + "in-schedule", d.inSchedule);
            y.set(p + "border-blocks", d.borderBlocks);
            y.set(p + "border-seconds", d.borderSeconds);
            for (Map.Entry<EquipmentSlot, ItemStack> e : d.equipment.entrySet())
                y.set(p + "equipment." + e.getKey().name(), Util.b64(e.getValue()));
        }
        file.save();
    }

    private static EntityType parseType(String s, EntityType def) {
        try {
            return s == null ? def : EntityType.valueOf(s.toUpperCase());
        } catch (IllegalArgumentException e) {
            return def;
        }
    }

    // ------------------------------------------------------------ API

    public Collection<BossDef> all() { return defs.values(); }
    public BossDef get(String id) { return id == null ? null : defs.get(id.toLowerCase()); }
    public int aliveCount() { return active.size(); }

    public BossDef create(String id) {
        BossDef d = new BossDef(id);
        defs.put(id, d);
        save();
        return d;
    }

    public void remove(String id) {
        defs.remove(id);
        save();
    }

    public static EntityType type(String s) { return parseType(s, EntityType.ZOMBIE); }

    /** Bierze ekwipunek (ręce + zbroja) z gracza. */
    public void copyEquipment(BossDef d, Player p) {
        d.equipment.clear();
        EntityEquipment eq = p.getEquipment();
        for (EquipmentSlot s : SLOTS) {
            ItemStack it = eq.getItem(s);
            if (it != null && !it.getType().isAir()) d.equipment.put(s, it.clone());
        }
        save();
    }

    public Set<UUID> activeIds() { return active.keySet(); }

    public LivingEntity spawn(BossDef d, Location loc, String shown) {
        World w = loc.getWorld();
        Entity en;
        try {
            en = w.spawnEntity(loc, d.type);
        } catch (Exception ex) {
            plugin.getLogger().warning("Nie udało się zrespić bossa " + d.id + ": " + ex.getMessage());
            return null;
        }
        if (!(en instanceof LivingEntity le)) {
            en.remove();
            return null;
        }
        applyDef(le, d);
        Active ab = register(le, d);
        if (d.announce) {
            plugin.broadcast("<red><bold>☠ BOSS ☠ <reset>" + d.name + "<yellow> pojawił się "
                    + (shown == null ? "<white>gdzieś na mapie" : shown) + "<yellow>!");
            for (Player p : Bukkit.getOnlinePlayers()) p.playSound(p.getLocation(), org.bukkit.Sound.ENTITY_WITHER_SPAWN, 0.6f, 1f);
        }
        plugin.logs().log("boss", "Boss " + Util.stripTags(d.name) + " pojawił się na " + Util.coords(loc));
        return le;
    }

    private void setAttr(LivingEntity le, Attribute a, double v) {
        AttributeInstance ai = le.getAttribute(a);
        if (ai != null) ai.setBaseValue(v);
    }

    private void applyDef(LivingEntity le, BossDef d) {
        setAttr(le, Attribute.MAX_HEALTH, d.health);
        AttributeInstance hp = le.getAttribute(Attribute.MAX_HEALTH);
        le.setHealth(Math.min(d.health, hp != null ? hp.getValue() : d.health));
        if (d.damage > 0) setAttr(le, Attribute.ATTACK_DAMAGE, d.damage);
        AttributeInstance sp = le.getAttribute(Attribute.MOVEMENT_SPEED);
        if (sp != null && d.speedMult != 1.0) sp.setBaseValue(sp.getBaseValue() * d.speedMult);
        if (d.scale != 1.0) setAttr(le, Attribute.SCALE, d.scale);
        setAttr(le, Attribute.KNOCKBACK_RESISTANCE, 0.6);

        le.customName(Util.mm(d.name));
        le.setCustomNameVisible(true);
        le.setGlowing(d.glowing);
        le.setPersistent(true);
        le.setRemoveWhenFarAway(false);
        if (le instanceof Mob m) m.setCanPickupItems(false);
        le.getPersistentDataContainer().set(plugin.keyBoss, PersistentDataType.STRING, d.id);

        EntityEquipment eq = le.getEquipment();
        if (eq != null) {
            for (Map.Entry<EquipmentSlot, ItemStack> e : d.equipment.entrySet()) eq.setItem(e.getKey(), e.getValue().clone());
            for (EquipmentSlot s : SLOTS) eq.setDropChance(s, 0f);
        }

        le.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, PotionEffect.INFINITE_DURATION, 0, false, false));
        for (String part : d.effects.split(",")) {
            String[] p = part.trim().split(":");
            if (p[0].isEmpty()) continue;
            PotionEffectType t = Registry.EFFECT.get(NamespacedKey.minecraft(p[0].trim().toLowerCase()));
            if (t == null) continue;
            int lvl = p.length > 1 ? parseInt(p[1], 1) : 1;
            le.addPotionEffect(new PotionEffect(t, PotionEffect.INFINITE_DURATION, Math.max(0, lvl - 1), false, false));
        }
    }

    private static int parseInt(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    private Active register(LivingEntity le, BossDef d) {
        Active ab = new Active();
        ab.def = d;
        ab.id = le.getUniqueId();
        ab.spawned = System.currentTimeMillis();
        ab.world = le.getWorld().getName();
        ab.cx = le.getLocation().getBlockX();
        ab.cz = le.getLocation().getBlockZ();
        BossBar.Color col;
        try {
            col = BossBar.Color.valueOf(d.barColor.toUpperCase());
        } catch (Exception ex) {
            col = BossBar.Color.RED;
        }
        ab.bar = BossBar.bossBar(Util.mm(d.name), 1f, col, BossBar.Overlay.PROGRESS);
        active.put(ab.id, ab);
        return ab;
    }

    private void cleanup(Active ab, boolean removeEntity) {
        for (UUID u : ab.viewers) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) p.hideBossBar(ab.bar);
        }
        ab.viewers.clear();
        for (UUID m : ab.minions) {
            Entity en = Bukkit.getEntity(m);
            if (en != null) en.remove();
        }
        if (removeEntity) {
            Entity en = Bukkit.getEntity(ab.id);
            if (en != null) en.remove();
        }
        active.remove(ab.id);
    }

    public void killAll() {
        for (Active ab : new ArrayList<>(active.values())) cleanup(ab, true);
    }

    public void shutdown() {
        for (Active ab : new ArrayList<>(active.values())) {
            for (UUID u : ab.viewers) {
                Player p = Bukkit.getPlayer(u);
                if (p != null) p.hideBossBar(ab.bar);
            }
        }
    }

    // ------------------------------------------------------------ zdarzenia

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        Active ab = active.get(e.getEntity().getUniqueId());
        if (ab == null) return;
        Player attacker = null;
        if (e.getDamager() instanceof Player p) attacker = p;
        else if (e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player p) attacker = p;
        if (attacker != null) ab.dmg.merge(attacker.getUniqueId(), e.getFinalDamage(), Double::sum);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(EntityDeathEvent e) {
        LivingEntity v = e.getEntity();
        if (v instanceof Player) return;

        if (v.getPersistentDataContainer().has(plugin.keyMinion, PersistentDataType.STRING)) {
            e.getDrops().clear();
            e.setDroppedExp(0);
            return;
        }
        Active ab = active.get(v.getUniqueId());
        if (ab == null) return;
        BossDef d = ab.def;

        e.getDrops().clear();
        e.setDroppedExp(d.xp);
        e.getDrops().addAll(plugin.loot().roll(d.lootTable));

        // ranking obrażeń
        List<Map.Entry<UUID, Double>> ranking = new ArrayList<>(ab.dmg.entrySet());
        ranking.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        plugin.broadcast("<gold><bold>★ <reset>" + d.name + "<yellow> został pokonany!");
        int i = 1;
        for (Map.Entry<UUID, Double> en : ranking) {
            if (i > 3) break;
            Player p = Bukkit.getPlayer(en.getKey());
            String name = p != null ? plugin.invis().label(p) : plugin.stats().name(en.getKey());
            plugin.broadcast("<gray>  " + i + ". <white>" + name + " <gray>– " + Math.round(en.getValue()) + " obrażeń");
            i++;
        }
        double minDmg = d.health * 0.02;
        int team = 0;
        for (Map.Entry<UUID, Double> en : ranking) if (en.getValue() >= minDmg) team++;
        for (Map.Entry<UUID, Double> en : ranking) {
            Player p = Bukkit.getPlayer(en.getKey());
            if (p != null) {
                plugin.stats().add(p, "bosses", 1);
                if (en.getValue() >= minDmg) plugin.quests().onBossKill(p, d.id, team);
            }
        }
        plugin.logs().log("boss", "Boss " + Util.stripTags(d.name) + " pokonany. Top: "
                + (ranking.isEmpty() ? "-" : plugin.stats().name(ranking.get(0).getKey())));

        if (d.borderBlocks > 0) plugin.border().expand(d.borderBlocks, d.borderSeconds);
        cleanup(ab, false);
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        for (Entity en : e.getEntities()) {
            if (!(en instanceof LivingEntity le)) continue;
            String id = en.getPersistentDataContainer().get(plugin.keyBoss, PersistentDataType.STRING);
            if (id == null || active.containsKey(en.getUniqueId())) continue;
            BossDef d = defs.get(id);
            if (d == null) continue;
            register(le, d);
        }
    }

    // ------------------------------------------------------------ cykliczne

    public void tick() {
        FileConfiguration c = plugin.getConfig();
        long now = System.currentTimeMillis();

        if (c.getBoolean("bosses.schedule-enabled", false)) {
            long interval = c.getLong("bosses.interval-minutes", 120) * 60000L;
            if (interval > 0) {
                if (nextAt == 0) nextAt = now + interval;
                if (now >= nextAt) {
                    int min = c.getInt("bosses.min-players", 2);
                    int max = c.getInt("bosses.max-alive", 1);
                    if (Bukkit.getOnlinePlayers().size() >= min && active.size() < max && trySchedule(c)) nextAt = now + interval;
                    else nextAt = now + 60000L;
                }
            }
        }

        long despawn = c.getLong("bosses.despawn-minutes", 0) * 60000L;
        for (Active ab : new ArrayList<>(active.values())) {
            Entity en = Bukkit.getEntity(ab.id);
            if (!(en instanceof LivingEntity le) || !le.isValid()) {
                World w = Bukkit.getWorld(ab.world);
                if (w != null && w.isChunkLoaded(ab.cx >> 4, ab.cz >> 4)) cleanup(ab, false);
                continue;
            }
            ab.cx = le.getLocation().getBlockX();
            ab.cz = le.getLocation().getBlockZ();
            BossDef d = ab.def;

            if (despawn > 0 && now - ab.spawned >= despawn) {
                plugin.broadcast("<gray>Boss " + d.name + "<gray> uciekł.");
                plugin.logs().log("boss", "Boss " + Util.stripTags(d.name) + " uciekł (limit czasu)");
                cleanup(ab, true);
                continue;
            }

            // pasek życia
            AttributeInstance mh = le.getAttribute(Attribute.MAX_HEALTH);
            double max = mh != null ? mh.getValue() : d.health;
            ab.bar.progress((float) Math.max(0, Math.min(1, le.getHealth() / max)));
            double r2 = (double) d.barRadius * d.barRadius;
            for (Player p : Bukkit.getOnlinePlayers()) {
                boolean in = p.getWorld().equals(le.getWorld()) && p.getLocation().distanceSquared(le.getLocation()) <= r2;
                if (in && ab.viewers.add(p.getUniqueId())) p.showBossBar(ab.bar);
                else if (!in && ab.viewers.remove(p.getUniqueId())) p.hideBossBar(ab.bar);
            }

            // szał
            if (d.enrageHp > 0 && !ab.enraged && le.getHealth() / max * 100.0 <= d.enrageHp) {
                ab.enraged = true;
                le.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, PotionEffect.INFINITE_DURATION, 1, false, false));
                le.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, PotionEffect.INFINITE_DURATION, 1, false, false));
                plugin.broadcast("<red>" + d.name + "<red> wpada w szał!");
            }

            // pioruny
            if (d.lightningInterval > 0 && ++ab.ltCd >= d.lightningInterval) {
                ab.ltCd = 0;
                for (Player p : le.getWorld().getPlayers()) {
                    if (p.getGameMode() != GameMode.SURVIVAL && p.getGameMode() != GameMode.ADVENTURE) continue;
                    if (p.getLocation().distanceSquared(le.getLocation()) > 18 * 18) continue;
                    le.getWorld().strikeLightningEffect(p.getLocation());
                    p.damage(d.lightningDamage, le);
                }
            }

            // poplecznicy
            if (d.minionsInterval > 0 && ++ab.mnCd >= d.minionsInterval) {
                ab.mnCd = 0;
                ab.minions.removeIf(u -> {
                    Entity m = Bukkit.getEntity(u);
                    return m == null || !m.isValid();
                });
                ThreadLocalRandom rnd = ThreadLocalRandom.current();
                for (int i = 0; i < d.minionsCount && ab.minions.size() < 12; i++) {
                    Location l = le.getLocation().add(rnd.nextInt(-3, 4), 0, rnd.nextInt(-3, 4));
                    try {
                        Entity m = le.getWorld().spawnEntity(l, d.minionType);
                        m.getPersistentDataContainer().set(plugin.keyMinion, PersistentDataType.STRING, ab.id.toString());
                        ab.minions.add(m.getUniqueId());
                    } catch (Exception ignored) {
                    }
                }
            }
        }
    }

    /** Losuje bossa z puli harmonogramu i spawnuje go w losowym miejscu. */
    public boolean spawnRandom() {
        return trySchedule(plugin.getConfig());
    }

    private boolean trySchedule(FileConfiguration c) {
        List<BossDef> pool = new ArrayList<>();
        for (BossDef d : defs.values()) if (d.inSchedule) pool.add(d);
        if (pool.isEmpty()) return false;
        Location loc = LocationPicker.pick(plugin);
        if (loc == null) return false;
        BossDef d = pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
        String shown = LocationPicker.reveal(c.getString("bosses.reveal-mode", "APPROX"), loc, c.getInt("bosses.approx-radius", 200));
        return spawn(d, loc, shown) != null;
    }
}
