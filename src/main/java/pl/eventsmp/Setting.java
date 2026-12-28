package pl.eventsmp;

import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

public interface Setting {
    ItemStack icon();
    void click(InventoryClickEvent e, SettingsGui gui);
}
