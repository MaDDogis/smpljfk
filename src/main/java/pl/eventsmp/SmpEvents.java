package pl.eventsmp;

import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Gotowe, cykliczne eventy serwerowe (styl StrengthSMP). Jeden event naraz.
 * Wszystko ustawiane w panelu: /esmp admin -> Eventy cykliczne.
 */
public class SmpEvents implements Listener {

    public enum Kind {
        BLOOD_MOON("blood-moon", "Krwawy Księżyc", Material.REDSTONE),
        DIAMOND_RUSH("diamond-rush", "Diamentowa Gorączka", Material.DIAMOND_PICKAXE),
        XP_HOUR("xp-hour", "Godzina Doświadczenia", Material.EXPERIENCE_BOTTLE),
        KOTH("koth", "Wzgórze Króla", Material.GOLDEN_HELMET),
        AIRDROP_STORM("airdrop-storm", "Burza Zrzutów", Material.BEACON),
        BOSS_RAID("boss-raid", "Najazd Bossa", Material.WITHER_SKELETON_SKULL),
        FUGITIVE("fugitive", "Polowanie na Zbiega", Material.TARGET),
        METEORS("meteors", "Deszcz Meteorów", Material.FIRE_CHARGE),
        TREASURE("treasure-hunt", "Polowanie na Skarb", Material.FILLED_MAP),
        RACE("race", "Wielki Wyścig", Material.IRON_BOOTS),
        CHAOS("chaos", "Chaos", Material.DRAGON_BREATH);

        public final String key, label;
        public final Material icon;

        Kind(String key, String label, Material icon) {
            this.key = key;
            this.label = label;
            this.icon = icon;
        }

        public static Kind of(String s) {
            for (Kind k : values()) if (k.key.equalsIgnoreCase(s) || k.name().equalsIgnoreCase(s)) return k;
            return null;
        }
    }

    private final EventSmpPlugin plugin;

    private Kind pending;
    private long pendingAt;
    private Kind active;
    private long startedAt, endAt, nextAt;
    private BossBar bar;
    private final Map<UUID, Integer> score = new HashMap<>();
    private final Map<UUID, String> scoreNames = new HashMap<>();

    // KOTH
    private Location zone;
    private final Map<UUID, Integer> capture = new HashMap<>();
    // Burza zrzutów
    private int stormDropped;
    private long stormLast;
    // Najazd bossa
    private boolean raidSeen;
    // Zbieg
    private UUID fugitive;
    private long fugPing;
    // Meteory
    private long meteorLast;
    // Skarb
    private Location treasure;
    private int treasureStage;
    private long treasureLast;
    // Wyścig
    private Location raceTarget;
    // Chaos
    private long chaosLast;

