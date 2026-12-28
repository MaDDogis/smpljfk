package pl.eventsmp;

import org.bukkit.entity.EntityType;

import java.util.ArrayList;
import java.util.List;

public class NpcDef {

    public final String id;
    public String name;
    public EntityType type = EntityType.VILLAGER;
    public String world = "world";
    public double x, y, z;
    public float yaw;
    public List<String> dialog = new ArrayList<>();
    public String particle = "NONE";
    public String action = "QUESTS";   // QUESTS / SHOP / FUND

    public NpcDef(String id) {
        this.id = id;
        this.name = "<gold><bold>" + id;
    }
}
