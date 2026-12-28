package pl.eventsmp;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Wszystkie okna panelu admina: /esmp admin */
public final class Menus {

    private Menus() {}

    private static ItemStack ic(Material m, String n, String... l) {
        return AdminGui.icon(m, n, l);
    }

    private static void run(EventSmpPlugin plugin, Runnable r) {
        Bukkit.getScheduler().runTask(plugin, r);
    }

    // ================================================================ MENU GŁÓWNE

    public static AdminGui main(EventSmpPlugin plugin, Player p) {
        List<Setting> s = new ArrayList<>();
        s.add(Settings.open(plugin, ic(Material.CHEST, "<gold><bold>Groby", "<gray>Skrzynia po śmierci z limitem czasu"), () -> graves(plugin, p)));
        s.add(Settings.open(plugin, ic(Material.BEACON, "<gold><bold>Airdropy", "<gray>Planowane zrzuty z lootem"), () -> airdrops(plugin, p)));
        s.add(Settings.open(plugin, ic(Material.ENDER_CHEST, "<gold><bold>Tabele lootu", "<gray>Co wypada z airdropów i bossów"), () -> lootTables(plugin, p)));
        s.add(Settings.open(plugin, ic(Material.WITHER_SKELETON_SKULL, "<gold><bold>Bossowie", "<gray>Twórz i edytuj bossów"), () -> bosses(plugin, p)));
        s.add(Settings.open(plugin, ic(Material.MAP, "<gold><bold>Obszar eventów", "<gray>Gdzie lądują airdropy i bossowie"), () -> area(plugin, p)));
        s.add(Settings.open(plugin, ic(Material.BARRIER, "<gold><bold>Granica świata", "<gray>Rozszerzanie komendą i po bossach"), () -> border(plugin, p)));
        s.add(Settings.open(plugin, ic(Material.PLAYER_HEAD, "<gold><bold>Zlecenia na głowy", "<gray>Nagrody, prowizja, kompas, tablica"), () -> bounty(plugin, p)));
        s.add(Settings.open(plugin, ic(Material.CLOCK, "<gold><bold>Sezon i ranking", "<gray>Start/koniec sezonu, podsumowanie"), () -> season(plugin, p)));
        s.add(Settings.open(plugin, ic(Material.WRITABLE_BOOK, "<gold><bold>Logi i Discord", "<gray>Plik logów i webhook"), () -> logs(plugin, p)));
        s.add(Settings.open(plugin, ic(Material.EMERALD, "<gold><bold>Sklep za diamenty", "<gray>Oferty kupna i sprzedaży"), () -> shopAdmin(plugin, p)));
        s.add(Settings.open(plugin, ic(Material.DIAMOND, "<gold><bold>Fundusz granicy", "<gray>Diamenty za rozszerzanie granicy"), () -> fund(plugin, p)));
        s.add(Settings.open(plugin, ic(Material.MACE, "<gold><bold>Balans broni i cooldowny", "<gray>Nerfy buzdyganu, włóczni i itemów"), () -> balance(plugin, p)));
        s.add(Settings.open(plugin, ic(Material.CLOCK, "<gold><bold>Eventy cykliczne", "<gray>Krwawy Księżyc, Wzgórze Króla, Burza Zrzutów…"), () -> events(plugin, p)));
        s.add(Settings.open(plugin, ic(Material.FIREWORK_ROCKET, "<gold><bold>Nowy Rok", "<gray>Odliczanie, pokaz i prezenty o północy"), () -> newyear(plugin, p)));
        s.add(Settings.open(plugin, ic(Material.POTION, "<gold><bold>Niewidzialność", "<gray>Anonimowość graczy z potionem"), () -> invisibility(plugin, p)));
        s.add(Settings.open(plugin, ic(Material.VILLAGER_SPAWN_EGG, "<gold><bold>NPC i questy", "<gray>NPC z zadaniami i nagrodami"), () -> QuestGuis.hub(plugin, p)));
        s.add(Settings.action(ic(Material.REDSTONE, "<yellow>Przeładuj z plików", "<gray>config.yml, loot.yml, bosses.yml"), e -> {
            plugin.reload();
            plugin.send(p, "<green>Przeładowano.");
        }));
        return new SettingsGui(plugin, p, "<gradient:#ff9a00:#ffd000>EventSMP <dark_gray>» <white>Panel admina", s, null, null);
    }

    private static Runnable toMain(EventSmpPlugin plugin, Player p) {
        return () -> main(plugin, p).open();
    }

    // ================================================================ GROBY

    public static AdminGui graves(EventSmpPlugin plugin, Player p) {
        List<Setting> s = new ArrayList<>();
        s.add(Settings.cfgToggle(plugin, "graves.enabled", "Groby włączone", "Skrzynia z rzeczami po śmierci"));
        s.add(Settings.cfgMaterial(plugin, "graves.block", "Blok grobu", "Jak wygląda grób", true));
        s.add(Settings.cfgNumber(plugin, "graves.lifetime-seconds", "Czas życia grobu (s)", "0 = nigdy nie znika", 60, 600, 0, 604800, true));
        s.add(Settings.cfgNumber(plugin, "graves.owner-only-seconds", "Tylko właściciel (s)", "Tyle czasu tylko on może otworzyć", 30, 300, 0, 86400, true));
        s.add(Settings.cfgCycle(plugin, "graves.on-expire", "Po wygaśnięciu", "DROP = rzeczy wypadają, DELETE = znikają", () -> List.of("DROP", "DELETE")));
        s.add(Settings.cfgToggle(plugin, "graves.on-pvp", "Grób po śmierci od gracza", "Wyłączone = klasyczny drop przy PvP"));
        s.add(Settings.cfgToggle(plugin, "graves.store-xp", "Zapisuj XP w grobie", "XP trafia do grobu"));
        s.add(Settings.cfgToggle(plugin, "graves.hologram", "Hologram z czasem", "Napis nad grobem z odliczaniem"));
        s.add(Settings.action(ic(Material.BOOK, "<yellow>Aktywne groby: <white>" + plugin.graves().all().size(),
                "<gray>Kliknij, aby wypisać na czacie"), e -> {
            for (GraveManager.Grave g : plugin.graves().all())
                plugin.send(p, "<gray>" + g.ownerName + " – <white>" + g.x + ", " + g.y + ", " + g.z + " <gray>(" + g.world + ")");
        }));
        return new SettingsGui(plugin, p, "<gold>Groby", s, toMain(plugin, p), plugin::saveConfig);
    }

    // ================================================================ AIRDROPY