    public SmpEvents(EventSmpPlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------ konfiguracja

    private String p(Kind k, String field) {
        return "events." + k.key + "." + field;
    }

    private FileConfiguration c() {
        return plugin.getConfig();
    }

    public Kind active() { return active; }
    public Kind pendingKind() { return pending; }

    // ------------------------------------------------------------ sterowanie

    /** Wybiera losowy event ważony ustawieniami. Zwraca null, gdy nic się nie nadaje. */
    private Kind pickRandom() {
        int online = Bukkit.getOnlinePlayers().size();
        Map<Kind, Integer> pool = new LinkedHashMap<>();
        int total = 0;
        for (Kind k : Kind.values()) {
            if (!c().getBoolean(p(k, "enabled"), true)) continue;
            int w = c().getInt(p(k, "weight"), 10);
            if (w <= 0) continue;
            if (online < c().getInt(p(k, "min-players"), 1)) continue;
            if (k == Kind.BOSS_RAID && plugin.bosses().aliveCount() > 0) continue;
            pool.put(k, w);
            total += w;
        }
        if (total <= 0) return null;
        int r = ThreadLocalRandom.current().nextInt(total);
        for (Map.Entry<Kind, Integer> e : pool.entrySet()) {
            r -= e.getValue();
            if (r < 0) return e.getKey();
        }
        return null;
    }

    /** Zapowiada event i startuje go po czasie ostrzeżenia. force = pomija warunki (komenda admina). */
    public boolean announce(Kind k, boolean force) {
        if (active != null || pending != null) return false;
        if (!force && Bukkit.getOnlinePlayers().isEmpty()) return false;
        int warn = c().getInt("events.warning-seconds", 30);
        if (warn <= 0) {
            boolean ok = begin(k);
            if (!ok) nextAt = System.currentTimeMillis() + 60000L;
            return ok;
        }
        pending = k;
        pendingAt = System.currentTimeMillis() + warn * 1000L;
        plugin.broadcast("<gold><bold>✦ EVENT ✦ <yellow>Za <white>" + warn + " s<yellow> startuje: <white>" + k.label + "<yellow>!");
        for (Player pl : Bukkit.getOnlinePlayers()) pl.playSound(pl.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 0.8f);
        return true;
    }

    private boolean begin(Kind k) {
        pending = null;
        score.clear();
        scoreNames.clear();
        capture.clear();
        zone = null;
        stormDropped = 0;
        stormLast = 0;
        raidSeen = false;
        fugitive = null;
        fugPing = 0;
        meteorLast = 0;
        treasure = null;
        treasureStage = 0;
        treasureLast = 0;
        raceTarget = null;
        chaosLast = 0;

        long now = System.currentTimeMillis();
        int mins = Math.max(1, c().getInt(p(k, "duration-minutes"), 10));
        World w = plugin.border().world();

        switch (k) {
            case BLOOD_MOON -> {
                if (w != null) w.setTime(13500);
                plugin.broadcast("<dark_red><bold>☾ KRWAWY KSIĘŻYC ☾ <red>Potwory są silniejsze o <white>"
                        + pct(c().getDouble(p(k, "damage-multiplier"), 1.4)) + "<red>, ale z każdego może wypaść diament. Zabijaj!");
            }
            case DIAMOND_RUSH -> plugin.broadcast("<aqua><bold>◆ DIAMENTOWA GORĄCZKA ◆ <yellow>Rudy diamentu dają <white>x"
                    + c().getInt(p(k, "multiplier"), 2) + "<yellow> diamentów! Do kilofów!");
            case XP_HOUR -> plugin.broadcast("<green><bold>✦ GODZINA DOŚWIADCZENIA ✦ <yellow>Potwory dają <white>x"
                    + Util.num(c().getDouble(p(k, "multiplier"), 2)) + "<yellow> doświadczenia!");
            case KOTH -> {
                Location loc = LocationPicker.pick(plugin);
                if (loc == null) {
                    plugin.broadcast("<gray>Nie udało się wylosować miejsca – event odwołany.");
                    return false;
                }
                zone = loc.clone().add(0.5, 0, 0.5);
                String where = LocationPicker.reveal(c().getString(p(k, "reveal-mode"), "EXACT"), loc, c().getInt(p(k, "approx-radius"), 100));
                plugin.broadcast("<gold><bold>♛ WZGÓRZE KRÓLA ♛ <yellow>Stań sam w strefie " + where
                        + "<yellow> na <white>" + c().getInt(p(k, "capture-seconds"), 90) + " s<yellow>, by zdobyć <aqua>"
                        + c().getInt(p(k, "reward"), 24) + " diamentów<yellow>. Gdy ktoś wejdzie – licznik staje!");
            }
            case AIRDROP_STORM -> plugin.broadcast("<gold><bold>✦ BURZA ZRZUTÓW ✦ <yellow>Z nieba spadnie <white>"
                    + c().getInt(p(k, "drops"), 3) + "<yellow> airdropów jeden po drugim!");
            case BOSS_RAID -> {
                if (plugin.bosses().aliveCount() > 0 || !plugin.bosses().spawnRandom()) {
                    plugin.broadcast("<gray>Najazd bossa odwołany – brak bossa w puli albo miejsca.");
                    return false;
                }
                plugin.broadcast("<dark_purple><bold>☠ NAJAZD BOSSA ☠ <light_purple>Pokonajcie go razem – nagrody dla wszystkich, którzy zadali obrażenia!");
            }
            case FUGITIVE -> {
                List<Player> cand = new ArrayList<>();
                for (Player pl : Bukkit.getOnlinePlayers())
                    if (pl.getGameMode() == GameMode.SURVIVAL && !pl.isDead() && !plugin.invis().isInvisible(pl)) cand.add(pl);
                if (cand.size() < 2) {
                    plugin.broadcast("<gray>Za mało graczy do polowania – event odwołany.");
                    return false;
                }
                Player f = cand.get(ThreadLocalRandom.current().nextInt(cand.size()));
                fugitive = f.getUniqueId();
                f.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, mins * 1200 + 200, 0, false, false));
                plugin.broadcast("<red><bold>☠ POLOWANIE NA ZBIEGA ☠ <yellow>Zbiegiem jest <white>" + f.getName()
                        + "<yellow>! Kto go zabije, dostaje <aqua>" + c().getInt(p(k, "kill-reward"), 16)
                        + " diamentów<yellow>. Jeśli przetrwa <white>" + mins + " min<yellow>, to on zgarnia <aqua>"
                        + c().getInt(p(k, "survive-reward"), 20) + "<yellow>.");
                f.sendMessage(Util.mm("<red>Jesteś zbiegiem! Świecisz, a co minutę wszyscy dostają Twoje przybliżone współrzędne."));
            }
            case METEORS -> plugin.broadcast("<gold><bold>☄ DESZCZ METEORÓW ☄ <yellow>Z nieba lecą głazy! Uważaj na płonące smugi, a w kraterach znajdziesz <aqua>diamenty<yellow>.");
            case TREASURE -> {
                Location loc = LocationPicker.pick(plugin);
                if (loc == null) {
                    plugin.broadcast("<gray>Nie udało się wylosować miejsca – event odwołany.");
                    return false;
                }
                treasure = loc;
                plugin.broadcast("<gold><bold>⚑ POLOWANIE NA SKARB ⚑ <yellow>Gdzieś na mapie ukryto skrzynię! Co minutę dostaniecie dokładniejszą wskazówkę.");
                plugin.airdrops().spawn(loc, c().getString(p(k, "loot-table"), "airdrop"), "<white>w tajemnicy");
            }
            case RACE -> {
                Location loc = LocationPicker.pick(plugin);
                if (loc == null) {
                    plugin.broadcast("<gray>Nie udało się wylosować miejsca – event odwołany.");
                    return false;
                }
                raceTarget = loc.clone().add(0.5, 0, 0.5);
                plugin.broadcast("<aqua><bold>⚑ WIELKI WYŚCIG ⚑ <yellow>Kto pierwszy stanie na <white>" + Util.coords(loc)
                        + "<yellow>, dostaje <aqua>" + c().getInt(p(k, "reward"), 16) + " diamentów<yellow>! Na miejscu świeci kolumna światła.");
            }
            case CHAOS -> plugin.broadcast("<light_purple><bold>✺ CHAOS ✺ <yellow>Co chwilę wszyscy dostaną losowy efekt – dobry albo zły!");
        }

