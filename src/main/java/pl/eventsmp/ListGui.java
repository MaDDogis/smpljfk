package pl.eventsmp;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Uniwersalna lista ze stronicowaniem. */
public class ListGui extends AdminGui {

    public record Entry(ItemStack icon, Consumer<InventoryClickEvent> click, boolean refresh) {}

    private static final int PER = 45;

    private final Supplier<List<Entry>> entries;
    private final Runnable back;
    private final String newLabel;
    private final Runnable onNew;
    private final boolean admin;
    private int page = 0;

    public ListGui(EventSmpPlugin plugin, Player player, String title, Supplier<List<Entry>> entries,
                   Runnable back, String newLabel, Runnable onNew, boolean admin) {
        super(plugin, player);
        this.entries = entries;
        this.back = back;
        this.newLabel = newLabel;
        this.onNew = onNew;
        this.admin = admin;
        create(54, title);
        render();
    }

    @Override
    public boolean requiresAdmin() { return admin; }

    public void render() {
        clear();
        List<Entry> list = entries.get();
        int pages = Math.max(1, (list.size() + PER - 1) / PER);
        if (page >= pages) page = pages - 1;

        for (int i = 0; i < PER; i++) {
            int idx = page * PER + i;
            if (idx >= list.size()) break;
            Entry en = list.get(idx);
            set(i, en.icon(), e -> {
                en.click().accept(e);
                if (en.refresh()) render();
            });
        }
        if (page > 0) set(45, icon(Material.ARROW, "<yellow>« Poprzednia"), e -> { page--; render(); });
        if (page < pages - 1) set(53, icon(Material.ARROW, "<yellow>Następna »"), e -> { page++; render(); });
        if (back != null) set(49, icon(Material.OAK_DOOR, "<red>Wróć"), e -> later(back));
        if (onNew != null) set(47, icon(Material.EMERALD, newLabel), e -> onNew.run());
        set(51, icon(Material.PAPER, "<gray>Strona <white>" + (page + 1) + "<gray>/<white>" + pages), null);
        fill(45, 54);
    }
}
