package pl.eventsmp;

import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/** Fabryka ustawień używanych w oknach panelu. */
public final class Settings {

    private Settings() {}

    // ------------------------------------------------------------ podstawowe

    public static Setting toggle(String label, String desc, BooleanSupplier get, Consumer<Boolean> set) {
        return new Setting() {
            public ItemStack icon() {
                boolean v = get.getAsBoolean();
                return AdminGui.icon(v ? Material.LIME_DYE : Material.GRAY_DYE,
                        "<yellow>" + label + ": " + (v ? "<green>TAK" : "<red>NIE"),
                        "<gray>" + desc, "<yellow>Kliknij, aby przełączyć");
            }

            public void click(InventoryClickEvent e, SettingsGui g) {
                set.accept(!get.getAsBoolean());
                g.changed();
            }
        };
    }

    public static Setting number(String label, String desc, DoubleSupplier get, DoubleConsumer set,
                                 double small, double big, double min, double max, boolean integer) {
        return new Setting() {
            public ItemStack icon() {
                return AdminGui.icon(Material.COMPARATOR,
                        "<yellow>" + label + ": <white>" + Util.num(get.getAsDouble()),
                        "<gray>" + desc,
                        "<yellow>LPM/PPM <gray>±" + Util.num(small) + "   <yellow>Shift <gray>±" + Util.num(big),
                        "<yellow>Q <gray>wpisz dokładną wartość");
            }

            public void click(InventoryClickEvent e, SettingsGui g) {
                ClickType c = e.getClick();
                if (c == ClickType.DROP || c == ClickType.CONTROL_DROP) {
                    g.plugin().prompts().ask(g.player(),
                            "<yellow>Wpisz wartość od <white>" + Util.num(min) + "<yellow> do <white>" + Util.num(max) + "<yellow>:",
                            t -> {
                                double v = Double.parseDouble(t.replace(',', '.'));
                                set.accept(clamp(v, min, max, integer));
                                g.save();
                            }, g::reopen);
                    return;
                }
                double d = switch (c) {
                    case LEFT -> small;
                    case RIGHT -> -small;
                    case SHIFT_LEFT -> big;
                    case SHIFT_RIGHT -> -big;
                    default -> 0;
                };
                if (d == 0) return;
                double v = Math.round((get.getAsDouble() + d) * 1000.0) / 1000.0;
                set.accept(clamp(v, min, max, integer));
                g.changed();
            }
        };
    }

    private static double clamp(double v, double min, double max, boolean integer) {
        v = Math.max(min, Math.min(max, v));
        return integer ? Math.round(v) : v;
    }

    public static Setting cycle(String label, String desc, Supplier<String> get, Consumer<String> set,
                                Supplier<List<String>> options) {
        return new Setting() {
            public ItemStack icon() {
                return AdminGui.icon(Material.COMPASS, "<yellow>" + label + ": <white>" + get.get(),
                        "<gray>" + desc, "<yellow>LPM <gray>następna  <yellow>PPM <gray>poprzednia");
            }

            public void click(InventoryClickEvent e, SettingsGui g) {
                List<String> opts = options.get();
                if (opts.isEmpty()) return;
                int i = opts.indexOf(get.get());
                int step = e.getClick() == ClickType.RIGHT || e.getClick() == ClickType.SHIFT_RIGHT ? -1 : 1;
                i = ((i + step) % opts.size() + opts.size()) % opts.size();
                set.accept(opts.get(i));
                g.changed();
            }
        };
    }

    public static Setting text(String label, String desc, Supplier<String> get, Consumer<String> set) {
        return new Setting() {
            public ItemStack icon() {
                String v = get.get();
                return AdminGui.icon(Material.NAME_TAG, "<yellow>" + label + ": <white>" + (v == null || v.isEmpty() ? "(puste)" : v),
                        "<gray>" + desc, "<yellow>Kliknij, aby wpisać na czacie");
            }

            public void click(InventoryClickEvent e, SettingsGui g) {
                g.plugin().prompts().ask(g.player(), "<yellow>Wpisz nową wartość dla <white>" + label + "<yellow> (<white>-<yellow> czyści):",
                        t -> {
                            set.accept(t.equals("-") ? "" : t);
                            g.save();
                        }, g::reopen);
            }
        };
    }

    public static Setting material(String label, String desc, Supplier<Material> get, Consumer<Material> set,
                                   boolean blockOnly) {
        return new Setting() {
            public ItemStack icon() {
                Material m = get.get();
                return AdminGui.icon(m != null && m.isItem() ? m : Material.CHEST,
                        "<yellow>" + label + ": <white>" + (m == null ? "?" : m.name()),
                        "<gray>" + desc, "<yellow>Weź przedmiot do ręki i kliknij");
            }

            public void click(InventoryClickEvent e, SettingsGui g) {
                Material m = g.player().getInventory().getItemInMainHand().getType();
                if (m.isAir() || (blockOnly && !m.isBlock())) {
                    g.plugin().send(g.player(), "<red>Weź do ręki " + (blockOnly ? "blok." : "przedmiot."));
                    return;
                }
                set.accept(m);
                g.changed();
            }
        };
    }

    /** Zwykły przycisk wykonujący akcję. */
    public static Setting action(ItemStack icon, Consumer<InventoryClickEvent> act) {
        return new Setting() {
            public ItemStack icon() { return icon; }
            public void click(InventoryClickEvent e, SettingsGui g) { act.accept(e); }
        };
    }

    /** Przycisk z dynamiczną ikoną i dostępem do okna (np. odświeżenie po akcji). */
    public static Setting dynamic(Supplier<ItemStack> icon, BiConsumer<InventoryClickEvent, SettingsGui> act) {
        return new Setting() {
            public ItemStack icon() { return icon.get(); }
            public void click(InventoryClickEvent e, SettingsGui g) { act.accept(e, g); }
        };
    }

    /** Przycisk otwierający inne okno. */
    public static Setting open(EventSmpPlugin p, ItemStack icon, Supplier<AdminGui> next) {
        return action(icon, e -> org.bukkit.Bukkit.getScheduler().runTask(p, () -> next.get().open()));
    }

    // ------------------------------------------------------------ powiązane z config.yml

    public static Setting cfgToggle(EventSmpPlugin p, String path, String label, String desc) {
        return toggle(label, desc, () -> p.getConfig().getBoolean(path), v -> p.getConfig().set(path, v));
    }

    public static Setting cfgNumber(EventSmpPlugin p, String path, String label, String desc,
                                    double small, double big, double min, double max, boolean integer) {
        return number(label, desc, () -> p.getConfig().getDouble(path),
                v -> { if (integer) p.getConfig().set(path, (long) v); else p.getConfig().set(path, v); },
                small, big, min, max, integer);
    }

    public static Setting cfgCycle(EventSmpPlugin p, String path, String label, String desc, Supplier<List<String>> options) {
        return cycle(label, desc, () -> p.getConfig().getString(path, ""), v -> p.getConfig().set(path, v), options);
    }

    public static Setting cfgText(EventSmpPlugin p, String path, String label, String desc) {
        return text(label, desc, () -> p.getConfig().getString(path, ""), v -> p.getConfig().set(path, v));
    }

    public static Setting cfgMaterial(EventSmpPlugin p, String path, String label, String desc, boolean blockOnly) {
        return material(label, desc, () -> Material.matchMaterial(p.getConfig().getString(path, "STONE")),
                v -> p.getConfig().set(path, v.name()), blockOnly);
    }

    public static FileConfiguration cfg(EventSmpPlugin p) {
        return p.getConfig();
    }
}
