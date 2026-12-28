package pl.eventsmp;

import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

/** Okno rozmowy z NPC: lista jego questów (publiczne). */
public class NpcQuestGui extends AdminGui {

    private static final int[] SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43};

    private final NpcDef npc;

    public NpcQuestGui(EventSmpPlugin plugin, Player player, NpcDef npc) {
        super(plugin, player);
        this.npc = npc;
        create(54, npc.name);
        render();
    }

    @Override
    public boolean requiresAdmin() { return false; }

    private void render() {
        clear();
        List<QuestDef> list = plugin.quests().questsOf(npc.id);
        QuestManager qm = plugin.quests();
        for (int i = 0; i < list.size() && i < SLOTS.length; i++) {
            QuestDef q = list.get(i);
            set(SLOTS[i], qm.icon(player, q, false), e -> {
                switch (qm.status(player, q)) {
                    case AVAILABLE -> qm.accept(player, q);
                    case ACTIVE -> qm.turnIn(player, q);
                    case COMMUNITY, CLAIMABLE -> qm.communityClick(player, q);
                    default -> { }
                }
                render();
            });
        }
        if (list.isEmpty()) set(22, icon(Material.BARRIER, "<gray>Ten NPC nie ma teraz żadnych zadań."), null);
        set(49, icon(Material.OAK_DOOR, "<red>Zamknij"), e -> later(player::closeInventory));
        fill(0, 54);
    }
}
