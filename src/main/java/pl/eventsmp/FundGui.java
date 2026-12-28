package pl.eventsmp;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class FundGui extends AdminGui {

    public FundGui(EventSmpPlugin plugin, Player player) {
        super(plugin, player);
        create(54, "<gold>Fundusz Granicy");
        render();
    }

    @Override
    public boolean requiresAdmin() { return false; }

    private void render() {
        clear();
        FundManager f = plugin.fund();
        Material cur = plugin.bounty().currency();
        int total = f.total(), cost = f.cost();
        int filled = (int) Math.round(20.0 * total / cost);
        filled = Math.max(0, Math.min(20, filled));
        String bar = "<green>" + "█".repeat(filled) + "<dark_gray>" + "█".repeat(20 - filled);

        set(4, icon(Material.BARRIER, "<gold><bold>Granica świata",
                "<gray>Rozmiar teraz: <white>" + Util.num(plugin.border().size()),
                bar,
                "<gray>Postęp: <white>" + total + "/" + cost + " " + cur.name(),
                "<gray>Po zapełnieniu: <white>+" + f.blocks() + " bloków",
                "<gray>Dotąd rozszerzeń: <white>" + f.stage()), null);

        int[] amounts = {1, 10, 64, Integer.MAX_VALUE};
        String[] labels = {"1", "10", "64", "wszystkie"};
        int[] slots = {20, 21, 22, 23};
        for (int i = 0; i < 4; i++) {
            int a = amounts[i];
            ItemStack it = icon(cur.isItem() ? cur : Material.DIAMOND, "<aqua>Wpłać " + labels[i],
                    "<gray>Masz: <white>" + plugin.bounty().count(player, cur) + " " + cur.name());
            set(slots[i], it, e -> {
                f.donate(player, a);
                render();
            });
        }

        List<String> lore = new ArrayList<>();
        List<Map.Entry<UUID, Integer>> top = f.top(5);
        if (top.isEmpty()) lore.add("<gray>Jeszcze nikt nie wpłacił.");
        int i = 1;
        for (Map.Entry<UUID, Integer> en : top)
            lore.add("<gray>" + i++ + ". <white>" + f.name(en.getKey()) + " <gray>– " + en.getValue());
        set(31, icon(Material.PAPER, "<yellow>Najwięksi darczyńcy", lore.toArray(new String[0])), null);

        set(49, icon(Material.BARRIER, "<red>Zamknij"), e -> later(player::closeInventory));
        fill(0, 54);
    }
}
