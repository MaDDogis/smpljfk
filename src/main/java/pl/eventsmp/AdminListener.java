package pl.eventsmp;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;

public class AdminListener implements Listener {

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder() instanceof AdminGui g)) return;

        if (g.requiresAdmin() && !e.getWhoClicked().hasPermission("eventsmp.admin")) {
            e.setCancelled(true);
            e.getWhoClicked().closeInventory();
            return;
        }
        if (e.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
            e.setCancelled(true);
            return;
        }
        int raw = e.getRawSlot();
        if (raw >= 0 && raw < top.getSize()) {
            if (g.isEditable(raw)) return;
            e.setCancelled(true);
            g.dispatch(e);
        } else if (!g.allowsBottom()) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder() instanceof AdminGui g)) return;
        for (int raw : e.getRawSlots()) {
            if (raw < top.getSize() && !g.isEditable(raw)) {
                e.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (e.getInventory().getHolder() instanceof AdminGui g) g.onClose(e);
    }
}