    public static AdminGui airdrops(EventSmpPlugin plugin, Player p) {
        List<Setting> s = new ArrayList<>();
        s.add(Settings.cfgToggle(plugin, "airdrops.enabled", "Airdropy automatyczne", "Co określony czas"));
        s.add(Settings.cfgNumber(plugin, "airdrops.interval-minutes", "Co ile minut", "Odstęp między airdropami", 5, 30, 1, 10080, true));
        s.add(Settings.cfgNumber(plugin, "airdrops.warning-seconds", "Zapowiedź (s)", "Ile przed lądowaniem ogłosić (0 = bez)", 30, 120, 0, 3600, true));
        s.add(Settings.cfgNumber(plugin, "airdrops.lifetime-seconds", "Czas życia (s)", "Po tym airdrop znika (0 = nigdy)", 60, 300, 0, 86400, true));
        s.add(Settings.cfgNumber(plugin, "airdrops.min-players", "Min. graczy online", "Poniżej tej liczby nie leci", 1, 5, 0, 100, true));
        s.add(Settings.cfgCycle(plugin, "airdrops.reveal-mode", "Ujawnianie miejsca", "EXACT = dokładne, APPROX = w przybliżeniu, NONE = wcale", () -> List.of("EXACT", "APPROX", "NONE")));
        s.add(Settings.cfgNumber(plugin, "airdrops.approx-radius", "Promień przybliżenia", "Dla trybu APPROX", 50, 250, 10, 2000, true));
        s.add(Settings.cfgCycle(plugin, "airdrops.loot-table", "Tabela lootu", "Co wypada z airdropu", () -> plugin.loot().ids()));
        s.add(Settings.cfgMaterial(plugin, "airdrops.block", "Blok airdropu", "Skrzynia lub beczka", true));
        s.add(Settings.action(ic(Material.FIREWORK_ROCKET, "<green>Wywołaj teraz (z zapowiedzią)", "<gray>Losowe miejsce w obszarze eventów"), e -> {
            if (plugin.airdrops().schedule(null)) plugin.send(p, "<green>Airdrop zapowiedziany.");
            else plugin.send(p, "<red>Nie udało się (trwa inny airdrop albo brak miejsca).");
        }));
        s.add(Settings.action(ic(Material.CHEST, "<green>Wywołaj tu i teraz", "<gray>Pojawi się 2 bloki przed Tobą"), e -> {
            org.bukkit.Location l = p.getLocation().add(p.getLocation().getDirection().setY(0).normalize().multiply(2));
            l.setY(p.getLocation().getBlockY());
            plugin.airdrops().spawn(l, plugin.getConfig().getString("airdrops.loot-table", "airdrop"), null);
        }));
        s.add(Settings.action(ic(Material.BOOK, "<yellow>Aktywne airdropy: <white>" + plugin.airdrops().all().size(),
                "<gray>Kliknij, aby wypisać na czacie"), e -> {
            for (AirdropManager.Drop d : plugin.airdrops().all())
                plugin.send(p, "<gray>Airdrop: <white>" + d.x + ", " + d.y + ", " + d.z + " <gray>(" + d.world + ")");
        }));
        s.add(Settings.open(plugin, ic(Material.ENDER_CHEST, "<gold>Tabele lootu"), () -> lootTables(plugin, p)));
        return new SettingsGui(plugin, p, "<gold>Airdropy", s, toMain(plugin, p), plugin::saveConfig);
    }

    // ================================================================ OBSZAR

    public static AdminGui area(EventSmpPlugin plugin, Player p) {
        List<Setting> s = new ArrayList<>();
        s.add(Settings.cfgCycle(plugin, "area.world", "Świat", "W którym świecie lądują airdropy i bossowie",
                () -> Bukkit.getWorlds().stream().map(World::getName).toList()));
        s.add(Settings.cfgNumber(plugin, "area.center-x", "Środek X", "", 100, 1000, -30000000, 30000000, true));
        s.add(Settings.cfgNumber(plugin, "area.center-z", "Środek Z", "", 100, 1000, -30000000, 30000000, true));
        s.add(Settings.cfgNumber(plugin, "area.radius", "Promień", "0 = cała granica świata", 100, 1000, 0, 30000000, true));
        s.add(Settings.dynamic(() -> ic(Material.COMPASS, "<yellow>Ustaw środek na mojej pozycji",
                "<gray>Teraz: <white>" + plugin.getConfig().getInt("area.center-x") + ", " + plugin.getConfig().getInt("area.center-z")),
                (e, g) -> {
                    plugin.getConfig().set("area.world", p.getWorld().getName());
                    plugin.getConfig().set("area.center-x", p.getLocation().getBlockX());
                    plugin.getConfig().set("area.center-z", p.getLocation().getBlockZ());
                    g.changed();
                }));
        return new SettingsGui(plugin, p, "<gold>Obszar eventów", s, toMain(plugin, p), plugin::saveConfig);
    }

    // ================================================================ GRANICA

    public static AdminGui border(EventSmpPlugin plugin, Player p) {
        List<Setting> s = new ArrayList<>();
        s.add(Settings.dynamic(() -> ic(Material.BARRIER, "<yellow>Aktualny rozmiar: <white>" + Util.num(plugin.border().size()),
                "<gray>Świat: <white>" + plugin.border().world().getName()), (e, g) -> g.reopen()));
        s.add(Settings.cfgNumber(plugin, "border.step", "Zmiana o (bloków)", "Używane przez przyciski poniżej", 50, 250, 1, 20000, true));
        s.add(Settings.cfgNumber(plugin, "border.seconds", "Czas zmiany (s)", "0 = natychmiast", 30, 300, 0, 86400, true));
        s.add(Settings.dynamic(() -> ic(Material.LIME_DYE, "<green>Rozszerz teraz", "<gray>O wartość „Zmiana o”"), (e, g) -> {
            plugin.border().expand(plugin.getConfig().getDouble("border.step", 100), plugin.getConfig().getLong("border.seconds", 300));
            g.reopen();
        }));
        s.add(Settings.dynamic(() -> ic(Material.RED_DYE, "<red>Zmniejsz teraz", "<gray>O wartość „Zmiana o”"), (e, g) -> {
            plugin.border().expand(-plugin.getConfig().getDouble("border.step", 100), plugin.getConfig().getLong("border.seconds", 300));
            g.reopen();
        }));
        s.add(Settings.dynamic(() -> ic(Material.NAME_TAG, "<yellow>Ustaw rozmiar (wpisz)"), (e, g) ->
                plugin.prompts().ask(p, "<yellow>Wpisz nowy rozmiar granicy (w blokach):",
                        t -> plugin.border().setSize(Double.parseDouble(t.replace(',', '.')), plugin.getConfig().getLong("border.seconds", 0)),
                        g::reopen)));
        s.add(Settings.dynamic(() -> ic(Material.COMPASS, "<yellow>Środek granicy na mojej pozycji"), (e, g) -> {
            plugin.border().setCenter(p.getLocation());
            plugin.send(p, "<green>Ustawiono środek granicy.");
        }));
        s.add(Settings.cfgNumber(plugin, "border.max-size", "Maks. rozmiar", "Górny limit rozszerzania", 1000, 5000, 100, 59999968, true));
        s.add(Settings.action(ic(Material.PAPER, "<gray>Rozszerzanie po bossie",
                "<gray>Ustawiasz w edycji bossa:", "<gray>„Granica: +bloków”"), e -> {}));
        return new SettingsGui(plugin, p, "<gold>Granica świata", s, toMain(plugin, p), plugin::saveConfig);
    }

