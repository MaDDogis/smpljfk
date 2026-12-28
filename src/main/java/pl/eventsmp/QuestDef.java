package pl.eventsmp;

import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class QuestDef {

    public enum Type { KILL, KILL_PLAYER, KILL_BOSS, MINE, DELIVER, VISIT }

    public final String id;
    public boolean enabled = true;
    public String npc = "";
    public String name;
    public String description = "";
    public Type type = Type.KILL;
    public String target = "ANY";
    public int amount = 5;

    // VISIT
    public String world = "";
    public int vx, vy, vz;
    public int radius = 10;

    public boolean community = false;   // wspólny cel całej wioski
    public int minTeam = 1;             // min. drużyna (wspólny cel / boss / wizyta)

    public String repeat = "ONCE";   // ONCE / DAILY / WEEKLY / ALWAYS
    public String requires = "";

    public int rewardXp;
    public int rewardCurrency;
    public String rewardCommand = "";
    public List<ItemStack> rewardItems = new ArrayList<>();

    public QuestDef(String id) {
        this.id = id;
        this.name = "<yellow>" + id;
    }
}
