package pl.eventsmp;

import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;

import java.time.Duration;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Odliczanie, pokaz fajerwerków i prezenty o północy 1 stycznia. */
public class NewYearManager {

    private static final List<Color> COLORS = List.of(Color.RED, Color.ORANGE, Color.YELLOW, Color.LIME,
            Color.AQUA, Color.BLUE, Color.FUCHSIA, Color.WHITE, Color.PURPLE);
    private static final List<FireworkEffect.Type> TYPES = List.of(FireworkEffect.Type.BALL,
            FireworkEffect.Type.BALL_LARGE, FireworkEffect.Type.STAR, FireworkEffect.Type.BURST);

    private final EventSmpPlugin plugin;
    private int lastYear = 0;
    private long lastCount = -1;

    public NewYearManager(EventSmpPlugin plugin) {
        this.plugin = plugin;
        this.lastYear = ZonedDateTime.now(zone()).getYear();
    }

    private ZoneId zone() {
        try {
            return ZoneId.of(plugin.getConfig().getString("newyear.zone", "Europe/Warsaw"));
        } catch (Exception e) {
            return ZoneId.systemDefault();
        }
    }

    /** Wywoływane co sekundę. */
    public void tick() {
        if (!plugin.getConfig().getBoolean("newyear.enabled", true)) return;
        ZoneId z = zone();
        ZonedDateTime now = ZonedDateTime.now(z);
        int y = now.getYear();
        if (y > lastYear) {
            lastYear = y;
            celebrate(y);
            return;
        }
        if (!plugin.getConfig().getBoolean("newyear.countdown", true)) return;
        ZonedDateTime next = ZonedDateTime.of(y + 1, 1, 1, 0, 0, 0, 0, z);
        long rem = Duration.between(now, next).getSeconds();
        if (rem > 0 && rem <= 10 && rem != lastCount) {
            lastCount = rem;
            if (rem == 10) plugin.broadcast("<gold>🎆 Za <white>10 sekund<gold> Nowy Rok!");
            countdown((int) rem);
        }
    }

    public void countdown(int n) {
        Title t = Title.title(Util.mm("<gold><bold>" + n), Util.mm("<yellow>do Nowego Roku"),
                Title.Times.times(Duration.ZERO, Duration.ofMillis(900), Duration.ofMillis(100)));
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.showTitle(t);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 0.8f + (10 - n) * 0.06f);
        }
    }

    public void testCountdown() {
        for (int n = 10; n >= 1; n--) {
            final int k = n;
            Bukkit.getScheduler().runTaskLater(plugin, () -> countdown(k), (10 - n) * 20L);
        }
    }

    public void celebrate(int year) {
        plugin.broadcast("<gold><bold>🎆 Szczęśliwego Nowego Roku " + year + "! 🎆");
        Title t = Title.title(Util.mm("<gold><bold>Szczęśliwego Nowego Roku!"), Util.mm("<yellow>" + year),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(4), Duration.ofMillis(800)));
        String table = plugin.getConfig().getString("newyear.gift-table", "noworoczny");
        boolean gift = table != null && !table.isBlank() && !table.equals("-");
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.showTitle(t);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
            show(p, 10);
            if (gift) {
                List<ItemStack> loot = plugin.loot().roll(table);
                for (ItemStack it : loot) Util.give(p, it);
                if (!loot.isEmpty()) plugin.send(p, "<gold>Dostałeś noworoczny prezent! 🎁");
            }
        }
        plugin.logs().log("season", "Noworoczna północ " + year + " – pokaz dla " + Bukkit.getOnlinePlayers().size() + " graczy");
    }

    /** Pokaz fajerwerków wokół gracza. */
    public void show(Player p, int count) {
        for (int i = 0; i < count; i++) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!p.isOnline()) return;
                ThreadLocalRandom r = ThreadLocalRandom.current();
                World w = p.getWorld();
                Location l = p.getLocation().add(r.nextInt(-7, 8), 0, r.nextInt(-7, 8));
                w.spawn(l, Firework.class, f -> {
                    FireworkMeta m = f.getFireworkMeta();
                    m.addEffect(FireworkEffect.builder()
                            .with(TYPES.get(r.nextInt(TYPES.size())))
                            .withColor(COLORS.get(r.nextInt(COLORS.size())), COLORS.get(r.nextInt(COLORS.size())))
                            .withFade(COLORS.get(r.nextInt(COLORS.size())))
                            .trail(r.nextBoolean())
                            .flicker(r.nextBoolean())
                            .build());
                    m.setPower(1 + r.nextInt(2));
                    f.setFireworkMeta(m);
                });
            }, i * 8L);
        }
    }
}