    // ================================================================ ZLECENIA

    public static AdminGui bounty(EventSmpPlugin plugin, Player p) {
        List<Setting> s = new ArrayList<>();
        s.add(Settings.cfgToggle(plugin, "bounty.enabled", "Zlecenia włączone", ""));
        s.add(Settings.cfgMaterial(plugin, "bounty.currency", "Waluta", "Przedmiot, którym się płaci", false));
        s.add(Settings.cfgNumber(plugin, "bounty.min-amount", "Minimalna kwota", "", 1, 10, 1, 100000, true));
        s.add(Settings.cfgNumber(plugin, "bounty.max-amount", "Maksymalna kwota", "", 10, 100, 1, 100000, true));
        s.add(Settings.cfgNumber(plugin, "bounty.fee-percent", "Prowizja (%)", "Spalana przy wystawieniu zlecenia", 1, 5, 0, 90, false));
        s.add(Settings.cfgNumber(plugin, "bounty.expire-days", "Ważność (dni)", "0 = nie wygasa", 1, 3, 0, 365, true));
        s.add(Settings.cfgToggle(plugin, "bounty.refund-on-expire", "Zwrot po wygaśnięciu", "Zlecający dostaje nagrodę z powrotem"));
        s.add(Settings.cfgNumber(plugin, "bounty.kill-cooldown-minutes", "Anty-farma (min)", "Ten sam zabójca i ofiara", 10, 60, 0, 10080, true));
        s.add(Settings.cfgToggle(plugin, "bounty.head-unlimited-lifetime", "Głowa nie znika", "Leży na ziemi bez limitu czasu"));
        s.add(Settings.cfgToggle(plugin, "bounty.head-glow", "Głowa świeci", "Łatwiej ją znaleźć"));
        s.add(Settings.cfgToggle(plugin, "bounty.streak-enabled", "Zlecenie za serię zabójstw", "Serwer sam wystawia nagrodę"));
        s.add(Settings.cfgNumber(plugin, "bounty.streak-threshold", "Seria (zabójstw)", "Co ile zabójstw z rzędu", 1, 1, 1, 50, true));
        s.add(Settings.cfgNumber(plugin, "bounty.streak-reward", "Nagroda za serię", "Wystawiana przez serwer", 5, 25, 1, 100000, true));
        s.add(Settings.cfgNumber(plugin, "bounty.streak-expire-days", "Ważność serii (dni)", "0 = nie wygasa", 1, 3, 0, 365, true));
        s.add(Settings.cfgToggle(plugin, "bounty.announce", "Ogłaszaj zlecenia", "Na czacie"));
        s.add(Settings.cfgMaterial(plugin, "bounty.board-block", "Blok tablicy", "Wygląd Tablicy Zleceń", true));
        s.add(Settings.cfgToggle(plugin, "compass.enabled", "Kompas tropiciela", "Włącz kompas"));
        s.add(Settings.cfgNumber(plugin, "compass.cooldown-seconds", "Kompas: odnowienie (s)", "Jak często można namierzać", 10, 60, 0, 3600, true));
        s.add(Settings.cfgToggle(plugin, "compass.warn-target", "Kompas ostrzega cel", "Cel dostaje wiadomość"));
        s.add(Settings.action(ic(Material.LECTERN, "<green>Daj mi Tablicę Zleceń"), e -> Util.give(p, plugin.bounty().boardItem())));
        s.add(Settings.action(ic(Material.COMPASS, "<green>Daj mi Kompas Tropiciela"), e -> Util.give(p, plugin.bounty().trackerItem())));
        s.add(Settings.open(plugin, ic(Material.PLAYER_HEAD, "<gold>Lista zleceń", "<gray>Admin: Shift+PPM usuwa zlecenie (zwrot)"),
                () -> plugin.bounty().boardGui(p)));
        return new SettingsGui(plugin, p, "<gold>Zlecenia na głowy", s, toMain(plugin, p), plugin::saveConfig);
    }

    // ================================================================ SEZON

