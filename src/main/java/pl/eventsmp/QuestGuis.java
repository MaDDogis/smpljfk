package pl.eventsmp;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Dziennik questów (gracz) oraz edytory NPC i questów (admin). */
public final class QuestGuis {

    private QuestGuis() {}

    private static ItemStack ic(Material m, String n, String... l) {
        return AdminGui.icon(m, n, l);
    }

    private static void run(EventSmpPlugin plugin, Runnable r) {
        Bukkit.getScheduler().runTask(plugin, r);
    }

    // ================================================================ DZIENNIK (publiczny)

    public static AdminGui journal(EventSmpPlugin plugin, Player p) {
        return new ListGui(plugin, p, "<gold>Twoje questy",
                () -> {
                    List<ListGui.Entry> out = new ArrayList<>();
                    QuestManager qm = plugin.quests();
                    for (Map.Entry<String, Integer> en : new ArrayList<>(qm.data(p).active.entrySet())) {
                        QuestDef q = qm.quest(en.getKey());
                        if (q == null) {
                            qm.data(p).active.remove(en.getKey());
                            continue;
                        }
                        out.add(new ListGui.Entry(qm.icon(p, q, true), e -> {
                            if (e.getClick() == ClickType.SHIFT_RIGHT) qm.abandon(p, q);
                        }, true));
                    }
                    return out;
                }, null, null, null, false);
    }

    // ================================================================ ADMIN: HUB

    public static AdminGui hub(EventSmpPlugin plugin, Player p) {
        List<Setting> s = new ArrayList<>();
        s.add(Settings.open(plugin, ic(Material.VILLAGER_SPAWN_EGG, "<gold><bold>NPC", "<gray>Stawiaj i edytuj NPC"), () -> npcList(plugin, p)));
        s.add(Settings.open(plugin, ic(Material.WRITABLE_BOOK, "<gold><bold>Wszystkie questy", "<gray>Twórz i edytuj zadania"), () -> questList(plugin, p, null)));
        s.add(Settings.cfgNumber(plugin, "quests.max-active", "Maks. aktywnych questów", "Na jednego gracza", 1, 3, 1, 50, true));
        s.add(Settings.dynamic(() -> ic(Material.SNOW_BLOCK, "<aqua><bold>Paczka: Zimowa Wioska",
                "<gray>7 klimatycznych NPC i ok. 20 questów", "<gray>w duchu zimy i Nowego Roku.",
                "<gray>NPC staną w kółku wokół Ciebie.", "<yellow>Shift+LPM <gray>zainstaluj",
                "<yellow>Shift+PPM <gray>zaktualizuj questy do nowych wartości"), (e, g) -> {
            if (e.getClick() == ClickType.SHIFT_LEFT || e.getClick() == ClickType.SHIFT_RIGHT) {
                plugin.send(p, StarterPack.installWinter(plugin, p, e.getClick() == ClickType.SHIFT_RIGHT));
                g.reopen();
            }
        }));
        return new SettingsGui(plugin, p, "<gold>NPC i questy", s, () -> Menus.main(plugin, p).open(), plugin::saveConfig);
    }

    // ================================================================ ADMIN: NPC

    public static AdminGui npcList(EventSmpPlugin plugin, Player p) {
        return new ListGui(plugin, p, "<gold>NPC",
                () -> {
                    List<ListGui.Entry> out = new ArrayList<>();
                    for (NpcDef n : new ArrayList<>(plugin.quests().npcs())) {
                        Material egg = Material.matchMaterial(n.type.name() + "_SPAWN_EGG");
                        ItemStack icon = ic(egg != null ? egg : Material.VILLAGER_SPAWN_EGG, "<yellow>" + n.id,
                                "<gray>Nazwa: " + n.name,
                                "<gray>Pozycja: <white>" + (int) n.x + ", " + (int) n.y + ", " + (int) n.z,
                                "<gray>Questów: <white>" + plugin.quests().questsOf(n.id).size(),
                                "<yellow>Kliknij, aby edytować");
                        out.add(new ListGui.Entry(icon, e -> run(plugin, () -> npcEditor(plugin, p, n).open()), false));
                    }
                    return out;
                },
                () -> hub(plugin, p).open(), "<green>+ Nowy NPC (tu, gdzie stoisz)",
                () -> plugin.prompts().ask(p, "<yellow>Wpisz ID nowego NPC (małe litery, cyfry, _). Stanie tam, gdzie teraz stoisz:", t -> {
                    String id = t.toLowerCase();
                    if (!id.matches("[a-z0-9_]{1,32}") || plugin.quests().npc(id) != null)
                        throw new IllegalArgumentException("Niepoprawne lub zajęte ID.");
                    plugin.quests().createNpc(id, p.getLocation());
                }, () -> npcList(plugin, p).open()), true);
    }

