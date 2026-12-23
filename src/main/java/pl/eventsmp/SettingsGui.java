package pl.eventsmp;

import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

/** Okno z listą ustawień (przełączniki, liczby, wybory, teksty, akcje). */
public class SettingsGui extends AdminGui {

    private static final int[] SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43};

    private final List<Setting> settings;
    private final Runnable back;
    private final Runnable onSave;

    public SettingsGui(EventSmpPlugin plugin, Player player, String title, List<Setting> settings,
                       Runnable back, Runnable onSave) {
        super(plugin, player);
        this.settings = settings;
        this.back = back;
        this.onSave = onSave;
        create(54, title);
        render();
    }

    public void render() {
        clear();
        for (int i = 0; i < settings.size() && i < SLOTS.length; i++) {
            Setting s = settings.get(i);
            set(SLOTS[i], s.icon(), e -> s.click(e, this));
        }
        if (back != null) set(49, icon(Material.OAK_DOOR, "<red>Wróć"), e -> later(back));
        else set(49, icon(Material.BARRIER, "<red>Zamknij"), e -> later(player::closeInventory));
        fill(0, 54);
    }

    /** Zapis po zmianie (bez przerysowania). */
    public void save() {
        if (onSave != null) onSave.run();
    }

    /** Zapis i przerysowanie okna. */
    public void changed() {
        save();
        render();
    }

    public void reopen() {
        render();
        open();
    }
}
