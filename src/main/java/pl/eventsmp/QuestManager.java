package pl.eventsmp;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

/** NPC (własne moby) i questy: zabijanie, kopanie, oddawanie przedmiotów, wizyta w miejscu. */
public class QuestManager implements Listener {

    public static final List<String> NPC_TYPES = List.of("VILLAGER", "WANDERING_TRADER", "IRON_GOLEM",
            "EVOKER", "VINDICATOR", "WITCH", "PILLAGER");

    public enum Status { AVAILABLE, ACTIVE, LOCKED, DONE, COOLDOWN, CLAIMABLE, COMMUNITY }

    public static class PlayerData {
        public final Map<String, Integer> active = new LinkedHashMap<>();
        public final Map<String, Long> done = new HashMap<>();
    }

    private final EventSmpPlugin plugin;
    private final YamlFile qFile, nFile, dFile;
    private final Map<String, QuestDef> quests = new LinkedHashMap<>();
    private final Map<String, NpcDef> npcs = new LinkedHashMap<>();
    private final Map<UUID, PlayerData> players = new HashMap<>();
    private final Map<String, UUID> npcEntities = new HashMap<>();

    public QuestManager(EventSmpPlugin plugin) {
        this.plugin = plugin;
        this.qFile = new YamlFile(plugin, "quests.yml");
        this.nFile = new YamlFile(plugin, "npcs.yml");
        this.dFile = new YamlFile(plugin, "quest-data.yml");
        load();
        loadData();
        loadCommunity();
    }

    // ================================================================ zapis / odczyt

    public void load() {
        qFile.load();
        nFile.load();
        quests.clear();
        npcs.clear();

        ConfigurationSection qs = qFile.get().getConfigurationSection("quests");
        if (qs != null) {
            for (String id : qs.getKeys(false)) {
                try {
                    ConfigurationSection c = qs.getConfigurationSection(id);
                    QuestDef q = new QuestDef(id);
                    q.enabled = c.getBoolean("enabled", true);
                    q.npc = c.getString("npc", "");
                    q.name = c.getString("name", q.name);
                    q.description = c.getString("description", "");
                    try {
                        q.type = QuestDef.Type.valueOf(c.getString("type", "KILL"));
                    } catch (IllegalArgumentException ignored) {
                    }
                    q.target = c.getString("target", "ANY");
                    q.amount = c.getInt("amount", 5);
                    q.world = c.getString("world", "");
                    q.vx = c.getInt("vx");
                    q.vy = c.getInt("vy");
                    q.vz = c.getInt("vz");
                    q.radius = c.getInt("radius", 10);
                    q.repeat = c.getString("repeat", "ONCE");
                    q.requires = c.getString("requires", "");
                    q.rewardXp = c.getInt("reward-xp");
                    q.rewardCurrency = c.getInt("reward-currency");
                    q.rewardCommand = c.getString("reward-command", "");
                    q.community = c.getBoolean("community", false);
                    q.minTeam = Math.max(1, c.getInt("min-team", 1));
                    for (String b : c.getStringList("reward-items")) {
                        ItemStack it = Util.fromB64(b);
                        if (it != null) q.rewardItems.add(it);
                    }
                    quests.put(id, q);
                } catch (Exception ex) {
                    plugin.getLogger().warning("Błąd questa " + id + ": " + ex.getMessage());
                }
            }
        }

        ConfigurationSection ns = nFile.get().getConfigurationSection("npcs");
        if (ns != null) {
            for (String id : ns.getKeys(false)) {
                try {
                    ConfigurationSection c = ns.getConfigurationSection(id);
                    NpcDef n = new NpcDef(id);
                    n.name = c.getString("name", n.name);
                    try {
                        n.type = EntityType.valueOf(c.getString("type", "VILLAGER"));
                    } catch (IllegalArgumentException ignored) {
                    }
                    n.world = c.getString("world", "world");
                    n.x = c.getDouble("x");
                    n.y = c.getDouble("y");
                    n.z = c.getDouble("z");
                    n.yaw = (float) c.getDouble("yaw");
                    n.dialog = new ArrayList<>(c.getStringList("dialog"));
                    n.particle = c.getString("particle", "NONE");
                    n.action = c.getString("action", "QUESTS");
                    npcs.put(id, n);
                } catch (Exception ex) {
                    plugin.getLogger().warning("Błąd NPC " + id + ": " + ex.getMessage());
                }
            }
        }
    }

