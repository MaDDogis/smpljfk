package pl.eventsmp;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldBorder;

public class BorderManager {

    private final EventSmpPlugin plugin;

    public BorderManager(EventSmpPlugin plugin) {
        this.plugin = plugin;
    }

    public World world() {
        World w = Bukkit.getWorld(plugin.getConfig().getString("area.world", "world"));
        return w != null ? w : Bukkit.getWorlds().get(0);
    }

    public double size() {
        return world().getWorldBorder().getSize();
    }

    public void setSize(double size, long seconds) {
        double max = plugin.getConfig().getDouble("border.max-size", 20000);
        size = Math.max(1, Math.min(max, size));
        WorldBorder wb = world().getWorldBorder();
        wb.setSize(size, Math.max(0, seconds));
        plugin.broadcast("<gold>⚠ Granica świata zmienia rozmiar na <white>" + Util.num(size)
                + "<gold> bloków" + (seconds > 0 ? " (w ciągu " + Util.dur(seconds) + ")." : "."));
        plugin.logs().log("border", "Granica: rozmiar " + Util.num(size) + ", czas " + seconds + "s");
    }

    public void expand(double blocks, long seconds) {
        setSize(size() + blocks, seconds);
    }

    public void setCenter(Location loc) {
        world().getWorldBorder().setCenter(loc.getX(), loc.getZ());
        plugin.logs().log("border", "Nowy środek granicy: " + loc.getBlockX() + ", " + loc.getBlockZ());
    }
}