    public static AdminGui npcEditor(EventSmpPlugin plugin, Player p, NpcDef n) {
        List<Setting> s = new ArrayList<>();
        s.add(Settings.text("Nazwa", "Format MiniMessage", () -> n.name, v -> { if (!v.isEmpty()) n.name = v; }));
        s.add(Settings.cycle("Wygląd (typ moba)", "Jakie stworzenie", () -> n.type.name(),
                v -> n.type = BossManager.type(v), () -> QuestManager.NPC_TYPES));
        s.add(Settings.cycle("Efekt wokół NPC", "Cząsteczki unoszące się nad NPC", () -> n.particle, v -> n.particle = v,
                () -> List.of("NONE", "SNOWFLAKE", "END_ROD", "HAPPY_VILLAGER", "FIREWORK", "NOTE", "HEART", "FLAME")));
        s.add(Settings.cycle("Funkcja NPC", "QUESTS = questy, SHOP = sklep za diamenty, FUND = fundusz granicy",
                () -> n.action, v -> n.action = v, () -> List.of("QUESTS", "SHOP", "FUND")));
        s.add(Settings.dynamic(() -> {
            List<String> lore = new ArrayList<>();
            lore.add("<gray>Linie dialogu (losowa przy kliknięciu):");
            for (String l : n.dialog) lore.add("  " + l);
            lore.add("<yellow>LPM <gray>dodaj  <yellow>PPM <gray>usuń ostatnią  <yellow>Shift+PPM <gray>wyczyść");
            return ic(Material.WRITABLE_BOOK, "<yellow>Dialog", lore.toArray(new String[0]));
        }, (e, g) -> {
            ClickType c = e.getClick();
            if (c == ClickType.LEFT || c == ClickType.SHIFT_LEFT) {
                plugin.prompts().ask(p, "<yellow>Wpisz linię dialogu (MiniMessage):", t -> {
                    n.dialog.add(t);
                    g.save();
                }, g::reopen);
            } else if (c == ClickType.RIGHT) {
                if (!n.dialog.isEmpty()) n.dialog.remove(n.dialog.size() - 1);
                g.changed();
            } else if (c == ClickType.SHIFT_RIGHT) {
                n.dialog.clear();
                g.changed();
            }
        }));
        s.add(Settings.action(ic(Material.ENDER_PEARL, "<aqua>Przenieś NPC tu", "<gray>Na Twoją pozycję i kierunek"), e -> {
            plugin.quests().moveNpc(n, p.getLocation());
            plugin.send(p, "<green>Przeniesiono NPC.");
        }));
        s.add(Settings.open(plugin, ic(Material.BOOK, "<gold>Questy tego NPC", "<gray>Liczba: <white>" + plugin.quests().questsOf(n.id).size()),
                () -> questList(plugin, p, n.id)));
        s.add(Settings.action(ic(Material.REPEATER, "<yellow>Przywołaj ponownie", "<gray>Gdyby NPC zniknął"), e -> plugin.quests().respawnNpc(n)));
        s.add(Settings.action(ic(Material.BARRIER, "<dark_red>Usuń NPC", "<yellow>Shift+PPM <gray>aby potwierdzić"), e -> {
            if (e.getClick() == ClickType.SHIFT_RIGHT) {
                plugin.quests().removeNpc(n.id);
                run(plugin, () -> npcList(plugin, p).open());
            }
        }));
        return new SettingsGui(plugin, p, "<gold>NPC: <white>" + n.id, s, () -> npcList(plugin, p).open(), () -> {
            plugin.quests().saveNpcs();
            plugin.quests().respawnNpc(n);
        });
    }

    // ================================================================ ADMIN: questy