    public void saveQuests() {
        YamlConfiguration y = qFile.get();
        y.set("quests", null);
        for (QuestDef q : quests.values()) {
            String p = "quests." + q.id + ".";
            y.set(p + "enabled", q.enabled);
            y.set(p + "npc", q.npc);
            y.set(p + "name", q.name);
            y.set(p + "description", q.description);
            y.set(p + "type", q.type.name());
            y.set(p + "target", q.target);
            y.set(p + "amount", q.amount);
            y.set(p + "world", q.world);
            y.set(p + "vx", q.vx);
            y.set(p + "vy", q.vy);
            y.set(p + "vz", q.vz);
            y.set(p + "radius", q.radius);
            y.set(p + "repeat", q.repeat);
            y.set(p + "requires", q.requires);
            y.set(p + "reward-xp", q.rewardXp);
            y.set(p + "reward-currency", q.rewardCurrency);
            y.set(p + "reward-command", q.rewardCommand);
            y.set(p + "community", q.community);
            y.set(p + "min-team", q.minTeam);
            List<String> items = new ArrayList<>();
            for (ItemStack it : q.rewardItems) items.add(Util.b64(it));
            y.set(p + "reward-items", items);
        }
        qFile.save();
    }

    public void saveNpcs() {
        YamlConfiguration y = nFile.get();
        y.set("npcs", null);
        for (NpcDef n : npcs.values()) {
            String p = "npcs." + n.id + ".";
            y.set(p + "name", n.name);
            y.set(p + "type", n.type.name());
            y.set(p + "world", n.world);
            y.set(p + "x", n.x);
            y.set(p + "y", n.y);
            y.set(p + "z", n.z);
            y.set(p + "yaw", n.yaw);
            y.set(p + "dialog", n.dialog);
            y.set(p + "particle", n.particle);
            y.set(p + "action", n.action);
        }
        nFile.save();
    }

    private void loadData() {
        ConfigurationSection ps = dFile.get().getConfigurationSection("players");
        if (ps == null) return;
        for (String u : ps.getKeys(false)) {
            try {
                PlayerData d = new PlayerData();
                ConfigurationSection a = ps.getConfigurationSection(u + ".active");
                if (a != null) for (String k : a.getKeys(false)) d.active.put(k, a.getInt(k));
                ConfigurationSection dn = ps.getConfigurationSection(u + ".done");
                if (dn != null) for (String k : dn.getKeys(false)) d.done.put(k, dn.getLong(k));
                players.put(UUID.fromString(u), d);
            } catch (Exception ignored) {
            }
        }
    }

    public void saveData() {
        YamlConfiguration y = dFile.get();
        y.set("players", null);
        for (Map.Entry<UUID, PlayerData> en : players.entrySet()) {
            PlayerData d = en.getValue();
            if (d.active.isEmpty() && d.done.isEmpty()) continue;
            String p = "players." + en.getKey() + ".";
            for (Map.Entry<String, Integer> a : d.active.entrySet()) y.set(p + "active." + a.getKey(), a.getValue());
            for (Map.Entry<String, Long> a : d.done.entrySet()) y.set(p + "done." + a.getKey(), a.getValue());
        }
        y.set("community", null);
        for (Map.Entry<String, Community> en : communities.entrySet()) {
            Community c = en.getValue();
            String base = "community." + en.getKey() + ".";
            y.set(base + "total", c.total);
            y.set(base + "completed", c.completedAt);
            y.set(base + "milestone", c.milestone);
            for (Map.Entry<UUID, Integer> pl : c.players.entrySet()) y.set(base + "players." + pl.getKey(), pl.getValue());
            List<String> cl = new ArrayList<>();
            for (UUID u : c.claimed) cl.add(u.toString());
            y.set(base + "claimed", cl);
        }
        dFile.save();
    }

    private void loadCommunity() {
        ConfigurationSection cs = dFile.get().getConfigurationSection("community");
        if (cs == null) return;
        for (String id : cs.getKeys(false)) {
            try {
                Community c = new Community();
                c.total = cs.getInt(id + ".total");
                c.completedAt = cs.getLong(id + ".completed");
                c.milestone = cs.getInt(id + ".milestone");
                ConfigurationSection pl = cs.getConfigurationSection(id + ".players");
                if (pl != null) for (String k : pl.getKeys(false)) c.players.put(UUID.fromString(k), pl.getInt(k));
                for (String u : cs.getStringList(id + ".claimed")) c.claimed.add(UUID.fromString(u));
                communities.put(id, c);
            } catch (Exception ignored) {
            }
        }
    }

