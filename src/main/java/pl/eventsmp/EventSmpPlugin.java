package pl.eventsmp;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class EventSmpPlugin extends JavaPlugin {

    public static final MiniMessage MM = MiniMessage.miniMessage();

    public NamespacedKey keyHolo, keyBoss, keyMinion, keyHeadTarget, keyHeadReward, keyHeadPosters,
            keyHeadId, keyBoard, keyTracker, keyNpc;

    private Prompts prompts;
    private LogService logs;
    private StatsManager stats;
    private LootManager loot;
    private GraveManager graves;
    private AirdropManager airdrops;
    private BossManager bosses;
    private BorderManager border;
    private BountyManager bounty;
    private QuestManager quests;
    private InvisibilityManager invis;
    private NewYearManager newYear;
    private int tickCount = 0;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        keyHolo = new NamespacedKey(this, "holo");
        keyBoss = new NamespacedKey(this, "boss");
        keyMinion = new NamespacedKey(this, "minion");
        keyHeadTarget = new NamespacedKey(this, "head_target");
        keyHeadReward = new NamespacedKey(this, "head_reward");
        keyHeadPosters = new NamespacedKey(this, "head_posters");
        keyHeadId = new NamespacedKey(this, "head_id");
        keyBoard = new NamespacedKey(this, "board");
        keyTracker = new NamespacedKey(this, "tracker");
        keyNpc = new NamespacedKey(this, "npc");

        logs = new LogService(this);
        stats = new StatsManager(this);
        loot = new LootManager(this);
        border = new BorderManager(this);
        graves = new GraveManager(this);
        airdrops = new AirdropManager(this);
        bosses = new BossManager(this);
        bounty = new BountyManager(this);
        quests = new QuestManager(this);
        invis = new InvisibilityManager(this);
        newYear = new NewYearManager(this);
        prompts = new Prompts(this);

        Bukkit.getPluginManager().registerEvents(prompts, this);
        Bukkit.getPluginManager().registerEvents(new AdminListener(), this);
        Bukkit.getPluginManager().registerEvents(new CoreListener(this), this);
        Bukkit.getPluginManager().registerEvents(stats, this);
        Bukkit.getPluginManager().registerEvents(graves, this);
        Bukkit.getPluginManager().registerEvents(airdrops, this);
        Bukkit.getPluginManager().registerEvents(bosses, this);
        Bukkit.getPluginManager().registerEvents(bounty, this);
        Bukkit.getPluginManager().registerEvents(quests, this);
        Bukkit.getPluginManager().registerEvents(invis, this);

        EsmpCommand esmp = new EsmpCommand(this);
        getCommand("esmp").setExecutor(esmp);
        getCommand("esmp").setTabCompleter(esmp);
        BountyCommand bc = new BountyCommand(this);
        getCommand("bounty").setExecutor(bc);
        getCommand("bounty").setTabCompleter(bc);

        getCommand("quests").setExecutor(new QuestCommand(this));

        Bukkit.getScheduler().runTaskTimer(this, this::tick, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            stats.save();
            graves.save();
            quests.saveData();
        }, 6000L, 6000L);

        getLogger().info("EventSMP włączony. Panel admina: /esmp admin");
    }

    private void tick() {
        tickCount++;
        try {
            graves.tick();
            airdrops.tick();
            bosses.tick();
            bounty.tick(tickCount);
            stats.tick(tickCount);
            quests.tick(tickCount);
            invis.tick();
            newYear.tick();
        } catch (Exception ex) {
            getLogger().warning("Błąd w cyklu: " + ex);
        }
    }

    @Override
    public void onDisable() {
        if (stats != null) stats.save();
        if (graves != null) graves.save();
        if (airdrops != null) airdrops.save();
        if (bounty != null) bounty.save();
        if (quests != null) quests.saveData();
        if (invis != null) invis.shutdown();
        if (bosses != null) bosses.shutdown();
    }

    public void reload() {
        reloadConfig();
        loot.load();
        bosses.load();
        quests.load();
    }

    // ------------------------------------------------------------ gettery

    public Prompts prompts() { return prompts; }
    public LogService logs() { return logs; }
    public StatsManager stats() { return stats; }
    public LootManager loot() { return loot; }
    public GraveManager graves() { return graves; }
    public AirdropManager airdrops() { return airdrops; }
    public BossManager bosses() { return bosses; }
    public BorderManager border() { return border; }
    public BountyManager bounty() { return bounty; }
    public QuestManager quests() { return quests; }
    public InvisibilityManager invis() { return invis; }
    public NewYearManager newYear() { return newYear; }

    // ------------------------------------------------------------ wiadomości

    private String prefix() {
        return getConfig().getString("prefix", "");
    }

    public void send(CommandSender to, String mm) {
        to.sendMessage(MM.deserialize(prefix() + mm));
    }

    public void broadcast(String mm) {
        Bukkit.broadcast(MM.deserialize(prefix() + mm));
    }

    public boolean isProtected(Block b) {
        return graves.has(b) || airdrops.has(b) || bounty.isBoard(b);
    }

    public Set<UUID> activeHolos() {
        Set<UUID> s = new HashSet<>(graves.holoIds());
        s.addAll(airdrops.holoIds());
        return s;
    }
}
