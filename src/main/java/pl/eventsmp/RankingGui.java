package pl.eventsmp;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Publiczny ranking graczy (top 10 w wybranej kategorii). */
public class RankingGui extends AdminGui {

    private String stat;

    public RankingGui(EventSmpPlugin plugin, Player player, String stat) {
        super(plugin, player);
        this.stat = StatsManager.LABELS.containsKey(stat) ? stat : "mined";
        create(54, "<gold>Ranking");
        render();
    }

    @Override
    public boolean requiresAdmin() { return false; }

    private static Material iconFor(String key) {
        return switch (key) {
            case "mined" -> Material.DIAMOND_PICKAXE;
            case "mobs" -> Material.IRON_SWORD;
            case "pvp" -> Material.DIAMOND_SWORD;
            case "deaths" -> Material.SKELETON_SKULL;
            case "playtime" -> Material.CLOCK;
            case "bosses" -> Material.DRAGON_HEAD;
            case "airdrops" -> Material.CHEST;
            case "bounties" -> Material.GOLD_INGOT;
            case "quests" -> Material.BOOK;
            case "donated" -> Material.DIAMOND;
            default -> Material.ANVIL;
        };
    }

    private void render() {
        clear();
        int slot = 0;
        for (Map.Entry<String, String> en : StatsManager.LABELS.entrySet()) {
            String key = en.getKey();
            boolean sel = key.equals(stat);
            ItemStack it = icon(iconFor(key), (sel ? "<green><bold>" : "<yellow>") + en.getValue(),
                    sel ? "<gray>wybrana kategoria" : "<gray>Kliknij, aby zobaczyć");
            set(slot++, it, e -> { stat = key; render(); });
        }

        List<Map.Entry<UUID, Long>> top = plugin.stats().top(stat, 10);
        for (int i = 0; i < top.size(); i++) {
            UUID u = top.get(i).getKey();
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta m = (SkullMeta) head.getItemMeta();
            m.setOwningPlayer(Bukkit.getOfflinePlayer(u));
            m.displayName(Util.mm("<gold>#" + (i + 1) + " <white>" + plugin.stats().name(u)));
            m.lore(List.of(Util.mm("<gray>" + StatsManager.LABELS.get(stat) + ": <white>" + top.get(i).getValue())));
            head.setItemMeta(m);
            set(18 + i, head, null);
        }
        if (top.isEmpty()) set(22, icon(Material.BARRIER, "<gray>Brak wyników"), null);

        long mine = plugin.stats().get(player.getUniqueId(), stat);
        set(49, icon(Material.PAPER, "<yellow>Twój wynik: <white>" + mine,
                "<gray>Sezon: <white>" + (plugin.stats().seasonActive() ? plugin.stats().season() : "brak")), null);
        fill(0, 54);
    }
}