    // ================================================================ API: definicje

    public Collection<QuestDef> quests() { return quests.values(); }
    public Collection<NpcDef> npcs() { return npcs.values(); }
    public QuestDef quest(String id) { return id == null ? null : quests.get(id); }
    public NpcDef npc(String id) { return id == null ? null : npcs.get(id); }

    public List<QuestDef> questsOf(String npcId) {
        List<QuestDef> out = new ArrayList<>();
        for (QuestDef q : quests.values()) if (q.enabled && q.npc.equals(npcId)) out.add(q);
        return out;
    }

    public QuestDef createQuest(String id, String npcId) {
        QuestDef q = new QuestDef(id);
        q.npc = npcId == null ? "" : npcId;
        quests.put(id, q);
        saveQuests();
        return q;
    }

    public void removeQuest(String id) {
        quests.remove(id);
        saveQuests();
    }

    public NpcDef createNpc(String id, Location loc) {
        NpcDef n = new NpcDef(id);
        n.world = loc.getWorld().getName();
        n.x = loc.getX();
        n.y = loc.getY();
        n.z = loc.getZ();
        n.yaw = loc.getYaw() + 180f;
        n.dialog.add("<gray>Witaj, podróżniku! Mam dla Ciebie zadania.");
        npcs.put(id, n);
        saveNpcs();
        respawnNpc(n);
        return n;
    }

    public void removeNpc(String id) {
        UUID u = npcEntities.remove(id);
        if (u != null) {
            Entity en = Bukkit.getEntity(u);
            if (en != null) en.remove();
        }
        npcs.remove(id);
        saveNpcs();
    }

    public void moveNpc(NpcDef n, Location loc) {
        n.world = loc.getWorld().getName();
        n.x = loc.getX();
        n.y = loc.getY();
        n.z = loc.getZ();
        n.yaw = loc.getYaw() + 180f;
        saveNpcs();
        respawnNpc(n);
    }

    // ================================================================ NPC jako encje

    private LivingEntity spawnNpc(NpcDef n) {
        World w = Bukkit.getWorld(n.world);
        if (w == null) return null;
        try {
            Entity en = w.spawnEntity(new Location(w, n.x, n.y, n.z, n.yaw, 0), n.type);
            if (!(en instanceof LivingEntity le)) {
                en.remove();
                return null;
            }
            le.setAI(false);
            le.setInvulnerable(true);
            le.setSilent(true);
            le.setCollidable(false);
            le.setPersistent(true);
            le.setRemoveWhenFarAway(false);
            le.setCanPickupItems(false);
            le.customName(Util.mm(n.name));
            le.setCustomNameVisible(true);
            le.getPersistentDataContainer().set(plugin.keyNpc, PersistentDataType.STRING, n.id);
            return le;
        } catch (Exception ex) {
            plugin.getLogger().warning("Nie udało się zrespić NPC " + n.id + ": " + ex.getMessage());
            return null;
        }
    }

    /** Usuwa i tworzy NPC od nowa (po zmianie nazwy, typu, pozycji). */
    public void respawnNpc(NpcDef n) {
        UUID u = npcEntities.remove(n.id);
        if (u != null) {
            Entity en = Bukkit.getEntity(u);
            if (en != null) en.remove();
        }
        World w = Bukkit.getWorld(n.world);
        if (w == null) return;
        w.getChunkAt((int) Math.floor(n.x) >> 4, (int) Math.floor(n.z) >> 4); // załaduj chunk
        LivingEntity le = spawnNpc(n);
        if (le != null) npcEntities.put(n.id, le.getUniqueId());
    }

