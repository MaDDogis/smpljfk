package pl.eventsmp;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Znacznik walki: wylogowanie w trakcie PvP zabija gracza, a wybrane komendy są blokowane. */
public class CombatTag implements Listener {

    private final EventSmpPlugin plugin;
    private final Map<UUID, Long> until = new HashMap<>();
    private final Set<UUID> punished = new HashSet<>();

    public CombatTag(EventSmpPlugin plugin) {
        this.plugin = plugin;
    }

    private boolean on() {
        return plugin.getConfig().getBoolean("combat.enabled", true);
    }

    private long window() {
        return plugin.getConfig().getLong("combat.seconds", 20) * 1000L;
    }

    public boolean tagged(Player p) {
        Long t = until.get(p.getUniqueId());
        return t != null && t > System.currentTimeMillis();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!on() || !(e.getEntity() instanceof Player victim)) return;
        Entity d = e.getDamager();
        if (d instanceof Projectile pr && pr.getShooter() instanceof Entity s) d = s;
        if (!(d instanceof Player attacker) || attacker.equals(victim)) return;
        long t = System.currentTimeMillis() + window();
        tag(victim, t);
        tag(attacker, t);
    }

    private void tag(Player p, long t) {
        boolean was = tagged(p);
        until.put(p.getUniqueId(), t);
        if (!was) p.sendMessage(Util.mm("<red><bold>⚔ Walka! <gray>Nie wylogowuj się przez <white>"
                + plugin.getConfig().getLong("combat.seconds", 20) + " s<gray>."));
    }

    public void tick() {
        if (!on()) return;
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            Long t = until.get(p.getUniqueId());
            if (t == null) continue;
            if (t <= now) {
                until.remove(p.getUniqueId());
                p.sendActionBar(Util.mm("<green>Walka zakończona."));
            } else {
                p.sendActionBar(Util.mm("<red>⚔ W walce: <white>" + ((t - now) / 1000 + 1) + " s"));
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        if (!on() || !plugin.getConfig().getBoolean("combat.block-commands-enabled", true)) return;
        Player p = e.getPlayer();
        if (!tagged(p) || p.hasPermission("eventsmp.admin")) return;
        String msg = e.getMessage().substring(1).split(" ")[0].toLowerCase();
        if (msg.contains(":")) msg = msg.substring(msg.indexOf(':') + 1);
        for (String b : plugin.getConfig().getString("combat.blocked-commands", "").split(",")) {
            if (!b.isBlank() && b.trim().equalsIgnoreCase(msg)) {
                e.setCancelled(true);
                p.sendMessage(Util.mm("<red>Nie możesz użyć tej komendy podczas walki."));
                return;
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        if (!on() || !plugin.getConfig().getBoolean("combat.kill-on-logout", true)) return;
        Player p = e.getPlayer();
        if (!tagged(p) || p.isDead()) return;
        until.remove(p.getUniqueId());
        punished.add(p.getUniqueId());
        plugin.broadcast("<red>" + plugin.invis().label(p) + " <gray>wylogował się w trakcie walki i ginie.");
        plugin.logs().log("combat", p.getName() + " wylogował się w walce");
        p.setHealth(0);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        until.remove(e.getEntity().getUniqueId());
        punished.remove(e.getEntity().getUniqueId());
    }
}
