package pl.eventsmp;

import com.destroystokyo.paper.event.server.AsyncTabCompleteEvent;
import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Anonimowość graczy z potionem niewidzialności: ukryty nick nad głową, brak na liście graczy
 * i w podpowiedziach komend, /msg do niewidzialnego "nie znajduje" gracza, a w komunikatach
 * o śmierci, na czacie i przy wejściu/wyjściu nick jest zamazany.
 */
public class InvisibilityManager implements Listener {

    private static final String TEAM = "esmp_invis";

    private final EventSmpPlugin plugin;
    private final Set<UUID> hidden = ConcurrentHashMap.newKeySet();
    private final Set<String> hiddenNames = ConcurrentHashMap.newKeySet();
    private final Set<UUID> inTeam = new HashSet<>();
    private final Set<UUID> unlisted = new HashSet<>();
    private final Map<UUID, String> prevTeam = new HashMap<>();

    public InvisibilityManager(EventSmpPlugin plugin) {
        this.plugin = plugin;
        Team t = team();
        for (String en : new ArrayList<>(t.getEntries())) t.removeEntry(en); // po restarcie
    }

    public Set<String> names() { return hiddenNames; }

    // ------------------------------------------------------------ pomocnicze

    private boolean canSeeAll(CommandSender s) {
        return s.hasPermission("eventsmp.admin") || s.hasPermission("eventsmp.invisibility.see");
    }

