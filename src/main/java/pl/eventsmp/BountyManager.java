package pl.eventsmp;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

/** Zlecenia na głowy: kontrakty, prawdziwe głowy do donoszenia, serie zabójstw, kompas. */
public class BountyManager implements Listener {

    public static class Contract {
        public UUID poster;          // null = serwer
        public String posterName;
        public int amount;
        public long created;
        public long expires;         // 0 = nigdy
    }

    private final EventSmpPlugin plugin;
    private final YamlFile file;
    private final Map<UUID, List<Contract>> contracts = new LinkedHashMap<>();
    private final Map<UUID, String> targetNames = new HashMap<>();
    private final Set<String> boards = new HashSet<>();
    private final Map<UUID, Map<String, Integer>> pending = new HashMap<>();
    private final Map<UUID, Integer> streak = new HashMap<>();
    private final Map<String, Long> lastKill = new HashMap<>();
    private final Map<UUID, Long> compassCd = new HashMap<>();
    private final Map<UUID, Integer> compassIdx = new HashMap<>();

    public BountyManager(EventSmpPlugin plugin) {
        this.plugin = plugin;
        this.file = new YamlFile(plugin, "bounty.yml");
        load();
    }

    // ------------------------------------------------------------ zapis / odczyt

    private void load() {
        YamlConfiguration y = file.get();
        ConfigurationSection cs = y.getConfigurationSection("contracts");
        if (cs != null) {
            for (String t : cs.getKeys(false)) {
                try {
                    UUID target = UUID.fromString(t);
                    targetNames.put(target, cs.getString(t + ".name", "?"));
                    List<Contract> list = new ArrayList<>();
                    for (Map<?, ?> m : y.getMapList("contracts." + t + ".list")) {
                        Contract c = new Contract();
                        String p = String.valueOf(m.get("poster"));
                        c.poster = p.equals("SERVER") || p.equals("null") ? null : UUID.fromString(p);
                        c.posterName = String.valueOf(m.get("name"));
                        c.amount = m.get("amount") instanceof Number n ? n.intValue() : 0;
                        c.created = m.get("created") instanceof Number n ? n.longValue() : 0;
                        c.expires = m.get("expires") instanceof Number n ? n.longValue() : 0;
                        list.add(c);
                    }
                    contracts.put(target, list);
                } catch (Exception ignored) {
                }
            }
        }
        boards.addAll(y.getStringList("boards"));
        ConfigurationSection ps = y.getConfigurationSection("pending");
        if (ps != null) {
            for (String u : ps.getKeys(false)) {
                try {
                    Map<String, Integer> m = new HashMap<>();
                    ConfigurationSection s = ps.getConfigurationSection(u);
                    for (String k : s.getKeys(false)) m.put(k, s.getInt(k));
                    pending.put(UUID.fromString(u), m);
                } catch (Exception ignored) {
                }
            }
        }
    }

    public void save() {
        YamlConfiguration y = file.get();
        y.set("contracts", null);
        for (Map.Entry<UUID, List<Contract>> en : contracts.entrySet()) {
            String p = "contracts." + en.getKey() + ".";
            y.set(p + "name", targetNames.getOrDefault(en.getKey(), "?"));
            List<Map<String, Object>> list = new ArrayList<>();
            for (Contract c : en.getValue()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("poster", c.poster == null ? "SERVER" : c.poster.toString());
                m.put("name", c.posterName);
                m.put("amount", c.amount);
                m.put("created", c.created);
                m.put("expires", c.expires);
                list.add(m);
            }
            y.set(p + "list", list);
        }
        y.set("boards", new ArrayList<>(boards));
        y.set("pending", null);
        for (Map.Entry<UUID, Map<String, Integer>> en : pending.entrySet())
            for (Map.Entry<String, Integer> it : en.getValue().entrySet())
                y.set("pending." + en.getKey() + "." + it.getKey(), it.getValue());
        file.save();
    }

    // ------------------------------------------------------------ API

    public Material currency() {
        Material m = Material.matchMaterial(plugin.getConfig().getString("bounty.currency", "DIAMOND"));
        return m == null ? Material.DIAMOND : m;
    }