    public static AdminGui questList(EventSmpPlugin plugin, Player p, String npcFilter) {
        return new ListGui(plugin, p, npcFilter == null ? "<gold>Wszystkie questy" : "<gold>Questy NPC: <white>" + npcFilter,
                () -> {
                    List<ListGui.Entry> out = new ArrayList<>();
                    for (QuestDef q : new ArrayList<>(plugin.quests().quests())) {
                        if (npcFilter != null && !q.npc.equals(npcFilter)) continue;
                        ItemStack icon = ic(q.enabled ? Material.BOOK : Material.GRAY_DYE, "<yellow>" + q.id,
                                "<gray>Nazwa: " + q.name,
                                "<gray>NPC: <white>" + (q.npc.isEmpty() ? "(brak)" : q.npc),
                                "<gray>Cel: <white>" + plugin.quests().objective(q),
                                "<yellow>Kliknij, aby edytować");
                        out.add(new ListGui.Entry(icon, e -> run(plugin, () -> questEditor(plugin, p, q, npcFilter).open()), false));
                    }
                    return out;
                },
                () -> {
                    if (npcFilter != null && plugin.quests().npc(npcFilter) != null) npcEditor(plugin, p, plugin.quests().npc(npcFilter)).open();
                    else hub(plugin, p).open();
                },
                "<green>+ Nowy quest",
                () -> {
                    java.util.concurrent.atomic.AtomicReference<QuestDef> created = new java.util.concurrent.atomic.AtomicReference<>();
                    plugin.prompts().ask(p, "<yellow>Wpisz ID nowego questa (małe litery, cyfry, _):", t -> {
                        String id = t.toLowerCase();
                        if (!id.matches("[a-z0-9_]{1,32}") || plugin.quests().quest(id) != null)
                            throw new IllegalArgumentException("Niepoprawne lub zajęte ID.");
                        created.set(plugin.quests().createQuest(id, npcFilter));
                    }, () -> {
                        if (created.get() != null) questEditor(plugin, p, created.get(), npcFilter).open();
                        else questList(plugin, p, npcFilter).open();
                    });
                }, true);
    }