        active = k;
        startedAt = now;
        endAt = now + mins * 60000L;
        bar = BossBar.bossBar(Util.mm("<white>" + k.label), 1f, colorFor(k), BossBar.Overlay.PROGRESS);
        for (Player pl : Bukkit.getOnlinePlayers()) {
            pl.showBossBar(bar);
            pl.playSound(pl.getLocation(), Sound.EVENT_RAID_HORN, 1f, 1f);
        }
        plugin.logs().log("event", "Start eventu: " + k.label);
        return true;
    }

    public void stop(boolean natural) {
        if (pending != null) {
            pending = null;
            if (!natural) plugin.broadcast("<gray>Zapowiedziany event został odwołany.");
            return;
        }
        if (active == null) return;
        Kind k = active;
        active = null;
        if (fugitive != null) {
            Player f = Bukkit.getPlayer(fugitive);
            if (f != null) f.removePotionEffect(PotionEffectType.GLOWING);
            fugitive = null;
        }
        if (bar != null) {
            for (Player pl : Bukkit.getOnlinePlayers()) pl.hideBossBar(bar);
            bar = null;
        }
        if (natural) summary(k);
        else plugin.broadcast("<gray>Event <white>" + k.label + "<gray> został przerwany.");
        plugin.logs().log("event", "Koniec eventu: " + k.label + (natural ? "" : " (przerwany)"));
        score.clear();
        scoreNames.clear();
        capture.clear();
        zone = null;
        long gap = Math.max(1, c().getLong("events.interval-minutes", 45)) * 60000L;
        nextAt = System.currentTimeMillis() + gap;
    }

    private void summary(Kind k) {
        plugin.broadcast("<gold>Koniec eventu: <white>" + k.label + "<gold>.");
        if (k != Kind.BLOOD_MOON && k != Kind.DIAMOND_RUSH && k != Kind.XP_HOUR) return;
        List<Map.Entry<UUID, Integer>> top = new ArrayList<>(score.entrySet());
        top.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        if (top.isEmpty()) {
            plugin.broadcast("<gray>Nikt nie zdobył punktów.");
            return;
        }
        String unit = k == Kind.DIAMOND_RUSH ? "diamentów" : "zabitych potworów";
        String[] medals = {"<gold>① ", "<gray>② ", "<#cd7f32>③ "};
        for (int i = 0; i < Math.min(3, top.size()); i++) {
            Map.Entry<UUID, Integer> e = top.get(i);
            plugin.broadcast(medals[i] + "<white>" + labelOf(e.getKey()) + " <gray>– <yellow>" + e.getValue() + " " + unit);
        }
        int reward = c().getInt(p(k, "reward"), 0);
        Player winner = Bukkit.getPlayer(top.get(0).getKey());
        if (reward > 0 && winner != null && top.get(0).getValue() > 0) {
            Util.give(winner, new ItemStack(Material.DIAMOND, reward));
            plugin.send(winner, "<aqua>Nagroda za 1. miejsce: " + reward + " diamentów!");
        }
    }

    private String labelOf(UUID u) {
        Player pl = Bukkit.getPlayer(u);
        if (pl != null) return plugin.invis().label(pl);
        return scoreNames.getOrDefault(u, "?");
    }

    private void addScore(Player pl, int n) {
        score.merge(pl.getUniqueId(), n, Integer::sum);
        scoreNames.put(pl.getUniqueId(), pl.getName());
    }

    private static BossBar.Color colorFor(Kind k) {
        return switch (k) {
            case BLOOD_MOON -> BossBar.Color.RED;
            case DIAMOND_RUSH -> BossBar.Color.BLUE;
            case XP_HOUR -> BossBar.Color.GREEN;
            case KOTH -> BossBar.Color.YELLOW;
            case AIRDROP_STORM -> BossBar.Color.WHITE;
            case BOSS_RAID -> BossBar.Color.PURPLE;
            case FUGITIVE -> BossBar.Color.RED;
            case METEORS -> BossBar.Color.YELLOW;
            case TREASURE -> BossBar.Color.YELLOW;
            case RACE -> BossBar.Color.BLUE;
            case CHAOS -> BossBar.Color.PINK;
        };
    }

    private static String pct(double mult) {
        return "+" + Math.round((mult - 1) * 100) + "%";
    }

    // ------------------------------------------------------------ cykl (co sekundę)

    public void tick() {
        long now = System.currentTimeMillis();

        if (pending != null) {
            if (now >= pendingAt) {
                Kind k = pending;
                if (!begin(k)) nextAt = now + 60000L;
            }
            return;
        }

        if (active == null) {
            if (!c().getBoolean("events.enabled", true)) return;
            long gap = Math.max(1, c().getLong("events.interval-minutes", 45)) * 60000L;
            if (nextAt == 0) nextAt = now + gap;
            if (now < nextAt) return;
            if (Bukkit.getOnlinePlayers().size() < c().getInt("events.min-players", 2)) {
                nextAt = now + 60000L;
                return;
            }
            Kind k = pickRandom();
            if (k == null || !announce(k, false)) nextAt = now + 60000L;
            return;
        }

        // aktywny event
        for (Player pl : Bukkit.getOnlinePlayers()) if (bar != null) pl.showBossBar(bar);
        long total = Math.max(1, endAt - startedAt);
        float prog = Math.max(0f, Math.min(1f, (endAt - now) / (float) total));
        if (bar != null) {
            bar.progress(prog);
            bar.name(Util.mm("<white>" + active.label + " <gray>– <yellow>" + Util.dur((endAt - now) / 1000)));
        }

        switch (active) {
            case KOTH -> tickKoth();
            case AIRDROP_STORM -> tickStorm(now);
            case FUGITIVE -> tickFugitive(now);
            case METEORS -> tickMeteors(now);
            case TREASURE -> tickTreasure(now);
            case RACE -> tickRace();
            case CHAOS -> tickChaos(now);
            case BOSS_RAID -> {
                if (plugin.bosses().aliveCount() > 0) raidSeen = true;
                else if (raidSeen) {
                    stop(true);
                    return;
                }
            }
            default -> { }
        }
        if (active != null && now >= endAt) {
            if (active == Kind.KOTH) plugin.broadcast("<gray>Nikt nie utrzymał wzgórza – nagroda przepadła.");
            else if (active == Kind.FUGITIVE) fugitiveSurvived();
            else if (active == Kind.TREASURE) plugin.broadcast("<gray>Nikt nie znalazł skarbu na czas.");
            else if (active == Kind.RACE) plugin.broadcast("<gray>Nikt nie dobiegł do mety.");
            stop(true);
        }
    }

    private void tickStorm(long now) {
        int drops = c().getInt(p(Kind.AIRDROP_STORM, "drops"), 3);
        long spacing = c().getLong(p(Kind.AIRDROP_STORM, "spacing-seconds"), 150) * 1000L;
        if (stormDropped < drops && !plugin.airdrops().hasPending() && now - stormLast >= spacing) {
            if (plugin.airdrops().schedule(null)) {
                stormDropped++;
                stormLast = now;
            } else {
                stormLast = now - spacing + 10000L;
            }
        }
        if (stormDropped >= drops && !plugin.airdrops().hasPending()) {
            // ostatni zrzut wylądował – dajemy graczom 2 minuty i kończymy
            long finish = stormLast + 5 * 60000L;
            if (finish < endAt) endAt = finish;
        }
    }

    private void tickKoth() {
        if (zone == null) return;
        double r = c().getDouble(p(Kind.KOTH, "radius"), 8);
        int need = c().getInt(p(Kind.KOTH, "capture-seconds"), 90);

        for (int i = 0; i < 24; i++) {
            double a = Math.PI * 2 * i / 24;
            Location pt = zone.clone().add(Math.cos(a) * r, 0.3, Math.sin(a) * r);
            pt.getWorld().spawnParticle(Particle.END_ROD, pt, 1, 0, 0.6, 0, 0);
        }

        List<Player> inside = new ArrayList<>();
        for (Player pl : Bukkit.getOnlinePlayers()) {
            if (pl.isDead() || pl.getGameMode() == GameMode.SPECTATOR || pl.getGameMode() == GameMode.CREATIVE) continue;
            if (!pl.getWorld().equals(zone.getWorld())) continue;
            double dx = pl.getLocation().getX() - zone.getX(), dz = pl.getLocation().getZ() - zone.getZ();
            if (dx * dx + dz * dz <= r * r) inside.add(pl);
        }

        if (inside.size() == 1) {
            Player holder = inside.get(0);
            int v = capture.merge(holder.getUniqueId(), 1, Integer::sum);
            scoreNames.put(holder.getUniqueId(), holder.getName());
            holder.sendActionBar(Util.mm("<yellow>Zdobywasz wzgórze: <white>" + v + "<gray>/<white>" + need + " s"));
            if (bar != null) bar.name(Util.mm("<gold>Wzgórze Króla <gray>– <white>" + plugin.invis().label(holder) + " <yellow>" + v + "/" + need + " s"));
            if (v >= need) {
                int reward = c().getInt(p(Kind.KOTH, "reward"), 24);
                Util.give(holder, new ItemStack(Material.DIAMOND, reward));
                plugin.stats().add(holder, "events", 1);
                plugin.broadcast("<gold><bold>♛ " + plugin.invis().label(holder) + " <yellow>zdobył Wzgórze Króla i <aqua>" + reward + " diamentów<yellow>!");
                holder.playSound(holder.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
                stop(true);
            }
        } else if (inside.size() > 1) {
            for (Player pl : inside) pl.sendActionBar(Util.mm("<red>Wzgórze jest kontestowane! Pozbądź się rywali."));
        }
    }


    // ------------------------------------------------------------ Zbieg

    private void tickFugitive(long now) {
        Player f = fugitive == null ? null : Bukkit.getPlayer(fugitive);
        if (f == null || f.isDead()) return;
        long every = c().getLong(p(Kind.FUGITIVE, "ping-seconds"), 60) * 1000L;
        if (now - fugPing < every) return;
        fugPing = now;
        int err = Math.max(0, c().getInt(p(Kind.FUGITIVE, "approx-radius"), 60));
        ThreadLocalRandom r = ThreadLocalRandom.current();
        int ox = err == 0 ? 0 : r.nextInt(-err, err + 1), oz = err == 0 ? 0 : r.nextInt(-err, err + 1);
        plugin.broadcast("<red>Zbieg <white>" + plugin.invis().label(f) + "<red> widziany w okolicy <white>"
                + (f.getLocation().getBlockX() + ox) + ", " + (f.getLocation().getBlockZ() + oz) + " <gray>(±" + err + ")");
    }

    private void fugitiveSurvived() {
        Player f = fugitive == null ? null : Bukkit.getPlayer(fugitive);
        if (f == null) return;
        int reward = c().getInt(p(Kind.FUGITIVE, "survive-reward"), 20);
        Util.give(f, new ItemStack(Material.DIAMOND, reward));
        plugin.stats().add(f, "events", 1);
        plugin.broadcast("<green><bold>✔ <white>" + plugin.invis().label(f) + "<yellow> przetrwał polowanie i zgarnia <aqua>" + reward + " diamentów<yellow>!");
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onFugitiveDeath(PlayerDeathEvent e) {
        if (active != Kind.FUGITIVE || fugitive == null || !e.getEntity().getUniqueId().equals(fugitive)) return;
        Player killer = e.getEntity().getKiller();
        if (killer != null && !killer.equals(e.getEntity())) {
            int reward = c().getInt(p(Kind.FUGITIVE, "kill-reward"), 16);
            Util.give(killer, new ItemStack(Material.DIAMOND, reward));
            plugin.stats().add(killer, "events", 1);
            plugin.broadcast("<red><bold>☠ <white>" + plugin.invis().label(killer) + "<yellow> upolował zbiega i dostaje <aqua>" + reward + " diamentów<yellow>!");
        } else {
            plugin.broadcast("<gray>Zbieg zginął – polowanie zakończone bez zwycięzcy.");
        }
        Bukkit.getScheduler().runTask(plugin, () -> stop(true));
    }

    @EventHandler
    public void onFugitiveQuit(PlayerQuitEvent e) {
        if (active != Kind.FUGITIVE || fugitive == null || !e.getPlayer().getUniqueId().equals(fugitive)) return;
        plugin.broadcast("<gray>Zbieg uciekł z serwera – polowanie zakończone.");
        Bukkit.getScheduler().runTask(plugin, () -> stop(true));
    }

    // ------------------------------------------------------------ Meteory

    private void tickMeteors(long now) {
        long every = c().getLong(p(Kind.METEORS, "interval-seconds"), 8) * 1000L;
        if (now - meteorLast < every) return;
        meteorLast = now;
        List<Player> cand = new ArrayList<>();
        for (Player pl : Bukkit.getOnlinePlayers())
            if (!pl.isDead() && pl.getGameMode() == GameMode.SURVIVAL && pl.getWorld().getEnvironment() == World.Environment.NORMAL) cand.add(pl);
        if (cand.isEmpty()) return;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        Player t = cand.get(r.nextInt(cand.size()));
        double radius = Math.max(8, c().getDouble(p(Kind.METEORS, "radius"), 28));
        double ang = r.nextDouble() * Math.PI * 2, dist = 6 + r.nextDouble() * (radius - 6);
        int x = (int) (t.getLocation().getX() + Math.cos(ang) * dist);
        int z = (int) (t.getLocation().getZ() + Math.sin(ang) * dist);
        World w = t.getWorld();
        if (!w.getWorldBorder().isInside(new Location(w, x, 64, z))) return;
        int y = w.getHighestBlockYAt(x, z);
        dropMeteor(new Location(w, x + 0.5, y + 1, z + 0.5));
    }

    private void dropMeteor(Location ground) {
        World w = ground.getWorld();
        double dmgRadius = c().getDouble(p(Kind.METEORS, "damage-radius"), 3.5);
        double dmg = c().getDouble(p(Kind.METEORS, "damage"), 6);
        double chance = c().getDouble(p(Kind.METEORS, "diamond-chance"), 55);
        int maxDiamonds = Math.max(1, c().getInt(p(Kind.METEORS, "max-diamonds"), 2));
        w.playSound(ground, Sound.ENTITY_GHAST_SHOOT, 3f, 0.5f);
        for (Player pl : w.getNearbyPlayers(ground, 40))
            pl.sendActionBar(Util.mm("<gold>☄ Meteoryt nadlatuje! <gray>(" + ground.getBlockX() + ", " + ground.getBlockZ() + ")"));
        final int fall = 40;
        int[] tickc = {0};
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            tickc[0] += 2;
            double left = Math.max(0, 1.0 - tickc[0] / (double) fall);
            double h = 30 * left;
            Location pos = ground.clone().add(h * 0.3, h, h * 0.3);
            w.spawnParticle(Particle.FLAME, pos, 8, 0.3, 0.3, 0.3, 0.02);
            w.spawnParticle(Particle.LARGE_SMOKE, pos, 4, 0.3, 0.3, 0.3, 0.01);
            for (int i = 0; i < 10; i++) {
                double a = Math.PI * 2 * i / 10;
                w.spawnParticle(Particle.CRIT, ground.clone().add(Math.cos(a) * dmgRadius, 0.2, Math.sin(a) * dmgRadius), 1, 0, 0, 0, 0);
            }
            if (tickc[0] < fall) return;
            task.cancel();
            w.spawnParticle(Particle.EXPLOSION, ground, 1);
            w.spawnParticle(Particle.FLAME, ground, 40, 1, 0.5, 1, 0.1);
            w.playSound(ground, Sound.ENTITY_GENERIC_EXPLODE, 3f, 0.8f);
            for (Player pl : w.getNearbyPlayers(ground, dmgRadius)) {
                if (pl.getGameMode() == GameMode.SURVIVAL || pl.getGameMode() == GameMode.ADVENTURE) pl.damage(dmg);
            }
            ThreadLocalRandom r = ThreadLocalRandom.current();
            if (r.nextDouble() * 100 < chance)
                w.dropItemNaturally(ground, new ItemStack(Material.DIAMOND, 1 + r.nextInt(maxDiamonds)));
        }, 0L, 2L);
    }

    // ------------------------------------------------------------ Skarb

    private static final int[] TREASURE_RADII = {600, 300, 150, 60, 25};

    private void tickTreasure(long now) {
        if (treasure == null) return;
        for (AirdropManager.Drop d : plugin.airdrops().all()) {
            if (d.x == treasure.getBlockX() && d.y == treasure.getBlockY() && d.z == treasure.getBlockZ() && d.claimedBy != null) {
                plugin.broadcast("<gold>⚑ Skarb został znaleziony przez <white>" + d.claimedBy + "<gold>!");
                stop(true);
                return;
            }
        }
        if (!plugin.airdrops().has(treasure.getBlock())) {
            plugin.broadcast("<gray>Skarb zniknął lub został opróżniony.");
            stop(true);
            return;
        }
        long every = c().getLong(p(Kind.TREASURE, "hint-seconds"), 60) * 1000L;
        if (now - treasureLast < every) return;
        treasureLast = now;
        int r = TREASURE_RADII[Math.min(treasureStage, TREASURE_RADII.length - 1)];
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        int cx = treasure.getBlockX() + rnd.nextInt(-(int) (r * 0.6), (int) (r * 0.6) + 1);
        int cz = treasure.getBlockZ() + rnd.nextInt(-(int) (r * 0.6), (int) (r * 0.6) + 1);
        treasureStage++;
        plugin.broadcast("<gold>⚑ Wskazówka " + Math.min(treasureStage, TREASURE_RADII.length) + "/" + TREASURE_RADII.length
                + ": <yellow>skarb jest w promieniu <white>" + r + " bloków <yellow>od <white>" + cx + ", " + cz + "<yellow>.");
    }

    // ------------------------------------------------------------ Wyścig

    private void tickRace() {
        if (raceTarget == null) return;
        World w = raceTarget.getWorld();
        for (double dy = 0; dy <= 40; dy += 2)
            w.spawnParticle(Particle.END_ROD, raceTarget.clone().add(0, dy, 0), 1, 0.2, 0, 0.2, 0);
        for (Player pl : Bukkit.getOnlinePlayers()) {
            if (pl.isDead() || !pl.getWorld().equals(w)) continue;
            if (pl.getGameMode() != GameMode.SURVIVAL && pl.getGameMode() != GameMode.ADVENTURE) continue;
            double dx = pl.getLocation().getX() - raceTarget.getX(), dz = pl.getLocation().getZ() - raceTarget.getZ();
            double d2 = dx * dx + dz * dz;
            if (d2 <= 16 && Math.abs(pl.getLocation().getY() - raceTarget.getY()) <= 12) {
                int reward = c().getInt(p(Kind.RACE, "reward"), 16);
                Util.give(pl, new ItemStack(Material.DIAMOND, reward));
                plugin.stats().add(pl, "events", 1);
                plugin.broadcast("<aqua><bold>⚑ <white>" + plugin.invis().label(pl) + "<yellow> wygrał wyścig i dostaje <aqua>" + reward + " diamentów<yellow>!");
                stop(true);
                return;
            }
            pl.sendActionBar(Util.mm("<aqua>Meta: <white>" + (int) Math.sqrt(d2) + " bloków"));
        }
    }

    // ------------------------------------------------------------ Chaos

    private void tickChaos(long now) {
        long every = c().getLong(p(Kind.CHAOS, "interval-seconds"), 45) * 1000L;
        if (now - chaosLast < every) return;
        chaosLast = now;
        Object[][] fx = {
                {PotionEffectType.SPEED, 1, 20, "Przyspieszenie II"},
                {PotionEffectType.JUMP_BOOST, 2, 20, "Skoczność III"},
                {PotionEffectType.SLOW_FALLING, 0, 30, "Powolne opadanie"},
                {PotionEffectType.NIGHT_VISION, 0, 40, "Widzenie w ciemności"},
                {PotionEffectType.SLOWNESS, 0, 12, "Ciężkie nogi"},
                {PotionEffectType.HASTE, 1, 30, "Pośpiech II"},
                {PotionEffectType.REGENERATION, 0, 12, "Regeneracja"},
                {PotionEffectType.HUNGER, 1, 12, "Głód"},
                {PotionEffectType.WEAKNESS, 0, 15, "Osłabienie"}};
        Object[] row = fx[ThreadLocalRandom.current().nextInt(fx.length)];
        int secs = (Integer) row[2];
        for (Player pl : Bukkit.getOnlinePlayers())
            pl.addPotionEffect(new PotionEffect((PotionEffectType) row[0], secs * 20, (Integer) row[1], false, true));
        plugin.broadcast("<light_purple>✺ Chaos! Wszyscy dostają: <white>" + row[3] + " <gray>(" + secs + " s)");
    }

    // ------------------------------------------------------------ efekty eventów

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (active != Kind.BLOOD_MOON) return;
        if (!(e.getEntity() instanceof Player)) return;
        Entity d = e.getDamager();
        if (d instanceof Projectile pr && pr.getShooter() instanceof Entity s) d = s;
        if (d instanceof Monster) e.setDamage(e.getDamage() * c().getDouble(p(Kind.BLOOD_MOON, "damage-multiplier"), 1.4));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onMobDeath(EntityDeathEvent e) {
        if (active == null) return;
        LivingEntity dead = e.getEntity();
        if (dead instanceof Player) return;
        if (active == Kind.XP_HOUR) {
            e.setDroppedExp((int) Math.round(e.getDroppedExp() * c().getDouble(p(Kind.XP_HOUR, "multiplier"), 2)));
            if (dead.getKiller() != null) addScore(dead.getKiller(), 1);
        } else if (active == Kind.BLOOD_MOON && dead instanceof Monster) {
            Player k = dead.getKiller();
            if (k == null) return;
            addScore(k, 1);
            if (ThreadLocalRandom.current().nextDouble() * 100 < c().getDouble(p(Kind.BLOOD_MOON, "diamond-chance"), 8))
                e.getDrops().add(new ItemStack(Material.DIAMOND, 1));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(BlockDropItemEvent e) {
        if (active != Kind.DIAMOND_RUSH) return;
        Material b = e.getBlockState().getType();
        if (b != Material.DIAMOND_ORE && b != Material.DEEPSLATE_DIAMOND_ORE) return;
        int mult = Math.max(1, c().getInt(p(Kind.DIAMOND_RUSH, "multiplier"), 2));
        int got = 0;
        for (org.bukkit.entity.Item it : e.getItems()) {
            ItemStack s = it.getItemStack();
            if (s.getType() != Material.DIAMOND) continue;
            s.setAmount(Math.min(64, s.getAmount() * mult));
            it.setItemStack(s);
            got += s.getAmount();
        }
        if (got > 0) addScore(e.getPlayer(), got);
    }

    /** Ukrywa pasek nowo dołączonym graczom i sprząta przy wyłączeniu. */
    public void shutdown() {
        if (bar != null) for (Player pl : Bukkit.getOnlinePlayers()) pl.hideBossBar(bar);
        bar = null;
        active = null;
        pending = null;
    }
}
