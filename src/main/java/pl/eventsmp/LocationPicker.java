package pl.eventsmp;

import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.concurrent.ThreadLocalRandom;

/** Losuje bezpieczne miejsce na powierzchni w obszarze eventów. */
public final class LocationPicker {

    private LocationPicker() {}

    public static Location pick(EventSmpPlugin plugin) {
        FileConfiguration c = plugin.getConfig();
        World w = Bukkit.getWorld(c.getString("area.world", "world"));
        if (w == null) w = Bukkit.getWorlds().get(0);

        double cx = c.getDouble("area.center-x", 0);
        double cz = c.getDouble("area.center-z", 0);
        double r = c.getDouble("area.radius", 0);
        WorldBorder wb = w.getWorldBorder();
        if (r <= 0) {
            cx = wb.getCenter().getX();
            cz = wb.getCenter().getZ();
            r = wb.getSize() / 2.0 - 20;
        }
        if (r < 5) r = 5;

        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 0; i < 40; i++) {
            double ang = rnd.nextDouble() * Math.PI * 2;
            double dist = Math.sqrt(rnd.nextDouble()) * r;
            int x = (int) (cx + Math.cos(ang) * dist);
            int z = (int) (cz + Math.sin(ang) * dist);
            if (!wb.isInside(new Location(w, x, 64, z))) continue;
            Block top = w.getHighestBlockAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
            Material m = top.getType();
            if (top.isLiquid() || m == Material.LAVA || m == Material.BEDROCK || Tag.LEAVES.isTagged(m)) continue;
            Location loc = top.getLocation().add(0, 1, 0);
            if (!loc.getBlock().getType().isAir()) continue;
            return loc;
        }
        return null;
    }

    /** Współrzędne pokazywane graczom zależnie od trybu (EXACT / APPROX / NONE). */
    public static String reveal(String mode, Location loc, int approxRadius) {
        switch (mode == null ? "" : mode.toUpperCase()) {
            case "EXACT":
                return "na <white>" + Util.coords(loc);
            case "APPROX":
                ThreadLocalRandom r = ThreadLocalRandom.current();
                int ox = r.nextInt(-approxRadius, approxRadius + 1);
                int oz = r.nextInt(-approxRadius, approxRadius + 1);
                return "w okolicy <white>" + (loc.getBlockX() + ox) + ", " + (loc.getBlockZ() + oz)
                        + " <gray>(±" + approxRadius + " bloków)";
            default:
                return "<white>gdzieś na mapie";
        }
    }
}