    public static AdminGui questEditor(EventSmpPlugin plugin, Player p, QuestDef q, String npcFilter) {
        QuestManager qm = plugin.quests();
        List<Setting> s = new ArrayList<>();
        s.add(Settings.toggle("Włączony", "Wyłączony nie pokazuje się graczom", () -> q.enabled, v -> q.enabled = v));
        s.add(Settings.toggle("Wspólny cel (cała wioska)", "Wszyscy gracze zbierają wspólny postęp", () -> q.community, v -> q.community = v));
        s.add(Settings.number("Min. drużyna", "Wspólny cel: min. osób (limit wkładu = ilość ÷ drużyna). Boss/wizyta: ile osób naraz",
                () -> q.minTeam, v -> q.minTeam = (int) v, 1, 2, 1, 50, true));
        s.add(Settings.cycle("NPC", "Który NPC daje ten quest", () -> q.npc.isEmpty() ? "-" : q.npc,
                v -> q.npc = v.equals("-") ? "" : v, () -> {
                    List<String> o = new ArrayList<>();
                    o.add("-");
                    for (NpcDef n : qm.npcs()) o.add(n.id);
                    return o;
                }));
        s.add(Settings.text("Nazwa", "Format MiniMessage", () -> q.name, v -> { if (!v.isEmpty()) q.name = v; }));
        s.add(Settings.text("Opis", "Krótki tekst w opisie", () -> q.description, v -> q.description = v));
        s.add(Settings.cycle("Typ", "KILL, KILL_PLAYER, KILL_BOSS, MINE, DELIVER, VISIT", () -> q.type.name(),
                v -> q.type = QuestDef.Type.valueOf(v), () -> {
                    List<String> o = new ArrayList<>();
                    for (QuestDef.Type t : QuestDef.Type.values()) o.add(t.name());
                    return o;
                }));
        s.add(Settings.text("Cel", "KILL: ZOMBIE/ANY | BOSS: id/ANY | MINE: DIAMOND_ORE/ORES/LOGS/ANY | DELIVER: WHEAT",
                () -> q.target, v -> q.target = v.isEmpty() ? "ANY" : v.toUpperCase()));
        s.add(Settings.dynamic(() -> ic(Material.ITEM_FRAME, "<aqua>Cel z przedmiotu w ręce",
                "<gray>Ustawia cel na materiał z ręki (MINE/DELIVER)"), (e, g) -> {
            Material m = p.getInventory().getItemInMainHand().getType();
            if (m.isAir()) {
                plugin.send(p, "<red>Weź przedmiot do ręki.");
                return;
            }
            q.target = m.name();
            g.changed();
        }));
        s.add(Settings.number("Ilość", "Ile razy / sztuk", () -> q.amount, v -> q.amount = (int) v, 1, 10, 1, 100000, true));
        s.add(Settings.dynamic(() -> ic(Material.COMPASS, "<aqua>Cel wizyty = moja pozycja",
                "<gray>Dla typu VISIT", "<gray>Teraz: <white>" + (q.world.isEmpty() ? "brak" : q.vx + ", " + q.vy + ", " + q.vz)), (e, g) -> {
            q.world = p.getWorld().getName();
            q.vx = p.getLocation().getBlockX();
            q.vy = p.getLocation().getBlockY();
            q.vz = p.getLocation().getBlockZ();
            g.changed();
        }));
        s.add(Settings.number("Promień wizyty", "Jak blisko trzeba podejść", () -> q.radius, v -> q.radius = (int) v, 2, 10, 1, 500, true));
        s.add(Settings.cycle("Powtarzalność", "ONCE / DAILY / WEEKLY / ALWAYS", () -> q.repeat, v -> q.repeat = v,
                () -> List.of("ONCE", "DAILY", "WEEKLY", "ALWAYS")));
        s.add(Settings.cycle("Wymaga questa", "Łańcuch: najpierw musi być ukończony ten", () -> q.requires.isEmpty() ? "-" : q.requires,
                v -> q.requires = v.equals("-") ? "" : v, () -> {
                    List<String> o = new ArrayList<>();
                    o.add("-");
                    for (QuestDef x : qm.quests()) if (!x.id.equals(q.id)) o.add(x.id);
                    return o;
                }));
        s.add(Settings.number("Nagroda: XP", "Punkty doświadczenia", () -> q.rewardXp, v -> q.rewardXp = (int) v, 50, 500, 0, 1000000, true));
        s.add(Settings.number("Nagroda: waluta", "W walucie zleceń (np. diamenty)", () -> q.rewardCurrency, v -> q.rewardCurrency = (int) v, 1, 10, 0, 100000, true));
        s.add(Settings.text("Nagroda: komenda", "Wykonana z konsoli, {player} = nick", () -> q.rewardCommand, v -> q.rewardCommand = v));
        s.add(Settings.dynamic(() -> {
            List<String> lore = new ArrayList<>();
            lore.add("<gray>Przedmioty w nagrodzie: <white>" + q.rewardItems.size());
            for (ItemStack it : q.rewardItems) lore.add("<gray>  • <white>" + it.getAmount() + "x " + it.getType().name());
            lore.add("<yellow>LPM <gray>dodaj przedmiot z ręki");
            lore.add("<yellow>PPM <gray>usuń ostatni  <yellow>Shift+PPM <gray>wyczyść");
            return ic(Material.CHEST, "<gold>Nagroda: przedmioty", lore.toArray(new String[0]));
        }, (e, g) -> {
            ClickType c = e.getClick();
            if (c == ClickType.LEFT || c == ClickType.SHIFT_LEFT) {
                ItemStack hand = p.getInventory().getItemInMainHand();
                if (hand.getType().isAir()) {
                    plugin.send(p, "<red>Weź przedmiot do ręki.");
                    return;
                }
                q.rewardItems.add(hand.clone());
            } else if (c == ClickType.RIGHT) {
                if (!q.rewardItems.isEmpty()) q.rewardItems.remove(q.rewardItems.size() - 1);
            } else if (c == ClickType.SHIFT_RIGHT) {
                q.rewardItems.clear();
            }
            g.changed();
        }));
        s.add(Settings.action(ic(Material.BARRIER, "<dark_red>Usuń quest", "<yellow>Shift+PPM <gray>aby potwierdzić"), e -> {
            if (e.getClick() == ClickType.SHIFT_RIGHT) {
                qm.removeQuest(q.id);
                run(plugin, () -> questList(plugin, p, npcFilter).open());
            }
        }));
        return new SettingsGui(plugin, p, "<gold>Quest: <white>" + q.id, s, () -> questList(plugin, p, npcFilter).open(), qm::saveQuests);
    }
}
