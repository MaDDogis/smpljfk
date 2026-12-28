package pl.eventsmp;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Baza wszystkich okien (panel admina i okna publiczne). */
public abstract class AdminGui implements InventoryHolder {

    protected final EventSmpPlugin plugin;
    protected final Player player;
    protected Inventory inv;
    private final Map<Integer, Consumer<InventoryClickEvent>> actions = new HashMap<>();

    protected AdminGui(EventSmpPlugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
    }

    protected void create(int size, String titleMM) {
        inv = Bukkit.createInventory(this, size, EventSmpPlugin.MM.deserialize(titleMM));
    }

    protected void clear() {
        inv.clear();
        actions.clear();
    }

    protected void set(int slot, ItemStack it, Consumer<InventoryClickEvent> action) {
        inv.setItem(slot, it);
        if (action != null) actions.put(slot, action);
    }

    protected void fill(int from, int to) {
        ItemStack f = icon(Material.GRAY_STAINED_GLASS_PANE, "<gray> ");
        for (int i = from; i < to; i++) if (inv.getItem(i) == null) inv.setItem(i, f);
    }

    protected void later(Runnable r) {
        Bukkit.getScheduler().runTask(plugin, r);
    }

    public void open() {
        player.openInventory(inv);
    }

    @Override
    public Inventory getInventory() {
        return inv;
    }

    public void dispatch(InventoryClickEvent e) {
        Consumer<InventoryClickEvent> a = actions.get(e.getRawSlot());
        if (a != null) a.accept(e);
    }

    /** Czy okno wymaga uprawnienia eventsmp.admin. */
    public boolean requiresAdmin() { return true; }

    public boolean isEditable(int rawSlot) { return false; }

    public boolean allowsBottom() { return false; }

    public void onClose(InventoryCloseEvent e) {}

    public EventSmpPlugin plugin() { return plugin; }

    public Player player() { return player; }

    // ------------------------------------------------------------ pomocnicze

    public static ItemStack icon(Material m, String name, String... lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Util.mm(name));
        if (lore.length > 0) {
            List<Component> l = new ArrayList<>();
            for (String s : lore) l.add(Util.mm(s));
            meta.lore(l);
        }
        it.setItemMeta(meta);
        return it;
    }

    public static ItemStack withLore(ItemStack it, String... lines) {
        ItemMeta m = it.getItemMeta();
        List<Component> lore = m.lore() == null ? new ArrayList<>() : new ArrayList<>(m.lore());
        for (String l : lines) lore.add(Util.mm(l));
        m.lore(lore);
        it.setItemMeta(m);
        return it;
    }
}