    public static AdminGui season(EventSmpPlugin plugin, Player p) {
        List<Setting> s = new ArrayList<>();
        s.add(Settings.dynamic(() -> ic(Material.CLOCK, "<yellow>Sezon: <white>"
                        + (plugin.stats().seasonActive() ? plugin.stats().season() : "brak"),
                "<gray>Start: <white>" + (plugin.stats().seasonActive()
                        ? new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm").format(new java.util.Date(plugin.stats().seasonStart())) : "-")),
                (e, g) -> g.reopen()));
        s.add(Settings.dynamic(() -> ic(Material.EMERALD, "<green>Rozpocznij sezon", "<gray>Zeruje statystyki i nadaje nazwę"), (e, g) ->
                plugin.prompts().ask(p, "<yellow>Wpisz nazwę nowego sezonu:", t -> {
                    if (!plugin.stats().startSeason(t)) throw new IllegalStateException("Sezon już trwa – zakończ go najpierw.");
                    plugin.broadcast("<gold>Rozpoczął się sezon: <white>" + t + "<gold>!");
                }, g::reopen)));
        s.add(Settings.dynamic(() -> ic(Material.TNT, "<red>Zakończ sezon", "<gray>Podsumowanie, archiwum i zerowanie",
                "<yellow>Shift+LPM <gray>aby potwierdzić"), (e, g) -> {
            if (e.getClick() == ClickType.SHIFT_LEFT) {
                plugin.stats().endSeason();
                g.reopen();
            }
        }));
        s.add(Settings.action(ic(Material.PAPER, "<yellow>Pokaż podsumowanie mnie", "<gray>Bez kończenia sezonu"), e -> {
            for (String l : plugin.stats().summary()) plugin.send(p, l);
        }));
        s.add(Settings.open(plugin, ic(Material.DIAMOND_PICKAXE, "<gold>Otwórz ranking"), () -> new RankingGui(plugin, p, "mined")));
        return new SettingsGui(plugin, p, "<gold>Sezon i ranking", s, toMain(plugin, p), null);
    }

    // ================================================================ SKLEP ZA DIAMENTY

    public static AdminGui shopAdmin(EventSmpPlugin plugin, Player p) {
        return new ListGui(plugin, p, "<gold>Sklep za diamenty (admin)",
                () -> {
                    List<ListGui.Entry> out = new ArrayList<>();
                    for (ShopManager.Entry e : new ArrayList<>(plugin.shop().all())) {
                        ItemStack icon = AdminGui.withLore(e.item.clone(), "",
                                "<dark_gray>ID: <gray>" + e.id,
                                "<gray>Tryb: <white>" + e.mode + " <gray>Cena: <white>" + e.price,
                                e.enabled ? "<green>włączona" : "<red>wyłączona",
                                "<yellow>Kliknij, aby edytować");
                        out.add(new ListGui.Entry(icon, ev -> run(plugin, () -> shopEntry(plugin, p, e).open()), false));
                    }
                    return out;
                },
                toMain(plugin, p), "<green>+ Dodaj przedmiot z ręki",
                () -> {
                    ItemStack hand = p.getInventory().getItemInMainHand();
                    if (hand.getType().isAir()) plugin.send(p, "<red>Weź przedmiot do ręki (ilość z ręki = ile sztuk w jednej transakcji).");
                    else {
                        ShopManager.Entry e = plugin.shop().create(hand, 1, "BUY", 0, 0);
                        plugin.send(p, "<green>Dodano do sklepu. Ustaw cenę w edytorze.");
                        run(plugin, () -> shopEntry(plugin, p, e).open());
                        return;
                    }
                    run(plugin, () -> shopAdmin(plugin, p).open());
                }, true);
    }

    public static AdminGui shopEntry(EventSmpPlugin plugin, Player p, ShopManager.Entry e) {
        List<Setting> s = new ArrayList<>();
        s.add(Settings.action(e.item.clone(), ev -> {}));
        s.add(Settings.toggle("Włączona", "Wyłączona nie pokazuje się graczom", () -> e.enabled, v -> e.enabled = v));
        s.add(Settings.cycle("Tryb", "BUY = gracz kupuje, SELL = gracz sprzedaje (dostaje diamenty)", () -> e.mode, v -> e.mode = v,
                () -> List.of("BUY", "SELL")));
        s.add(Settings.number("Cena (w diamentach)", "Ile kosztuje / ile gracz dostaje", () -> e.price, v -> e.price = (int) v, 1, 5, 1, 1000000, true));
        s.add(Settings.number("Ilość w transakcji", "Ile sztuk za jednym kliknięciem", () -> e.item.getAmount(),
                v -> e.item.setAmount((int) Math.max(1, Math.min(e.item.getMaxStackSize(), v))), 1, 8, 1, 64, true));
        s.add(Settings.number("Odnowienie (s)", "Cooldown na gracza po transakcji (0 = brak)", () -> e.cooldown, v -> e.cooldown = (int) v, 30, 300, 0, 604800, true));
        s.add(Settings.number("Limit dzienny", "Ile razy na dobę na gracza (0 = bez limitu)", () -> e.dailyLimit, v -> e.dailyLimit = (int) v, 1, 5, 0, 1000, true));
        s.add(Settings.action(ic(Material.BARRIER, "<dark_red>Usuń ofertę", "<yellow>Shift+PPM <gray>aby potwierdzić"), ev -> {
            if (ev.getClick() == ClickType.SHIFT_RIGHT) {
                plugin.shop().remove(e.id);
                run(plugin, () -> shopAdmin(plugin, p).open());
            }
        }));
        return new SettingsGui(plugin, p, "<gold>Oferta: <white>" + e.id, s, () -> shopAdmin(plugin, p).open(), plugin.shop()::save);
    }

    // ================================================================ FUNDUSZ GRANICY

    public static AdminGui fund(EventSmpPlugin plugin, Player p) {
        List<Setting> s = new ArrayList<>();
        s.add(Settings.cfgToggle(plugin, "fund.enabled", "Fundusz włączony", "Gracze wpłacają diamenty na granicę"));
        s.add(Settings.cfgNumber(plugin, "fund.cost", "Koszt rozszerzenia (diamenty)", "Tyle trzeba uzbierać na jeden krok", 16, 64, 1, 1000000, true));
        s.add(Settings.cfgNumber(plugin, "fund.blocks", "Rozszerzenie (bloki)", "O ile rośnie granica", 10, 50, 1, 5000, true));
        s.add(Settings.cfgNumber(plugin, "fund.seconds", "Czas rozszerzania (s)", "0 = natychmiast", 30, 300, 0, 86400, true));
        s.add(Settings.dynamic(() -> ic(Material.BARRIER, "<yellow>Stan funduszu: <white>" + plugin.fund().total() + "/" + plugin.fund().cost(),
                "<gray>Rozszerzeń dotąd: <white>" + plugin.fund().stage(),
                "<gray>Rozmiar granicy: <white>" + Util.num(plugin.border().size())), (e, g) -> g.reopen()));
        s.add(Settings.dynamic(() -> ic(Material.TNT, "<red>Wyzeruj postęp funduszu", "<yellow>Shift+LPM <gray>aby potwierdzić"), (e, g) -> {
            if (e.getClick() == ClickType.SHIFT_LEFT) {
                plugin.fund().reset();
                g.reopen();
            }
        }));
        s.add(Settings.open(plugin, ic(Material.DIAMOND, "<aqua>Podgląd jako gracz"), () -> new FundGui(plugin, p)));
        return new SettingsGui(plugin, p, "<gold>Fundusz granicy", s, toMain(plugin, p), plugin::saveConfig);
    }

    // ================================================================ BALANS BRONI I COOLDOWNY

    public static AdminGui balance(EventSmpPlugin plugin, Player p) {
        List<Setting> s = new ArrayList<>();
        s.add(Settings.cfgToggle(plugin, "balance.enabled", "Balans włączony", "Główny przełącznik nerfów i cooldownów"));
        s.add(Settings.cfgToggle(plugin, "balance.mace.enabled", "Buzdygan: nerf", "Obejmuje też eventówki z buzdyganem"));
        s.add(Settings.cfgNumber(plugin, "balance.mace.damage-multiplier", "Buzdygan: mnożnik", "1.0 = bez zmian, 0.7 = −30%", 0.05, 0.25, 0.1, 3, false));
        s.add(Settings.cfgNumber(plugin, "balance.mace.max-damage", "Buzdygan: sufit obrażeń", "Maks. obrażeń na cios (0 = brak)", 2, 10, 0, 500, true));
        s.add(Settings.cfgNumber(plugin, "balance.mace.min-fall", "Buzdygan: min. spadanie", "Od ilu bloków liczy się smash", 0.5, 2, 0, 50, false));
        s.add(Settings.cfgNumber(plugin, "balance.mace.cooldown-seconds", "Buzdygan: odnowienie (s)", "Po smashu", 1, 5, 0, 600, true));
        s.add(Settings.cfgNumber(plugin, "balance.mace.cooldown-damage", "Buzdygan: obrażenia w cooldownie", "Sufit, gdy się ładuje", 1, 5, 0, 200, true));
        s.add(Settings.cfgToggle(plugin, "balance.spear.enabled", "Włócznia: nerf", "Dla wszystkich włóczni"));
        s.add(Settings.cfgNumber(plugin, "balance.spear.damage-multiplier", "Włócznia: mnożnik", "1.0 = bez zmian", 0.05, 0.25, 0.1, 3, false));
        s.add(Settings.cfgNumber(plugin, "balance.spear.max-damage", "Włócznia: sufit obrażeń", "0 = brak", 2, 10, 0, 500, true));
        s.add(Settings.cfgNumber(plugin, "balance.spear.cooldown-seconds", "Włócznia: odnowienie (s)", "Po ciosie", 1, 5, 0, 600, true));
        s.add(Settings.cfgNumber(plugin, "balance.spear.cooldown-damage", "Włócznia: obrażenia w cooldownie", "Sufit, gdy się ładuje", 1, 5, 0, 200, true));
        s.add(Settings.cfgText(plugin, "balance.cooldowns", "Cooldowny przedmiotów", "MATERIAŁ:sekundy po przecinku, np. WIND_CHARGE:10,ENDER_PEARL:12,GOLDEN_APPLE:15"));
        s.add(Settings.action(ic(Material.ANVIL, "<yellow>Przywróć zalecane cooldowny", "<gray>Perła 12 s, wind charge 10 s,", "<gray>złote jabłko 15 s, zaczarowane 120 s"), e -> {
            plugin.getConfig().set("balance.cooldowns", RECOMMENDED_COOLDOWNS);
            plugin.saveConfig();
            plugin.send(p, "<green>Ustawiono zalecane cooldowny.");
        }));
        s.add(Settings.cfgToggle(plugin, "combat.enabled", "Znacznik walki", "Po PvP nie można się bezkarnie wylogować"));
        s.add(Settings.cfgNumber(plugin, "combat.seconds", "Walka: czas (s)", "Jak długo trwa znacznik po ostatnim ciosie", 1, 5, 3, 120, true));
        s.add(Settings.cfgToggle(plugin, "combat.kill-on-logout", "Walka: śmierć po wylogowaniu", "Wyjście w walce = śmierć (rzeczy wypadają)"));
        s.add(Settings.cfgToggle(plugin, "combat.block-commands-enabled", "Walka: blokada komend", "Blokuje komendy z listy podczas walki"));
        s.add(Settings.cfgText(plugin, "combat.blocked-commands", "Walka: zablokowane komendy", "Nazwy komend po przecinku, bez /"));
        return new SettingsGui(plugin, p, "<gold>Balans broni i cooldowny", s, toMain(plugin, p), plugin::saveConfig);
    }

    public static final String RECOMMENDED_COOLDOWNS =
            "WIND_CHARGE:10,ENDER_PEARL:12,GOLDEN_APPLE:15,ENCHANTED_GOLDEN_APPLE:120,CHORUS_FRUIT:20";

    // ================================================================ EVENTY CYKLICZNE

    public static AdminGui events(EventSmpPlugin plugin, Player p) {
        List<Setting> s = new ArrayList<>();
        s.add(Settings.cfgToggle(plugin, "events.enabled", "Eventy automatyczne", "Serwer sam odpala losowy event co jakiś czas"));
        s.add(Settings.cfgNumber(plugin, "events.interval-minutes", "Przerwa między eventami (min)", "Liczona od końca poprzedniego", 5, 15, 1, 1440, true));
        s.add(Settings.cfgNumber(plugin, "events.min-players", "Minimum graczy online", "Poniżej tej liczby eventy się nie odpalają", 1, 2, 1, 100, true));
        s.add(Settings.cfgNumber(plugin, "events.warning-seconds", "Zapowiedź (s)", "Ile przed startem pada ogłoszenie", 5, 15, 0, 300, true));
        for (SmpEvents.Kind k : SmpEvents.Kind.values())
            s.add(Settings.open(plugin, ic(k.icon, "<gold><bold>" + k.label, "<gray>Ustawienia i ręczny start"), () -> eventKind(plugin, p, k)));
        s.add(Settings.action(ic(Material.RED_DYE, "<red><bold>Zatrzymaj event", "<gray>Przerywa trwający lub zapowiedziany"), e -> plugin.events().stop(false)));
        return new SettingsGui(plugin, p, "<gold>Eventy cykliczne", s, toMain(plugin, p), plugin::saveConfig);
    }

    public static AdminGui eventKind(EventSmpPlugin plugin, Player p, SmpEvents.Kind k) {
        List<Setting> s = new ArrayList<>();
        String b = "events." + k.key + ".";
        s.add(Settings.cfgToggle(plugin, b + "enabled", "Włączony", "Czy może się wylosować"));
        s.add(Settings.cfgNumber(plugin, b + "weight", "Waga losowania", "Im większa, tym częściej", 1, 5, 1, 100, true));
        s.add(Settings.cfgNumber(plugin, b + "min-players", "Minimum graczy", "Poniżej tego event się nie losuje", 1, 2, 1, 100, true));
        s.add(Settings.cfgNumber(plugin, b + "duration-minutes", "Maks. czas (min)", "Maksymalny czas trwania", 1, 5, 1, 120, true));
        switch (k) {
            case BLOOD_MOON -> {
                s.add(Settings.cfgNumber(plugin, b + "damage-multiplier", "Obrażenia potworów", "1.4 = +40%", 0.1, 0.5, 1, 3, false));
                s.add(Settings.cfgNumber(plugin, b + "diamond-chance", "Szansa na diament (%)", "Z każdego zabitego potwora", 1, 5, 0, 100, false));
                s.add(Settings.cfgNumber(plugin, b + "reward", "Nagroda za 1. miejsce", "Diamentów", 1, 5, 0, 256, true));
            }
            case DIAMOND_RUSH -> {
                s.add(Settings.cfgNumber(plugin, b + "multiplier", "Mnożnik diamentów", "2 = podwójnie", 1, 1, 1, 5, true));
                s.add(Settings.cfgNumber(plugin, b + "reward", "Nagroda za 1. miejsce", "Diamentów", 1, 5, 0, 256, true));
            }
            case XP_HOUR -> {
                s.add(Settings.cfgNumber(plugin, b + "multiplier", "Mnożnik XP", "2 = podwójnie", 0.5, 1, 1, 10, false));
                s.add(Settings.cfgNumber(plugin, b + "reward", "Nagroda za 1. miejsce", "Diamentów", 1, 5, 0, 256, true));
            }
            case KOTH -> {
                s.add(Settings.cfgNumber(plugin, b + "capture-seconds", "Czas zdobywania (s)", "Sam w strefie", 5, 15, 10, 600, true));
                s.add(Settings.cfgNumber(plugin, b + "radius", "Promień strefy", "Bloków", 1, 3, 3, 30, true));
                s.add(Settings.cfgNumber(plugin, b + "reward", "Nagroda", "Diamentów", 1, 8, 0, 512, true));
                s.add(Settings.cfgCycle(plugin, b + "reveal-mode", "Pokazywanie miejsca", "EXACT / APPROX / NONE", () -> List.of("EXACT", "APPROX", "NONE")));
                s.add(Settings.cfgNumber(plugin, b + "approx-radius", "Błąd przy APPROX", "Bloków", 10, 50, 10, 1000, true));
            }
            case FUGITIVE -> {
                s.add(Settings.cfgNumber(plugin, b + "kill-reward", "Nagroda za zabicie zbiega", "Diamentów", 1, 5, 0, 256, true));
                s.add(Settings.cfgNumber(plugin, b + "survive-reward", "Nagroda za przetrwanie", "Diamentów", 1, 5, 0, 256, true));
                s.add(Settings.cfgNumber(plugin, b + "ping-seconds", "Co ile pokazać pozycję (s)", "Ogłoszenie przybliżonych współrzędnych", 10, 30, 10, 600, true));
                s.add(Settings.cfgNumber(plugin, b + "approx-radius", "Błąd pozycji", "Bloków", 10, 30, 0, 500, true));
            }
            case METEORS -> {
                s.add(Settings.cfgNumber(plugin, b + "interval-seconds", "Co ile meteoryt (s)", "Jeden meteoryt na cykl", 1, 5, 2, 120, true));
                s.add(Settings.cfgNumber(plugin, b + "radius", "Zasięg od gracza", "Bloków", 2, 5, 10, 80, true));
                s.add(Settings.cfgNumber(plugin, b + "damage", "Obrażenia", "Połowy serc", 1, 2, 0, 40, true));
                s.add(Settings.cfgNumber(plugin, b + "damage-radius", "Promień obrażeń", "Bloków", 0.5, 1, 1, 10, false));
                s.add(Settings.cfgNumber(plugin, b + "diamond-chance", "Szansa na diament (%)", "W kraterze", 5, 10, 0, 100, false));
                s.add(Settings.cfgNumber(plugin, b + "max-diamonds", "Maks. diamentów", "Z jednego krateru", 1, 1, 1, 8, true));
            }
            case TREASURE -> {
                s.add(Settings.cfgNumber(plugin, b + "hint-seconds", "Co ile wskazówka (s)", "5 wskazówek, coraz dokładniejszych", 10, 30, 15, 600, true));
                s.add(Settings.cfgText(plugin, b + "loot-table", "Tabela lootu skarbu", "ID z Tabel lootu"));
            }
            case RACE -> s.add(Settings.cfgNumber(plugin, b + "reward", "Nagroda za metę", "Diamentów", 1, 5, 0, 256, true));
            case CHAOS -> s.add(Settings.cfgNumber(plugin, b + "interval-seconds", "Co ile losowy efekt (s)", "Dla wszystkich graczy", 5, 15, 10, 300, true));
            case AIRDROP_STORM -> {
                s.add(Settings.cfgNumber(plugin, b + "drops", "Liczba zrzutów", "Zrzutów w jednym evencie", 1, 2, 1, 10, true));
                s.add(Settings.cfgNumber(plugin, b + "spacing-seconds", "Odstęp (s)", "Między zapowiedziami zrzutów", 10, 30, 30, 900, true));
            }
            default -> { }
        }
        s.add(Settings.action(ic(Material.LIME_DYE, "<green><bold>Start teraz", "<gray>Zapowiedź i start tego eventu"), e -> {
            if (!plugin.events().announce(k, true)) plugin.send(p, "<red>Inny event już trwa albo jest zapowiedziany.");
        }));
        return new SettingsGui(plugin, p, "<gold>" + k.label, s, () -> events(plugin, p).open(), plugin::saveConfig);
    }

    // ================================================================ NOWY ROK

    public static AdminGui newyear(EventSmpPlugin plugin, Player p) {
        List<Setting> s = new ArrayList<>();
        s.add(Settings.cfgToggle(plugin, "newyear.enabled", "Noworoczna północ", "Pokaz i prezenty o 00:00 1 stycznia"));
        s.add(Settings.cfgToggle(plugin, "newyear.countdown", "Odliczanie 10 sekund", "Tytuł na ekranie przed północą"));
        s.add(Settings.cfgText(plugin, "newyear.zone", "Strefa czasowa", "np. Europe/Warsaw"));
        s.add(Settings.cfgCycle(plugin, "newyear.gift-table", "Prezent dla graczy", "Tabela lootu rozdawana o północy (- = brak)", () -> {
            List<String> o = new ArrayList<>();
            o.add("-");
            o.addAll(plugin.loot().ids());
            return o;
        }));
        s.add(Settings.action(ic(Material.FIREWORK_ROCKET, "<yellow>Test: pokaz fajerwerków na mnie"), e -> plugin.newYear().show(p, 10)));
        s.add(Settings.action(ic(Material.CLOCK, "<yellow>Test: odliczanie 10 s", "<gray>Dla wszystkich graczy online"), e -> plugin.newYear().testCountdown()));
        s.add(Settings.action(ic(Material.TNT, "<red>Test: pełna północ dla wszystkich", "<gray>Pokaz, tytuł i prezent",
                "<yellow>Shift+LPM <gray>aby uruchomić"), e -> {
            if (e.getClick() == ClickType.SHIFT_LEFT) plugin.newYear().celebrate(java.time.Year.now().getValue() + 1);
        }));
        return new SettingsGui(plugin, p, "<gold>Nowy Rok", s, toMain(plugin, p), plugin::saveConfig);
    }

    // ================================================================ NIEWIDZIALNOŚĆ

    public static AdminGui invisibility(EventSmpPlugin plugin, Player p) {
        List<Setting> s = new ArrayList<>();
        s.add(Settings.cfgToggle(plugin, "invisibility.enabled", "Anonimowość na niewidce", "Główny przełącznik modułu"));
        s.add(Settings.cfgToggle(plugin, "invisibility.hide-nametag", "Ukryj nick nad głową", "Nick niewidoczny dla innych"));
        s.add(Settings.cfgToggle(plugin, "invisibility.hide-tablist", "Ukryj z listy graczy", "Znika z Tab i z podpowiedzi komend"));
        s.add(Settings.cfgToggle(plugin, "invisibility.block-commands", "Blokuj /msg, /tpa itp.", "Odpowiedź: nie znaleziono gracza"));
        s.add(Settings.cfgText(plugin, "invisibility.blocked-commands", "Zablokowane komendy", "Po przecinku, bez ukośnika"));
        s.add(Settings.cfgToggle(plugin, "invisibility.obfuscate-death", "Zamazuj nick przy śmierci", "W komunikatach o śmierci i zabójstwie"));
        s.add(Settings.cfgToggle(plugin, "invisibility.obfuscate-chat", "Zamazuj nick na czacie", "Wiadomości niewidzialnego"));
        s.add(Settings.cfgToggle(plugin, "invisibility.hide-join-quit", "Zamazuj nick wejście/wyjście", ""));
        s.add(Settings.cfgToggle(plugin, "invisibility.anonymous-graves", "Anonimowy grób", "Hologram grobu bez nicku"));
        s.add(Settings.cfgToggle(plugin, "invisibility.anonymous-announcements", "Anonimowe ogłoszenia", "Airdrop, zlecenia, boss bez nicku"));
        s.add(Settings.action(ic(Material.BOOK, "<yellow>Teraz ukryci: <white>" + plugin.invis().names().size(),
                "<gray>Kliknij, aby wypisać na czacie"), e -> {
            if (plugin.invis().names().isEmpty()) plugin.send(p, "<gray>Nikt nie jest teraz niewidzialny.");
            else plugin.send(p, "<gray>Ukryci: <white>" + String.join(", ", plugin.invis().names()));
        }));
        return new SettingsGui(plugin, p, "<gold>Niewidzialność", s, toMain(plugin, p), plugin::saveConfig);
    }

    // ================================================================ LOGI

    public static AdminGui logs(EventSmpPlugin plugin, Player p) {
        List<Setting> s = new ArrayList<>();
        s.add(Settings.cfgToggle(plugin, "log.file-enabled", "Zapis do pliku", "plugins/EventSMP/logs/"));
        s.add(Settings.cfgToggle(plugin, "log.discord-enabled", "Wysyłka na Discord", "Wymaga adresu webhooka"));
        s.add(Settings.dynamic(() -> {
            String w = plugin.getConfig().getString("log.webhook", "");
            return ic(Material.NAME_TAG, "<yellow>Webhook: <white>" + (w == null || w.isBlank() ? "brak" : "ustawiony"),
                    "<gray>Kliknij i wklej adres webhooka na czacie");
        }, (e, g) -> plugin.prompts().ask(p, "<yellow>Wklej adres webhooka Discorda (<white>-<yellow> czyści):", t -> {
            plugin.getConfig().set("log.webhook", t.equals("-") ? "" : t);
            plugin.saveConfig();
        }, g::reopen)));
        for (String cat : new String[]{"craft", "bounty", "boss", "airdrop", "grave", "season", "border", "quest"}) {
            s.add(Settings.cfgToggle(plugin, "log.cat." + cat, "Kategoria: " + cat, "Wysyłaj te zdarzenia"));
        }
        s.add(Settings.action(ic(Material.BELL, "<green>Wyślij test na Discord"), e -> {
            String w = plugin.getConfig().getString("log.webhook", "");
            if (w == null || w.isBlank()) plugin.send(p, "<red>Najpierw ustaw webhook.");
            else {
                plugin.logs().webhook(w, "Test EventSMP ✔ od " + p.getName());
                plugin.send(p, "<green>Wysłano test.");
            }
        }));
        return new SettingsGui(plugin, p, "<gold>Logi i Discord", s, toMain(plugin, p), plugin::saveConfig);
    }

    // ================================================================ TABELE LOOTU

    public static AdminGui lootTables(EventSmpPlugin plugin, Player p) {
        return new ListGui(plugin, p, "<gold>Tabele lootu",
                () -> {
                    List<ListGui.Entry> out = new ArrayList<>();
                    for (LootManager.Table t : new ArrayList<>(plugin.loot().all())) {
                        ItemStack icon = ic(Material.CHEST, "<yellow>" + t.id, "<gray>Przedmiotów: <white>" + t.entries.size(),
                                "<yellow>LPM <gray>edytuj", "<red>Shift+PPM <gray>usuń tabelę");
                        out.add(new ListGui.Entry(icon, e -> {
                            if (e.getClick() == ClickType.SHIFT_RIGHT) plugin.loot().remove(t.id);
                            else run(plugin, () -> lootTable(plugin, p, t).open());
                        }, true));
                    }
                    return out;
                },
                toMain(plugin, p), "<green>+ Nowa tabela",
                () -> plugin.prompts().ask(p, "<yellow>Wpisz ID nowej tabeli (np. rzadki_loot):", t -> {
                    String id = t.toLowerCase().replaceAll("[^a-z0-9_]", "");
                    if (id.isEmpty() || plugin.loot().get(id) != null) throw new IllegalArgumentException("Niepoprawne lub zajęte ID.");
                    plugin.loot().create(id);
                }, () -> lootTables(plugin, p).open()), true);
    }

    public static AdminGui lootTable(EventSmpPlugin plugin, Player p, LootManager.Table t) {
        return new ListGui(plugin, p, "<gold>Loot: <white>" + t.id,
                () -> {
                    List<ListGui.Entry> out = new ArrayList<>();
                    for (LootManager.Entry en : t.entries) {
                        ItemStack icon = AdminGui.withLore(en.item.clone(), "",
                                "<gray>Szansa: <white>" + Util.num(en.chance) + "%",
                                "<gray>Ilość: <white>" + en.min + "–" + en.max,
                                "<yellow>Kliknij, aby edytować");
                        out.add(new ListGui.Entry(icon, e -> run(plugin, () -> lootEntry(plugin, p, t, en).open()), false));
                    }
                    return out;
                },
                () -> lootTables(plugin, p).open(), "<green>+ Dodaj przedmiot z ręki",
                () -> {
                    ItemStack hand = p.getInventory().getItemInMainHand();
                    if (hand.getType().isAir()) plugin.send(p, "<red>Weź przedmiot do ręki.");
                    else {
                        plugin.loot().addFromStack(t, hand);
                        plugin.send(p, "<green>Dodano do tabeli (ilość z ręki = min/max).");
                    }
                    run(plugin, () -> lootTable(plugin, p, t).open());
                }, true);
    }

    public static AdminGui lootEntry(EventSmpPlugin plugin, Player p, LootManager.Table t, LootManager.Entry en) {
        List<Setting> s = new ArrayList<>();
        s.add(Settings.action(en.item.clone(), e -> {}));
        s.add(Settings.number("Szansa (%)", "Szansa wylosowania", () -> en.chance, v -> en.chance = v, 0.5, 5, 0, 100, false));
        s.add(Settings.number("Ilość min", "Najmniej sztuk", () -> en.min, v -> en.min = (int) v, 1, 8, 1, 2304, true));
        s.add(Settings.number("Ilość max", "Najwięcej sztuk", () -> en.max, v -> en.max = (int) v, 1, 8, 1, 2304, true));
        s.add(Settings.action(ic(Material.BARRIER, "<red>Usuń z tabeli", "<yellow>Shift+PPM <gray>aby potwierdzić"), e -> {
            if (e.getClick() == ClickType.SHIFT_RIGHT) {
                t.entries.remove(en);
                plugin.loot().save();
                run(plugin, () -> lootTable(plugin, p, t).open());
            }
        }));
        return new SettingsGui(plugin, p, "<gold>Przedmiot w tabeli " + t.id, s, () -> lootTable(plugin, p, t).open(), plugin.loot()::save);
    }

    // ================================================================ BOSSOWIE

    public static AdminGui bosses(EventSmpPlugin plugin, Player p) {
        return new ListGui(plugin, p, "<gold>Bossowie",
                () -> {
                    List<ListGui.Entry> out = new ArrayList<>();
                    for (BossManager.BossDef d : new ArrayList<>(plugin.bosses().all())) {
                        Material egg = Material.matchMaterial(d.type.name() + "_SPAWN_EGG");
                        ItemStack icon = ic(egg != null ? egg : Material.NETHER_STAR, "<yellow>" + d.id,
                                "<gray>Nazwa: " + d.name, "<gray>Typ: <white>" + d.type.name(),
                                "<gray>Zdrowie: <white>" + Util.num(d.health), "<yellow>Kliknij, aby edytować");
                        out.add(new ListGui.Entry(icon, e -> run(plugin, () -> boss(plugin, p, d).open()), false));
                    }
                    return out;
                },
                toMain(plugin, p), "<green>+ Nowy boss",
                () -> plugin.prompts().ask(p, "<yellow>Wpisz ID nowego bossa (małe litery, cyfry, _):", t -> {
                    String id = t.toLowerCase();
                    if (!id.matches("[a-z0-9_]{1,32}") || plugin.bosses().get(id) != null)
                        throw new IllegalArgumentException("Niepoprawne lub zajęte ID.");
                    plugin.bosses().create(id);
                }, () -> bosses(plugin, p).open()), true);
    }

    public static AdminGui boss(EventSmpPlugin plugin, Player p, BossManager.BossDef d) {
        List<Setting> s = new ArrayList<>();
        s.add(Settings.cycle("Typ moba", "Jakie zwierzę/mob", () -> d.type.name(), v -> d.type = BossManager.type(v), () -> BossManager.TYPES));
        s.add(Settings.text("Nazwa", "Format MiniMessage", () -> d.name, v -> { if (!v.isEmpty()) d.name = v; }));
        s.add(Settings.number("Zdrowie", "1 serce = 2 punkty", () -> d.health, v -> d.health = v, 50, 500, 1, 2000, false));
        s.add(Settings.number("Obrażenia", "Siła ataku", () -> d.damage, v -> d.damage = v, 1, 5, 0, 200, false));
        s.add(Settings.number("Szybkość (mnożnik)", "1.0 = normalnie", () -> d.speedMult, v -> d.speedMult = v, 0.1, 0.5, 0.2, 3, false));
        s.add(Settings.number("Rozmiar", "1.0 = normalnie", () -> d.scale, v -> d.scale = v, 0.1, 0.5, 0.3, 6, false));
        s.add(Settings.toggle("Świecenie", "Obrys widoczny przez ściany", () -> d.glowing, v -> d.glowing = v));
        s.add(Settings.action(ic(Material.NETHERITE_CHESTPLATE, "<aqua>Ekwipunek z mojego ciała",
                "<gray>Kopiuje rękę, drugą rękę i zbroję", "<gray>Teraz: <white>" + d.equipment.size() + " <gray>elementów"), e -> {
            plugin.bosses().copyEquipment(d, p);
            plugin.send(p, "<green>Skopiowano ekwipunek bossa.");
        }));
        s.add(Settings.text("Efekty", "np. speed:1,strength:2,resistance:1", () -> d.effects, v -> d.effects = v));
        s.add(Settings.number("Pioruny co (s)", "0 = wyłączone", () -> d.lightningInterval, v -> d.lightningInterval = (int) v, 1, 5, 0, 300, true));
        s.add(Settings.number("Piorun: obrażenia", "Obrażenia od pioruna", () -> d.lightningDamage, v -> d.lightningDamage = v, 1, 4, 0, 100, false));
        s.add(Settings.number("Poplecznicy co (s)", "0 = wyłączone", () -> d.minionsInterval, v -> d.minionsInterval = (int) v, 5, 20, 0, 600, true));
        s.add(Settings.number("Poplecznicy: ilość", "Ile naraz", () -> d.minionsCount, v -> d.minionsCount = (int) v, 1, 3, 1, 10, true));
        s.add(Settings.cycle("Poplecznicy: typ", "Jakie moby", () -> d.minionType.name(), v -> d.minionType = BossManager.type(v), () -> BossManager.TYPES));
        s.add(Settings.number("Szał poniżej (% HP)", "0 = wyłączone", () -> d.enrageHp, v -> d.enrageHp = v, 5, 20, 0, 90, false));
        s.add(Settings.cycle("Tabela lootu", "Co wypada po śmierci", () -> d.lootTable, v -> d.lootTable = v, () -> plugin.loot().ids()));
        s.add(Settings.number("Doświadczenie", "Punkty XP po śmierci", () -> d.xp, v -> d.xp = (int) v, 50, 500, 0, 100000, true));
        s.add(Settings.cycle("Kolor paska", "Pasek życia", () -> d.barColor, v -> d.barColor = v,
                () -> List.of("PINK", "BLUE", "RED", "GREEN", "YELLOW", "PURPLE", "WHITE")));
        s.add(Settings.number("Zasięg paska", "Od jakiej odległości widać pasek", () -> d.barRadius, v -> d.barRadius = (int) v, 10, 50, 10, 300, true));
        s.add(Settings.toggle("Ogłoszenie", "Czy ogłosić pojawienie się", () -> d.announce, v -> d.announce = v));
        s.add(Settings.toggle("W harmonogramie", "Czy może się pojawić automatycznie", () -> d.inSchedule, v -> d.inSchedule = v));
        s.add(Settings.number("Granica: +bloków", "O ile rośnie granica po zabiciu (0 = nic)", () -> d.borderBlocks, v -> d.borderBlocks = (int) v, 50, 250, 0, 5000, true));
        s.add(Settings.number("Granica: czas (s)", "W jakim czasie rośnie", () -> d.borderSeconds, v -> d.borderSeconds = (int) v, 60, 300, 0, 86400, true));
        s.add(Settings.action(ic(Material.ZOMBIE_SPAWN_EGG, "<green>Przywołaj w moim miejscu"), e -> {
            if (plugin.bosses().spawn(d, p.getLocation(), null) == null) plugin.send(p, "<red>Nie udało się przywołać bossa.");
        }));
        s.add(Settings.action(ic(Material.BARRIER, "<dark_red>Usuń bossa", "<yellow>Shift+PPM <gray>aby potwierdzić"), e -> {
            if (e.getClick() == ClickType.SHIFT_RIGHT) {
                plugin.bosses().remove(d.id);
                run(plugin, () -> bosses(plugin, p).open());
            }
        }));
        return new SettingsGui(plugin, p, "<gold>Boss: <white>" + d.id, s, () -> bosses(plugin, p).open(), plugin.bosses()::save);
    }
}