    public boolean isBoard(Block b) { return boards.contains(Util.key(b)); }

    public int total(UUID target) {
        List<Contract> l = contracts.get(target);
        if (l == null) return 0;
        long now = System.currentTimeMillis();
        int sum = 0;
        for (Contract c : l) if (c.expires == 0 || c.expires > now) sum += c.amount;
        return sum;
    }

    public List<UUID> targets() {
        List<UUID> out = new ArrayList<>();
        for (UUID u : contracts.keySet()) if (total(u) > 0) out.add(u);
        out.sort((a, b) -> Integer.compare(total(b), total(a)));
        return out;
    }

    public String targetName(UUID u) {
        return targetNames.getOrDefault(u, "?");
    }

    public int contractCount(UUID u) {
        List<Contract> l = contracts.get(u);
        return l == null ? 0 : l.size();
    }

    private int count(Player p, Material cur) {
        int n = 0;
        for (ItemStack s : p.getInventory().getStorageContents())
            if (s != null && s.getType() == cur && !s.hasItemMeta()) n += s.getAmount();
        return n;
    }

    private void take(Player p, Material cur, int amount) {
        ItemStack[] cont = p.getInventory().getStorageContents();
        for (int i = 0; i < cont.length && amount > 0; i++) {
            ItemStack s = cont[i];
            if (s == null || s.getType() != cur || s.hasItemMeta()) continue;
            int t = Math.min(amount, s.getAmount());
            amount -= t;
            if (t >= s.getAmount()) cont[i] = null;
            else s.setAmount(s.getAmount() - t);
        }
        p.getInventory().setStorageContents(cont);
    }

    public void giveCurrency(Player p, int amount) {
        Material cur = currency();
        int max = Math.max(1, cur.getMaxStackSize());
        while (amount > 0) {
            int n = Math.min(amount, max);
            Util.give(p, new ItemStack(cur, n));
            amount -= n;
        }
    }

    private void deliver(UUID u, int amount) {
        if (amount <= 0) return;
        Player p = Bukkit.getPlayer(u);
        if (p != null) {
            giveCurrency(p, amount);
            plugin.send(p, "<green>Otrzymałeś zwrot zlecenia: <white>" + amount + " " + currency().name());
        } else {
            pending.computeIfAbsent(u, x -> new HashMap<>()).merge(currency().name(), amount, Integer::sum);
            save();
        }
    }

    private void addContract(UUID target, String targetName, UUID poster, String posterName, int amount, long expires) {
        Contract c = new Contract();
        c.poster = poster;
        c.posterName = posterName;
        c.amount = amount;
        c.created = System.currentTimeMillis();
        c.expires = expires;
        contracts.computeIfAbsent(target, x -> new ArrayList<>()).add(c);
        targetNames.put(target, targetName);
        save();
    }

    /** Wystawianie zlecenia przez gracza. Zwraca null, gdy OK, albo komunikat błędu. */
    public String place(Player poster, String targetName, int amount) {
        FileConfiguration c = plugin.getConfig();
        if (!c.getBoolean("bounty.enabled", true)) return "<red>Zlecenia są wyłączone.";
        OfflinePlayer t = Bukkit.getPlayerExact(targetName);
        if (t == null) t = Bukkit.getOfflinePlayerIfCached(targetName);
        if (t == null) return "<red>Nie znam gracza <white>" + targetName + "<red>.";
        if (t.getUniqueId().equals(poster.getUniqueId())) return "<red>Nie możesz wystawić zlecenia na siebie.";
        int min = c.getInt("bounty.min-amount", 5), max = c.getInt("bounty.max-amount", 1000);
        if (amount < min || amount > max) return "<red>Kwota musi być między <white>" + min + "<red> a <white>" + max + "<red>.";
        Material cur = currency();
        if (count(poster, cur) < amount) return "<red>Potrzebujesz <white>" + amount + " " + cur.name() + "<red> w ekwipunku.";

        double fee = Math.max(0, Math.min(100, c.getDouble("bounty.fee-percent", 10)));
        int credited = (int) Math.floor(amount * (1.0 - fee / 100.0));
        if (credited < 1) return "<red>Za mała kwota po odjęciu prowizji.";
        take(poster, cur, amount);
        long days = c.getLong("bounty.expire-days", 7);
        long expires = days > 0 ? System.currentTimeMillis() + days * 86400000L : 0;
        String name = t.getName() != null ? t.getName() : targetName;
        addContract(t.getUniqueId(), name, poster.getUniqueId(), poster.getName(), credited, expires);

        plugin.send(poster, "<green>Zlecenie wystawione. Wpłacono <white>" + amount + "<green>, prowizja <white>"
                + Util.num(fee) + "%<green>, nagroda: <white>" + credited + " " + cur.name() + "<green>.");
        if (c.getBoolean("bounty.announce", true)) {
            plugin.broadcast("<gold>💰 <white>" + plugin.invis().label(poster) + "<yellow> wystawił zlecenie na <white>" + name
                    + "<yellow>! Łączna nagroda: <gold>" + total(t.getUniqueId()) + " " + cur.name());
        }
        plugin.logs().log("bounty", poster.getName() + " wystawił zlecenie na " + name + ": " + credited + " " + cur.name()
                + " (wpłacono " + amount + ")");
        Player online = t.getPlayer();
        if (online != null) plugin.send(online, "<red>Ktoś wystawił zlecenie na Twoją głowę!");
        return null;
    }

