package pl.eventsmp;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Wpisywanie wartości na czacie (nazwa, liczba, adres webhooka itp.). */
public class Prompts implements Listener {

    private record Pending(Consumer<String> handler, Runnable after) {}

    private final EventSmpPlugin plugin;
    private final Map<UUID, Pending> pending = new ConcurrentHashMap<>();

    public Prompts(EventSmpPlugin plugin) {
        this.plugin = plugin;
    }

    public void ask(Player p, String questionMM, Consumer<String> handler, Runnable after) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            p.closeInventory();
            pending.put(p.getUniqueId(), new Pending(handler, after));
            plugin.send(p, questionMM);
            plugin.send(p, "<gray>Wpisz to na czacie. Napisz <white>anuluj<gray>, aby przerwać.");
        });
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent e) {
        Pending pd = pending.remove(e.getPlayer().getUniqueId());
        if (pd == null) return;
        e.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(e.message()).trim();
        Bukkit.getScheduler().runTask(plugin, () -> {
            Player p = e.getPlayer();
            if (!text.equalsIgnoreCase("anuluj")) {
                try {
                    pd.handler().accept(text);
                } catch (Exception ex) {
                    plugin.send(p, "<red>Błąd: " + ex.getMessage());
                }
            }
            if (pd.after() != null) pd.after().run();
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        pending.remove(e.getPlayer().getUniqueId());
    }
}