    private Team team() {
        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
        Team t = sb.getTeam(TEAM);
        if (t == null) t = sb.registerNewTeam(TEAM);
        t.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.NEVER);
        return t;
    }

    private static Component obf(Component c, String name) {
        return c.replaceText(TextReplacementConfig.builder()
                .matchLiteral(name)
                .replacement(Component.text(name).decorate(TextDecoration.OBFUSCATED))
                .build());
    }

    /** Usuwa kliknięcia, podpowiedzi po najechaniu i wstawianie nicku z całej wiadomości. */
    private static Component clean(Component c) {
        Component out = c.clickEvent(null).hoverEvent(null).insertion(null);
        List<Component> kids = new ArrayList<>();
        for (Component k : out.children()) kids.add(clean(k));
        out = out.children(kids);
        if (out instanceof TranslatableComponent t) {
            List<Component> args = new ArrayList<>();
            for (net.kyori.adventure.text.TranslationArgument a : t.arguments()) args.add(clean(a.asComponent()));
            out = t.arguments(args);
        }
        return out;
    }

    private static Component hide(Component c, String name) {
        return clean(obf(c, name));
    }

    /** Czy gracz jest teraz niewidzialny (potion). */
    public boolean isInvisible(Player p) {
        return plugin.getConfig().getBoolean("invisibility.enabled", true)
                && (hidden.contains(p.getUniqueId()) || p.hasPotionEffect(PotionEffectType.INVISIBILITY));
    }

    /** Czy grób tego gracza ma być anonimowy. */
    public boolean anonGrave(Player p) {
        return isInvisible(p) && plugin.getConfig().getBoolean("invisibility.anonymous-graves", true);
    }

    /** Nick do ogłoszeń: zamazany, jeśli gracz jest niewidzialny. */
    public String label(Player p) {
        if (isInvisible(p) && plugin.getConfig().getBoolean("invisibility.anonymous-announcements", true))
            return "<obfuscated>XXXXXXXX</obfuscated>";
        return p.getName();
    }

    private boolean cfg(String key) {
        FileConfiguration c = plugin.getConfig();
        return c.getBoolean("invisibility.enabled", true) && c.getBoolean("invisibility." + key, true);
    }

    private void setTag(Player p, boolean hide) {
        UUID id = p.getUniqueId();
        String n = p.getName();
        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
        if (hide && !inTeam.contains(id)) {
            Team prev = sb.getEntryTeam(n);
            if (prev != null && !prev.getName().equals(TEAM)) prevTeam.put(id, prev.getName());
            team().addEntry(n);
            inTeam.add(id);
        } else if (!hide && inTeam.remove(id)) {
            Team t = sb.getTeam(TEAM);
            if (t != null) t.removeEntry(n);
            String pn = prevTeam.remove(id);
            if (pn != null) {
                Team pt = sb.getTeam(pn);
                if (pt != null) pt.addEntry(n);
            }
        }
    }

    /** Przelicza stan ukrycia jednego gracza. */
    public void update(Player p) {
        FileConfiguration c = plugin.getConfig();
        boolean on = c.getBoolean("invisibility.enabled", true) && p.hasPotionEffect(PotionEffectType.INVISIBILITY);
        UUID id = p.getUniqueId();
        if (on) {
            hidden.add(id);
            hiddenNames.add(p.getName().toLowerCase());
        } else {
            hidden.remove(id);
            hiddenNames.remove(p.getName().toLowerCase());
        }
        setTag(p, on && c.getBoolean("invisibility.hide-nametag", true));

        boolean wantList = on && c.getBoolean("invisibility.hide-tablist", true);
        if (wantList && unlisted.add(id)) {
            for (Player v : Bukkit.getOnlinePlayers())
                if (!v.equals(p) && !canSeeAll(v)) v.unlistPlayer(p);
        } else if (!wantList && unlisted.remove(id)) {
            for (Player v : Bukkit.getOnlinePlayers()) v.listPlayer(p);
        }
    }

    public void tick() {
        for (Player p : Bukkit.getOnlinePlayers()) update(p);
    }

    public void shutdown() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            setTag(p, false);
            for (Player v : Bukkit.getOnlinePlayers()) v.listPlayer(p);
        }
        unlisted.clear();
        hidden.clear();
        hiddenNames.clear();
    }

    // ------------------------------------------------------------ zdarzenia

    @EventHandler
    public void onEffect(EntityPotionEffectEvent e) {
        if (e.getEntity() instanceof Player p) Bukkit.getScheduler().runTask(plugin, () -> update(p));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        // nowy widz nie widzi już ukrytych graczy
        if (!canSeeAll(p)) {
            for (UUID u : unlisted) {
                Player t = Bukkit.getPlayer(u);
                if (t != null && !t.equals(p)) p.unlistPlayer(t);
            }
        }
        if (cfg("hide-join-quit") && p.hasPotionEffect(PotionEffectType.INVISIBILITY)) {
            Component m = e.joinMessage();
            if (m != null) e.joinMessage(hide(m, p.getName()));
        }
        Bukkit.getScheduler().runTask(plugin, () -> update(p));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        if (cfg("hide-join-quit") && hidden.contains(id)) {
            Component m = e.quitMessage();
            if (m != null) e.quitMessage(hide(m, p.getName()));
        }
        setTag(p, false);
        unlisted.remove(id);
        hidden.remove(id);
        hiddenNames.remove(p.getName().toLowerCase());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent e) {
        if (!cfg("obfuscate-death")) return;
        Component msg = e.deathMessage();
        if (msg == null) return;
        Player victim = e.getEntity();
        Player killer = victim.getKiller();
        if (isInvisible(victim)) msg = hide(msg, victim.getName());
        if (killer != null && isInvisible(killer)) msg = hide(msg, killer.getName());
        e.deathMessage(msg);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        if (!cfg("obfuscate-chat")) return;
        if (!hidden.contains(e.getPlayer().getUniqueId())) return;
        e.renderer(ChatRenderer.viewerUnaware((source, name, message) ->
                Component.text("<")
                        .append(Component.text(source.getName()).decorate(TextDecoration.OBFUSCATED))
                        .append(Component.text("> "))
                        .append(message)));
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        if (!cfg("block-commands")) return;
        Player s = e.getPlayer();
        if (canSeeAll(s)) return;
        String[] parts = e.getMessage().substring(1).trim().split("\\s+");
        if (parts.length < 2) return;
        String cmd = parts[0].toLowerCase();
        int i = cmd.indexOf(':');
        if (i >= 0) cmd = cmd.substring(i + 1);
        Set<String> blocked = new HashSet<>(Arrays.asList(
                plugin.getConfig().getString("invisibility.blocked-commands", "msg,tell,w,whisper,m,t,pm,tpa,tpahere,tpask,call")
                        .toLowerCase().split("\\s*,\\s*")));
        if (!blocked.contains(cmd)) return;
        String target = parts[1].toLowerCase();
        if (hiddenNames.contains(target) && !target.equalsIgnoreCase(s.getName())) {
            e.setCancelled(true);
            s.sendMessage(Component.text("Nie znaleziono gracza.", net.kyori.adventure.text.format.NamedTextColor.RED));
        }
    }

    @EventHandler
    public void onTab(AsyncTabCompleteEvent e) {
        if (!cfg("hide-tablist")) return;
        CommandSender s = e.getSender();
        if (canSeeAll(s)) return;
        List<AsyncTabCompleteEvent.Completion> out = new ArrayList<>();
        boolean changed = false;
        for (AsyncTabCompleteEvent.Completion c : e.completions()) {
            String sug = c.suggestion().toLowerCase();
            if (hiddenNames.contains(sug) && !sug.equalsIgnoreCase(s.getName())) {
                changed = true;
                continue;
            }
            out.add(c);
        }
        if (changed) e.completions(out);
    }
}