    public void removeContracts(UUID target, boolean refund) {
        List<Contract> l = contracts.remove(target);
        if (l == null) return;
        if (refund) for (Contract c : l) if (c.poster != null) deliver(c.poster, c.amount);
        save();
    }

    // ------------------------------------------------------------ przedmioty

    public ItemStack boardItem() {
        Material m = Material.matchMaterial(plugin.getConfig().getString("bounty.board-block", "LECTERN"));
        if (m == null || !m.isBlock()) m = Material.LECTERN;
        ItemStack it = AdminGui.icon(m, "<gold><bold>Tablica Zleceń", "<gray>Postaw ją i kliknij prawym.",
                "<gray>Tu odbierzesz nagrodę za głowę.");
        ItemMeta meta = it.getItemMeta();
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(plugin.keyBoard, PersistentDataType.STRING, "1");
        it.setItemMeta(meta);
        return it;
    }

    public ItemStack trackerItem() {
        ItemStack it = AdminGui.icon(Material.COMPASS, "<aqua><bold>Kompas Tropiciela",
                "<gray>PPM: namierz cel zlecenia (z odnowieniem).",
                "<gray>Kucnięcie + PPM: zmień cel.");
        ItemMeta meta = it.getItemMeta();
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(plugin.keyTracker, PersistentDataType.STRING, "1");
        it.setItemMeta(meta);
        return it;
    }

    private boolean isTracker(ItemStack it) {
        return it != null && !it.getType().isAir() && it.hasItemMeta()
                && it.getItemMeta().getPersistentDataContainer().has(plugin.keyTracker, PersistentDataType.STRING);
    }

