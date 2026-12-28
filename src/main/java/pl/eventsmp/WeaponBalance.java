package pl.eventsmp;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;

/** Nerfy i cooldowny: buzdygan (mace), włócznia (spear) oraz dowolne przedmioty (np. wind charge). */
public class WeaponBalance implements Listener {

    private final EventSmpPlugin plugin;
    private final Map<String, Long> cooldownUntil = new HashMap<>();

    public WeaponBalance(EventSmpPlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------ buzdygan i włócznia

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        FileConfiguration c = plugin.getConfig();
        if (!c.getBoolean("balance.enabled", true)) return;
        if (!(e.getDamager() instanceof Player p)) return;

        ItemStack held = p.getInventory().getItemInMainHand();
        Material m = held.getType();
        String key = m == Material.MACE ? "mace" : m.name().endsWith("_SPEAR") ? "spear" : null;
        if (key == null) return;
        String base = "balance." + key + ".";
        if (!c.getBoolean(base + "enabled", true)) return;

        // zwykłe machnięcie buzdyganem bez spadania zostawiamy w spokoju
        if (key.equals("mace") && p.getFallDistance() < c.getDouble(base + "min-fall", 2.0)) return;

        long now = System.currentTimeMillis();
        String ck = p.getUniqueId() + ":" + key;
        long until = cooldownUntil.getOrDefault(ck, 0L);
        double dmg = e.getDamage();

        if (now < until) {
            double cap = c.getDouble(base + "cooldown-damage", 6);
            if (cap > 0) dmg = Math.min(dmg, cap);
            p.sendActionBar(Util.mm("<red>Broń się ładuje: <white>" + Util.dur((until - now) / 1000 + 1)));
        } else {
            dmg *= c.getDouble(base + "damage-multiplier", 1.0);
            double max = c.getDouble(base + "max-damage", 0);
            if (max > 0) dmg = Math.min(dmg, max);
            int secs = c.getInt(base + "cooldown-seconds", 0);
            if (secs > 0) {
                cooldownUntil.put(ck, now + secs * 1000L);
                p.setCooldown(m, secs * 20);
            }
        }
        e.setDamage(dmg);
    }

    // ------------------------------------------------------------ cooldowny przedmiotów

    private Map<Material, Integer> rules() {
        Map<Material, Integer> m = new HashMap<>();
        String s = plugin.getConfig().getString("balance.cooldowns", "");
        for (String part : s.split(",")) {
            String[] kv = part.trim().split(":");
            if (kv.length < 2) continue;
            Material mat = Material.matchMaterial(kv[0].trim());
            if (mat == null) continue;
            try {
                m.put(mat, Integer.parseInt(kv[1].trim()));
            } catch (NumberFormatException ignored) {
            }
        }
        return m;
    }

    @EventHandler(ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent e) {
        if (!plugin.getConfig().getBoolean("balance.enabled", true)) return;
        if (!(e.getEntity().getShooter() instanceof Player p)) return;
        Material m = Material.matchMaterial(e.getEntity().getType().name());
        if (m == null) return;
        Integer secs = rules().get(m);
        if (secs == null || secs <= 0) return;
        Bukkit.getScheduler().runTask(plugin, () -> p.setCooldown(m, secs * 20));
    }

    @EventHandler(ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent e) {
        if (!plugin.getConfig().getBoolean("balance.enabled", true)) return;
        Material m = e.getItem().getType();
        Integer secs = rules().get(m);
        if (secs == null || secs <= 0) return;
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> p.setCooldown(m, secs * 20));
    }
}