    private void ensureNpcs() {
        for (NpcDef n : npcs.values()) {
            World w = Bukkit.getWorld(n.world);
            if (w == null) continue;
            if (!w.isChunkLoaded((int) Math.floor(n.x) >> 4, (int) Math.floor(n.z) >> 4)) continue;
            UUID id = npcEntities.get(n.id);
            Entity en = id == null ? null : Bukkit.getEntity(id);
            if (en != null && en.isValid()) continue;

            Location loc = new Location(w, n.x, n.y, n.z);
            Entity found = null;
            for (Entity c : w.getNearbyEntities(loc, 3, 3, 3)) {
                if (n.id.equals(c.getPersistentDataContainer().get(plugin.keyNpc, PersistentDataType.STRING))) {
                    found = c;
                    break;
                }
            }
            if (found != null) {
                npcEntities.put(n.id, found.getUniqueId());
                continue;
            }
            LivingEntity le = spawnNpc(n);
            if (le != null) npcEntities.put(n.id, le.getUniqueId());
        }
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        for (Entity en : e.getEntities()) {
            String id = en.getPersistentDataContainer().get(plugin.keyNpc, PersistentDataType.STRING);
            if (id == null) continue;
            if (!npcs.containsKey(id)) {
                en.remove();
                continue;
            }
            UUID cur = npcEntities.get(id);
            if (cur != null && !cur.equals(en.getUniqueId())) {
                Entity other = Bukkit.getEntity(cur);
                if (other != null && other.isValid()) {
                    en.remove(); // duplikat
                    continue;
                }
            }
            npcEntities.put(id, en.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEntityEvent e) {
        String id = e.getRightClicked().getPersistentDataContainer().get(plugin.keyNpc, PersistentDataType.STRING);
        if (id == null) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) return;
        NpcDef n = npcs.get(id);
        if (n == null) return;
        Player p = e.getPlayer();
        if (!n.dialog.isEmpty()) {
            String line = n.dialog.get(ThreadLocalRandom.current().nextInt(n.dialog.size()));
            p.sendMessage(EventSmpPlugin.MM.deserialize(n.name + "<dark_gray>: " + line));
        }
        switch (n.action == null ? "QUESTS" : n.action) {
            case "SHOP" -> plugin.shop().open(p);
            case "FUND" -> plugin.fund().open(p);
            default -> new NpcQuestGui(plugin, p, n).open();
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onNpcDamage(EntityDamageEvent e) {
        if (e.getCause() == EntityDamageEvent.DamageCause.VOID) return;
        if (e.getEntity().getPersistentDataContainer().has(plugin.keyNpc, PersistentDataType.STRING)) e.setCancelled(true);
    }

    // ================================================================ postęp graczy

    public PlayerData data(Player p) {
        return players.computeIfAbsent(p.getUniqueId(), x -> new PlayerData());
    }

    private static long repeatMs(QuestDef q) {
        return switch (q.repeat) {
            case "DAILY" -> 86400000L;
            case "WEEKLY" -> 604800000L;
            case "ALWAYS" -> 0L;
            default -> Long.MAX_VALUE;
        };
    }

    public int have(Player p, QuestDef q) {
        Material m = Material.matchMaterial(q.target);
        if (m == null) return 0;
        int n = 0;
        for (ItemStack s : p.getInventory().getStorageContents())
            if (s != null && s.getType() == m && !s.hasItemMeta()) n += s.getAmount();
        return n;
    }

    public int progressOf(Player p, QuestDef q) {
        PlayerData d = data(p);
        if (q.type == QuestDef.Type.DELIVER) return Math.min(q.amount, have(p, q));
        return Math.min(q.amount, d.active.getOrDefault(q.id, 0));
    }

    public boolean ready(Player p, QuestDef q) {
        return progressOf(p, q) >= q.amount;
    }

    public Status status(Player p, QuestDef q) {
        PlayerData d = data(p);
        if (!q.requires.isEmpty() && !d.done.containsKey(q.requires)) return Status.LOCKED;
        if (q.community) return communityStatus(p, q);
        if (d.active.containsKey(q.id)) return Status.ACTIVE;
        Long last = d.done.get(q.id);
        if (last != null) {
            long rep = repeatMs(q);
            if (rep == Long.MAX_VALUE) return Status.DONE;
            if (System.currentTimeMillis() - last < rep) return Status.COOLDOWN;
        }
        return Status.AVAILABLE;
    }

    public void accept(Player p, QuestDef q) {
        if (status(p, q) != Status.AVAILABLE) return;
        int max = plugin.getConfig().getInt("quests.max-active", 5);
        if (data(p).active.size() >= max) {
            plugin.send(p, "<red>Masz już maksymalną liczbę aktywnych questów (" + max + ").");
            return;
        }
        data(p).active.put(q.id, 0);
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
        plugin.send(p, "<green>Przyjąłeś quest: <white>" + q.name);
        plugin.send(p, "<gray>Cel: <white>" + objective(q));
    }

    public void abandon(Player p, QuestDef q) {
        if (data(p).active.remove(q.id) != null) plugin.send(p, "<yellow>Porzuciłeś quest: <white>" + q.name);
    }

    public void turnIn(Player p, QuestDef q) {
        if (q.community) {
            communityClick(p, q);
            return;
        }
        PlayerData d = data(p);
        if (!d.active.containsKey(q.id)) return;
        if (!ready(p, q)) {
            plugin.send(p, "<red>Jeszcze nie wykonałeś tego zadania.");
            return;
        }
        if (q.type == QuestDef.Type.DELIVER) {
            Material m = Material.matchMaterial(q.target);
            int left = q.amount;
            ItemStack[] cont = p.getInventory().getStorageContents();
            for (int i = 0; i < cont.length && left > 0; i++) {
                ItemStack s = cont[i];
                if (s == null || s.getType() != m || s.hasItemMeta()) continue;
                int t = Math.min(left, s.getAmount());
                left -= t;
                if (t >= s.getAmount()) cont[i] = null;
                else s.setAmount(s.getAmount() - t);
            }
            p.getInventory().setStorageContents(cont);
        }
        for (ItemStack it : q.rewardItems) Util.give(p, it.clone());
        if (q.rewardXp > 0) p.giveExp(q.rewardXp);
        if (q.rewardCurrency > 0) plugin.bounty().giveCurrency(p, q.rewardCurrency);
        if (!q.rewardCommand.isBlank())
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), q.rewardCommand.replace("{player}", p.getName()));

        d.active.remove(q.id);
        d.done.put(q.id, System.currentTimeMillis());
        plugin.stats().add(p, "quests", 1);
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
        plugin.send(p, "<green>Ukończyłeś quest: <white>" + q.name + "<green>! Nagroda odebrana.");
        plugin.logs().log("quest", p.getName() + " ukończył quest " + Util.stripTags(q.name));
    }

    // ================================================================ wspólne cele (cała wioska)

    private static class Community {
        int total;
        int milestone;
        long completedAt;
        final Map<UUID, Integer> players = new HashMap<>();
        final Set<UUID> claimed = new HashSet<>();
    }

    private final Map<String, Community> communities = new HashMap<>();

    private int cap(QuestDef q) {
        return (int) Math.ceil(q.amount / (double) Math.max(1, q.minTeam));
    }

    private Community comm(QuestDef q) {
        Community c = communities.computeIfAbsent(q.id, x -> new Community());
        long rep = repeatMs(q);
        if (rep != Long.MAX_VALUE) {
            rep = Math.max(rep, 3600000L);
            if (c.completedAt > 0 && System.currentTimeMillis() - c.completedAt >= rep) {
                c.total = 0;
                c.milestone = 0;
                c.completedAt = 0;
                c.players.clear();
                c.claimed.clear();
            }
        }
        return c;
    }

    private Status communityStatus(Player p, QuestDef q) {
        Community c = comm(q);
        if (c.completedAt > 0) {
            boolean contributed = c.players.getOrDefault(p.getUniqueId(), 0) > 0;
            if (contributed && !c.claimed.contains(p.getUniqueId())) return Status.CLAIMABLE;
            return repeatMs(q) == Long.MAX_VALUE ? Status.DONE : Status.COOLDOWN;
        }
        return Status.COMMUNITY;
    }

    private void contribute(Player p, QuestDef q, int n) {
        Community c = comm(q);
        if (c.completedAt > 0) return;
        UUID u = p.getUniqueId();
        int mine = c.players.getOrDefault(u, 0);
        int room = Math.min(cap(q) - mine, q.amount - c.total);
        if (room <= 0) {
            p.sendActionBar(Util.mm("<yellow>" + q.name + ": <gray>Twój limit wkładu (" + cap(q) + ") wyczerpany – resztę muszą zrobić inni!"));
            return;
        }
        int add = Math.min(n, room);
        c.players.merge(u, add, Integer::sum);
        c.total += add;
        p.sendActionBar(Util.mm("<aqua>" + q.name + ": <white>" + c.total + "/" + q.amount
                + " <gray>(Twój wkład " + (mine + add) + "/" + cap(q) + ")"));
        checkProgress(q, c);
    }

    private void checkProgress(QuestDef q, Community c) {
        if (c.total >= q.amount && c.completedAt == 0) {
            c.completedAt = System.currentTimeMillis();
            plugin.broadcast("<aqua>★ Wspólny cel osiągnięty: <white>" + q.name + "<aqua>! Uczestnicy odbierają nagrody u NPC.");
            plugin.logs().log("quest", "Wspólny cel ukończony: " + Util.stripTags(q.name) + " (" + c.players.size() + " uczestników)");
            return;
        }
        int percent = (int) (c.total * 100L / Math.max(1, q.amount));
        int ms = percent >= 75 ? 75 : percent >= 50 ? 50 : percent >= 25 ? 25 : 0;
        if (ms > c.milestone) {
            c.milestone = ms;
            plugin.broadcast("<aqua>Wspólny cel <white>" + q.name + "<aqua>: <white>" + ms + "%<aqua> (" + c.total + "/" + q.amount + ")");
        }
    }

    public void communityClick(Player p, QuestDef q) {
        Status st = status(p, q);
        Community c = comm(q);
        if (st == Status.CLAIMABLE) {
            giveRewards(p, q);
            c.claimed.add(p.getUniqueId());
            plugin.stats().add(p, "quests", 1);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
            plugin.send(p, "<green>Odebrałeś nagrodę za wspólny cel: <white>" + q.name);
            plugin.logs().log("quest", p.getName() + " odebrał nagrodę za wspólny cel " + Util.stripTags(q.name));
        } else if (st == Status.COMMUNITY) {
            if (q.type == QuestDef.Type.DELIVER) deposit(p, q, c);
            else plugin.send(p, "<gray>To wspólny cel – postęp liczy się automatycznie (zabijanie / kopanie). Pracujcie razem!");
        }
    }

    private void deposit(Player p, QuestDef q, Community c) {
        Material m = Material.matchMaterial(q.target);
        if (m == null) return;
        UUID u = p.getUniqueId();
        int mine = c.players.getOrDefault(u, 0);
        int room = Math.min(cap(q) - mine, q.amount - c.total);
        if (room <= 0) {
            plugin.send(p, "<yellow>Wniosłeś już maksymalny wkład (" + cap(q) + "). Resztę muszą dołożyć inni!");
            return;
        }
        int n = Math.min(have(p, q), room);
        if (n <= 0) {
            plugin.send(p, "<red>Nie masz przedmiotów potrzebnych do tego celu.");
            return;
        }
        int left = n;
        ItemStack[] cont = p.getInventory().getStorageContents();
        for (int i = 0; i < cont.length && left > 0; i++) {
            ItemStack s = cont[i];
            if (s == null || s.getType() != m || s.hasItemMeta()) continue;
            int t = Math.min(left, s.getAmount());
            left -= t;
            if (t >= s.getAmount()) cont[i] = null;
            else s.setAmount(s.getAmount() - t);
        }
        p.getInventory().setStorageContents(cont);
        c.players.merge(u, n, Integer::sum);
        c.total += n;
        plugin.send(p, "<green>Wpłacono <white>" + n + "x " + m.name() + "<green>. Wspólny postęp: <white>" + c.total + "/" + q.amount);
        checkProgress(q, c);
    }

    private void giveRewards(Player p, QuestDef q) {
        for (ItemStack it : q.rewardItems) Util.give(p, it.clone());
        if (q.rewardXp > 0) p.giveExp(q.rewardXp);
        if (q.rewardCurrency > 0) plugin.bounty().giveCurrency(p, q.rewardCurrency);
        if (!q.rewardCommand.isBlank())
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), q.rewardCommand.replace("{player}", p.getName()));
    }

    private void progress(Player p, QuestDef.Type type, Predicate<QuestDef> match, int n) {
        if (type != QuestDef.Type.DELIVER && type != QuestDef.Type.VISIT) {
            for (QuestDef cq : quests.values()) {
                if (!cq.community || !cq.enabled || cq.type != type || !match.test(cq)) continue;
                if (!cq.requires.isEmpty() && !data(p).done.containsKey(cq.requires)) continue;
                contribute(p, cq, n);
            }
        }
        PlayerData d = players.get(p.getUniqueId());
        if (d == null || d.active.isEmpty()) return;
        for (Map.Entry<String, Integer> en : new ArrayList<>(d.active.entrySet())) {
            QuestDef q = quests.get(en.getKey());
            if (q == null || q.community || q.type != type || !match.test(q)) continue;
            if (en.getValue() >= q.amount) continue;
            int now = Math.min(q.amount, en.getValue() + n);
            d.active.put(q.id, now);
            if (now >= q.amount) {
                p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.5f);
                plugin.send(p, "<green>Quest wykonany: <white>" + q.name + "<green>! Wróć do NPC po nagrodę.");
            } else {
                p.sendActionBar(Util.mm("<yellow>" + q.name + ": <white>" + now + "/" + q.amount));
            }
        }
    }

    public void onBossKill(Player p, String bossId) {
        onBossKill(p, bossId, 1);
    }

    /** team = ilu graczy realnie uczestniczyło w zabiciu bossa. */
    public void onBossKill(Player p, String bossId, int team) {
        progress(p, QuestDef.Type.KILL_BOSS,
                q -> (q.target.equalsIgnoreCase("ANY") || q.target.equalsIgnoreCase(bossId)) && team >= q.minTeam, 1);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onMobDeath(EntityDeathEvent e) {
        LivingEntity v = e.getEntity();
        if (v instanceof Player) return;
        Player k = v.getKiller();
        if (k == null) return;
        if (v.getPersistentDataContainer().has(plugin.keyMinion, PersistentDataType.STRING)) return;
        String type = v.getType().name();
        progress(k, QuestDef.Type.KILL, q -> q.target.equalsIgnoreCase("ANY") || q.target.equalsIgnoreCase(type), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerDeath(PlayerDeathEvent e) {
        Player k = e.getEntity().getKiller();
        if (k != null && !k.equals(e.getEntity())) progress(k, QuestDef.Type.KILL_PLAYER, q -> true, 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (p.getGameMode() == GameMode.CREATIVE) return;
        Material m = e.getBlock().getType();
        progress(p, QuestDef.Type.MINE, q -> mineMatch(q.target, m), 1);
    }

    private static boolean mineMatch(String target, Material m) {
        return switch (target.toUpperCase()) {
            case "ANY" -> true;
            case "ORES" -> m.name().endsWith("_ORE") || m == Material.ANCIENT_DEBRIS;
            case "LOGS" -> Tag.LOGS.isTagged(m);
            default -> target.equalsIgnoreCase(m.name());
        };
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        saveData();
    }

    // ================================================================ cykliczne

    public void tick(int t) {
        if (t % 5 == 0) ensureNpcs();
        if (t % 2 == 0) {
            visitCheck();
            particles();
        }
    }

    private void particles() {
        for (NpcDef n : npcs.values()) {
            if (n.particle == null || n.particle.equals("NONE")) continue;
            UUID id = npcEntities.get(n.id);
            if (id == null) continue;
            Entity en = Bukkit.getEntity(id);
            if (en == null || !en.isValid()) continue;
            try {
                Particle p = Particle.valueOf(n.particle);
                en.getWorld().spawnParticle(p, en.getLocation().add(0, 1.2, 0), 4, 0.5, 0.8, 0.5, 0.01);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private void visitCheck() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            PlayerData d = players.get(p.getUniqueId());
            if (d == null || d.active.isEmpty()) continue;
            for (Map.Entry<String, Integer> en : new ArrayList<>(d.active.entrySet())) {
                QuestDef q = quests.get(en.getKey());
                if (q == null || q.type != QuestDef.Type.VISIT || en.getValue() >= q.amount) continue;
                if (!p.getWorld().getName().equals(q.world)) continue;
                double r2 = (double) q.radius * q.radius;
                Location target = new Location(p.getWorld(), q.vx, q.vy, q.vz);
                if (p.getLocation().distanceSquared(target) <= r2) {
                    if (q.minTeam > 1) {
                        int near = 0;
                        for (Player o : p.getWorld().getPlayers()) if (o.getLocation().distanceSquared(target) <= r2) near++;
                        if (near < q.minTeam) {
                            p.sendActionBar(Util.mm("<yellow>Do celu musicie dotrzeć razem – brakuje jeszcze " + (q.minTeam - near) + " os."));
                            continue;
                        }
                    }
                    d.active.put(q.id, q.amount);
                    p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.5f);
                    plugin.send(p, "<green>Dotarłeś do celu: <white>" + q.name + "<green>! Wróć do NPC po nagrodę.");
                }
            }
        }
    }

    // ================================================================ teksty i ikony

    public String objective(QuestDef q) {
        String base = baseObjective(q);
        if (q.community) return "Wspólny cel (min. " + Math.max(1, q.minTeam) + " os.): " + base;
        if (q.minTeam > 1) return base + " – razem, w co najmniej " + q.minTeam + " osób";
        return base;
    }

    private String baseObjective(QuestDef q) {
        return switch (q.type) {
            case KILL -> "Zabij " + q.amount + "x " + (q.target.equalsIgnoreCase("ANY") ? "dowolnych mobów" : q.target);
            case KILL_PLAYER -> "Zabij graczy: " + q.amount;
            case KILL_BOSS -> "Pokonaj bossa " + (q.target.equalsIgnoreCase("ANY") ? "(dowolnego)" : q.target) + ": " + q.amount + "x";
            case MINE -> "Wykop " + q.amount + " bloków (" + q.target + ")";
            case DELIVER -> "Oddaj NPC: " + q.amount + "x " + q.target;
            case VISIT -> "Dotrzyj do " + q.vx + ", " + q.vy + ", " + q.vz + " (" + q.world + ")";
        };
    }

    private String itemName(ItemStack it) {
        if (it.hasItemMeta() && it.getItemMeta().hasDisplayName())
            return PlainTextComponentSerializer.plainText().serialize(it.getItemMeta().displayName());
        return it.getType().name();
    }

    public List<String> rewardLines(QuestDef q) {
        List<String> out = new ArrayList<>();
        for (ItemStack it : q.rewardItems) out.add("<gray>  • <white>" + it.getAmount() + "x " + itemName(it));
        if (q.rewardCurrency > 0) out.add("<gray>  • <white>" + q.rewardCurrency + "x " + plugin.bounty().currency().name());
        if (q.rewardXp > 0) out.add("<gray>  • <white>" + q.rewardXp + " XP");
        if (out.isEmpty()) out.add("<gray>  (brak)");
        return out;
    }

    private static Material iconFor(QuestDef.Type t) {
        return switch (t) {
            case KILL -> Material.IRON_SWORD;
            case KILL_PLAYER -> Material.DIAMOND_SWORD;
            case KILL_BOSS -> Material.WITHER_SKELETON_SKULL;
            case MINE -> Material.IRON_PICKAXE;
            case DELIVER -> Material.CHEST;
            case VISIT -> Material.COMPASS;
        };
    }

    private void communityLines(Player p, QuestDef q, List<String> lore) {
        Community c = comm(q);
        lore.add("<aqua>Wspólny postęp: <white>" + c.total + "/" + q.amount);
        lore.add("<gray>Twój wkład: <white>" + c.players.getOrDefault(p.getUniqueId(), 0) + "/" + cap(q));
        lore.add("<gray>Uczestników: <white>" + c.players.size() + " <gray>(min. " + Math.max(1, q.minTeam) + ")");
    }

    public ItemStack icon(Player p, QuestDef q, boolean journal) {
        Status st = status(p, q);
        String color = switch (st) {
            case AVAILABLE -> "<green>";
            case ACTIVE -> "<yellow>";
            case LOCKED -> "<red>";
            case CLAIMABLE -> "<green>";
            case COMMUNITY -> "<aqua>";
            default -> "<gray>";
        };
        List<String> lore = new ArrayList<>();
        if (!q.description.isBlank()) lore.add("<gray>" + q.description);
        lore.add("");
        lore.add("<gray>Cel: <white>" + objective(q));
        lore.add("<gray>Nagroda:");
        lore.addAll(rewardLines(q));
        lore.add("");
        switch (st) {
            case AVAILABLE -> lore.add("<green>▶ Kliknij, aby przyjąć");
            case ACTIVE -> {
                int pr = progressOf(p, q);
                lore.add("<yellow>Postęp: <white>" + pr + "/" + q.amount);
                if (journal) lore.add("<red>Shift+PPM: porzuć quest");
                else if (ready(p, q)) lore.add("<green>▶ Kliknij, aby oddać i odebrać nagrodę");
            }
            case LOCKED -> {
                QuestDef req = quests.get(q.requires);
                lore.add("<red>Wymaga ukończenia: <white>" + (req != null ? req.name : q.requires));
            }
            case COMMUNITY -> {
                communityLines(p, q, lore);
                if (q.type == QuestDef.Type.DELIVER) lore.add("<green>▶ Kliknij, aby wpłacić przedmioty");
                else lore.add("<gray>Postęp liczy się automatycznie – działajcie razem!");
            }
            case CLAIMABLE -> {
                communityLines(p, q, lore);
                lore.add("<green>▶ Kliknij, aby odebrać nagrodę za wspólny cel");
            }
            case DONE -> lore.add("<gray>✔ Ukończone");
            case COOLDOWN -> {
                Long last = data(p).done.get(q.id);
                long left = last == null ? 0 : (last + repeatMs(q) - System.currentTimeMillis()) / 1000;
                if (q.community) {
                    Community cc = comm(q);
                    left = (cc.completedAt + Math.max(repeatMs(q), 3600000L) - System.currentTimeMillis()) / 1000;
                }
                lore.add("<gray>Dostępny ponownie za <white>" + Util.dur(left));
            }
        }
        Material m = st == Status.LOCKED ? Material.BARRIER : iconFor(q.type);
        return AdminGui.icon(m, color + "<bold>" + q.name, lore.toArray(new String[0]));
    }
}