    // ------------------------------------------------------------ śmierć, głowy, serie

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent e) {
        Player victim = e.getEntity();
        Player killer = victim.getKiller();
        streak.remove(victim.getUniqueId());
        FileConfiguration c = plugin.getConfig();
        if (!c.getBoolean("bounty.enabled", true)) return;
        if (killer == null || killer.equals(victim)) return;

        long now = System.currentTimeMillis();
        String key = killer.getUniqueId() + ":" + victim.getUniqueId();
        long cd = c.getLong("bounty.kill-cooldown-minutes", 60) * 60000L;
        Long last = lastKill.get(key);
        if (last != null && now - last < cd) return; // anty-farma
        lastKill.put(key, now);

        if (c.getBoolean("bounty.streak-enabled", true)) {
            int s = streak.merge(killer.getUniqueId(), 1, Integer::sum);
            int th = Math.max(1, c.getInt("bounty.streak-threshold", 3));
            if (s % th == 0) {
                int reward = c.getInt("bounty.streak-reward", 10);
                long days = c.getLong("bounty.streak-expire-days", 3);
                addContract(killer.getUniqueId(), killer.getName(), null, "SERWER", reward,
                        days > 0 ? now + days * 86400000L : 0);
                plugin.broadcast("<red>🔥 <white>" + plugin.invis().label(killer) + "<yellow> ma już <white>" + s
                        + "<yellow> zabójstw z rzędu! Serwer wystawił na niego zlecenie: <gold>" + reward + " " + currency().name());
                plugin.logs().log("bounty", "Seria " + s + " zabójstw: " + killer.getName() + " – zlecenie serwera " + reward);
            }
        }

        List<Contract> list = contracts.get(victim.getUniqueId());
        if (list == null || total(victim.getUniqueId()) <= 0) return;
        List<Contract> valid = new ArrayList<>();
        int total = 0;
        for (Contract ct : list) {
            if (ct.expires == 0 || ct.expires > now) {
                valid.add(ct);
                total += ct.amount;
            }
        }
        contracts.remove(victim.getUniqueId());
        save();

        StringBuilder posters = new StringBuilder();
        for (Contract ct : valid) {
            if (posters.length() > 0) posters.append(';');
            posters.append(ct.poster == null ? "SERVER" : ct.poster.toString()).append(':').append(ct.amount);
        }

        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta m = (SkullMeta) head.getItemMeta();
        m.setOwningPlayer(victim);
        m.displayName(Util.mm("<red><bold>Głowa: <white>" + victim.getName()));
        m.lore(List.of(
                Util.mm("<gray>Nagroda: <gold>" + total + " " + currency().name()),
                Util.mm("<gray>Zabity przez: <white>" + killer.getName()),
                Util.mm("<dark_gray>Zanieś na Tablicę Zleceń")));
        m.getPersistentDataContainer().set(plugin.keyHeadTarget, PersistentDataType.STRING, victim.getUniqueId().toString());
        m.getPersistentDataContainer().set(plugin.keyHeadReward, PersistentDataType.INTEGER, total);
        m.getPersistentDataContainer().set(plugin.keyHeadPosters, PersistentDataType.STRING, posters.toString());
        m.getPersistentDataContainer().set(plugin.keyHeadId, PersistentDataType.STRING, UUID.randomUUID().toString());
        head.setItemMeta(m);

        Location loc = victim.getLocation();
        Item item = loc.getWorld().dropItem(loc, head);
        if (c.getBoolean("bounty.head-unlimited-lifetime", true)) item.setUnlimitedLifetime(true);
        if (c.getBoolean("bounty.head-glow", true)) item.setGlowing(true);
        item.setCustomNameVisible(true);
        item.customName(Util.mm("<red>Głowa: <white>" + victim.getName() + " <gold>(" + total + ")"));

        plugin.broadcast("<gold>💀 <white>" + plugin.invis().label(killer) + "<yellow> zabił <white>" + plugin.invis().label(victim)
                + "<yellow>, który miał zlecenie na <gold>" + total + " " + currency().name() + "<yellow>! Głowa leży na ziemi.");
        plugin.logs().log("bounty", killer.getName() + " zabił " + victim.getName() + " (zlecenie " + total + "); głowa wypadła");
    }

    // ------------------------------------------------------------ tablica zleceń

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        ItemStack it = e.getItemInHand();
        if (!it.hasItemMeta() || !it.getItemMeta().getPersistentDataContainer().has(plugin.keyBoard, PersistentDataType.STRING)) return;
        boards.add(Util.key(e.getBlock()));
        save();
        plugin.send(e.getPlayer(), "<green>Postawiono Tablicę Zleceń.");
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        Action a = e.getAction();
        Player p = e.getPlayer();
        if (a == Action.RIGHT_CLICK_BLOCK && e.getClickedBlock() != null && boards.contains(Util.key(e.getClickedBlock()))) {
            e.setCancelled(true);
            if (e.getHand() != EquipmentSlot.HAND) return;
            if (p.isSneaking() && !p.getInventory().getItemInMainHand().getType().isAir()
                    && !isHead(p.getInventory().getItemInMainHand())) return;
            ItemStack held = p.getInventory().getItemInMainHand();
            if (isHead(held)) redeem(p, held);
            else openBoard(p);
            return;
        }
        if ((a == Action.RIGHT_CLICK_AIR || a == Action.RIGHT_CLICK_BLOCK) && e.getHand() == EquipmentSlot.HAND) {
            if (isTracker(p.getInventory().getItemInMainHand())) compass(p);
        }
    }

    private boolean isHead(ItemStack it) {
        return it != null && it.getType() == Material.PLAYER_HEAD && it.hasItemMeta()
                && it.getItemMeta().getPersistentDataContainer().has(plugin.keyHeadTarget, PersistentDataType.STRING);
    }

    private void redeem(Player p, ItemStack head) {
        var pdc = head.getItemMeta().getPersistentDataContainer();
        String target = pdc.get(plugin.keyHeadTarget, PersistentDataType.STRING);
        String posters = pdc.get(plugin.keyHeadPosters, PersistentDataType.STRING);
        if (target == null || posters == null) return;
        if (p.getUniqueId().toString().equals(target)) {
            plugin.send(p, "<red>Nie możesz odebrać nagrody za własną głowę.");
            return;
        }
        int payout = 0, excluded = 0;
        for (String part : posters.split(";")) {
            String[] s = part.split(":");
            if (s.length < 2) continue;
            int amt;
            try {
                amt = Integer.parseInt(s[1]);
            } catch (NumberFormatException ex) {
                continue;
            }
            if (s[0].equals(p.getUniqueId().toString())) excluded += amt;
            else payout += amt;
        }
        if (payout <= 0) {
            plugin.send(p, "<red>Nie możesz odebrać nagrody z własnych zleceń.");
            return;
        }
        p.getInventory().setItemInMainHand(null);
        giveCurrency(p, payout);
        plugin.stats().add(p, "bounties", 1);
        String name = "?";
        try {
            name = plugin.stats().name(UUID.fromString(target));
            if (name.equals("?")) name = targetName(UUID.fromString(target));
        } catch (Exception ignored) {
        }
        plugin.send(p, "<green>Odebrano nagrodę: <white>" + payout + " " + currency().name()
                + (excluded > 0 ? " <gray>(bez Twoich własnych zleceń: " + excluded + ")" : ""));
        plugin.broadcast("<gold>💰 <white>" + plugin.invis().label(p) + "<yellow> odebrał nagrodę za głowę <white>" + name
                + "<yellow>: <gold>" + payout + " " + currency().name());
        plugin.logs().log("bounty", p.getName() + " odebrał nagrodę za głowę " + name + ": " + payout + " " + currency().name());
    }

    public ListGui openBoard(Player p) {
        ListGui gui = boardGui(p);
        gui.open();
        return gui;
    }

    public ListGui boardGui(Player p) {
        return new ListGui(plugin, p, "<gold>Tablica Zleceń",
                () -> {
                    List<ListGui.Entry> out = new ArrayList<>();
                    for (UUID u : targets()) {
                        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
                        SkullMeta m = (SkullMeta) head.getItemMeta();
                        m.setOwningPlayer(Bukkit.getOfflinePlayer(u));
                        m.displayName(Util.mm("<white>" + targetName(u)));
                        List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
                        lore.add(Util.mm("<gray>Nagroda: <gold>" + total(u) + " " + currency().name()));
                        lore.add(Util.mm("<gray>Zleceń: <white>" + contractCount(u)));
                        lore.add(Util.mm("<dark_gray>Zabij go, weź głowę i zanieś na Tablicę."));
                        if (p.hasPermission("eventsmp.admin")) lore.add(Util.mm("<red>Admin: Shift+PPM usuwa (zwrot)"));
                        m.lore(lore);
                        head.setItemMeta(m);
                        out.add(new ListGui.Entry(head, e -> {
                            if (e.getClick() == ClickType.SHIFT_RIGHT && p.hasPermission("eventsmp.admin")) {
                                removeContracts(u, true);
                                plugin.logs().log("bounty", p.getName() + " (admin) usunął zlecenia na " + targetName(u));
                            }
                        }, true));
                    }
                    return out;
                }, null, null, null, false);
    }

    // ------------------------------------------------------------ kompas

    private void compass(Player p) {
        FileConfiguration c = plugin.getConfig();
        if (!c.getBoolean("compass.enabled", true)) return;
        List<Player> cands = new ArrayList<>();
        for (UUID u : targets()) {
            Player t = Bukkit.getPlayer(u);
            if (t != null && !t.equals(p)) cands.add(t);
        }
        if (cands.isEmpty()) {
            p.sendActionBar(Util.mm("<red>Brak aktywnych zleceń na graczy online."));
            return;
        }
        int idx = compassIdx.getOrDefault(p.getUniqueId(), 0) % cands.size();
        if (p.isSneaking()) {
            idx = (idx + 1) % cands.size();
            compassIdx.put(p.getUniqueId(), idx);
            Player t = cands.get(idx);
            p.sendActionBar(Util.mm("<aqua>Wybrany cel: <white>" + t.getName() + " <gold>(" + total(t.getUniqueId()) + ")"));
            return;
        }
        long now = System.currentTimeMillis();
        long cd = c.getLong("compass.cooldown-seconds", 60) * 1000L;
        long left = compassCd.getOrDefault(p.getUniqueId(), 0L) + cd - now;
        if (left > 0) {
            p.sendActionBar(Util.mm("<red>Kompas naładuje się za <white>" + Util.dur(left / 1000)));
            return;
        }
        Player t = cands.get(idx);
        if (!t.getWorld().equals(p.getWorld())) {
            p.sendActionBar(Util.mm("<red>Cel jest w innym wymiarze."));
            return;
        }
        compassCd.put(p.getUniqueId(), now);
        p.setCompassTarget(t.getLocation());
        long dist = Math.round(p.getLocation().distance(t.getLocation()) / 10.0) * 10;
        p.sendActionBar(Util.mm("<aqua>Ostatnia pozycja: <white>" + t.getName() + " <gray>~" + dist + " m"));
        if (c.getBoolean("compass.warn-target", true)) plugin.send(t, "<red>Ktoś namierzył Twoją pozycję kompasem!");
    }

    // ------------------------------------------------------------ gracz wchodzi / cyklicznie

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Map<String, Integer> m = pending.remove(p.getUniqueId());
        if (m == null) return;
        for (Map.Entry<String, Integer> en : m.entrySet()) {
            Material mat = Material.matchMaterial(en.getKey());
            if (mat == null) continue;
            int amount = en.getValue();
            int max = Math.max(1, mat.getMaxStackSize());
            while (amount > 0) {
                int n = Math.min(amount, max);
                Util.give(p, new ItemStack(mat, n));
                amount -= n;
            }
        }
        save();
        plugin.send(p, "<green>Odebrano zwroty ze zleceń, które wygasły.");
    }

    public void tick(int t) {
        if (t % 60 != 0) return;
        long now = System.currentTimeMillis();
        boolean refund = plugin.getConfig().getBoolean("bounty.refund-on-expire", true);
        boolean changed = false;
        for (Iterator<Map.Entry<UUID, List<Contract>>> it = contracts.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, List<Contract>> en = it.next();
            Iterator<Contract> ci = en.getValue().iterator();
            while (ci.hasNext()) {
                Contract c = ci.next();
                if (c.expires > 0 && now >= c.expires) {
                    if (refund && c.poster != null) deliver(c.poster, c.amount);
                    plugin.logs().log("bounty", "Zlecenie na " + targetName(en.getKey()) + " wygasło (" + c.amount + ")");
                    ci.remove();
                    changed = true;
                }
            }
            if (en.getValue().isEmpty()) it.remove();
        }
        // tablice, których blok zniknął
        Iterator<String> bi = boards.iterator();
        while (bi.hasNext()) {
            String[] s = bi.next().split(";");
            if (s.length < 4) {
                bi.remove();
                continue;
            }
            org.bukkit.World w = Bukkit.getWorld(s[0]);
            if (w == null) continue;
            int x = Integer.parseInt(s[1]), y = Integer.parseInt(s[2]), z = Integer.parseInt(s[3]);
            if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
            Material expected = Material.matchMaterial(plugin.getConfig().getString("bounty.board-block", "LECTERN"));
            if (expected != null && w.getBlockAt(x, y, z).getType() != expected) {
                bi.remove();
                changed = true;
            }
        }
        if (changed) save();
    }
}
