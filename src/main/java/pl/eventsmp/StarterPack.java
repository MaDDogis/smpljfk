package pl.eventsmp;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;

/** Paczka startowa: Zimowa Wioska – NPC w klimacie zimy i Nowego Roku z questami. */
public final class StarterPack {

    private StarterPack() {}

    private static final List<String> QUEST_IDS = List.of(
            "mikolaj_pierniczki", "mikolaj_niegrzeczne", "mikolaj_prezenty", "mikolaj_sniezki", "mikolaj_wigilia",
            "straznik_szkielety", "straznik_pajaki", "straznik_mroz", "straznik_patrol", "straznik_tydzien",
            "alchemiczka_cukier", "alchemiczka_iskra", "alchemiczka_plomien",
            "kowal_rudy", "kowal_choinki", "kowal_gleboka_zyla", "kowal_wegiel",
            "lowca_creepery", "lowca_enderman", "lowca_boss", "lowca_boss_trojka",
            "podroznik_swiatelko", "podroznik_pocztowka", "podroznik_koniec_swiata",
            "sylwester_proch", "sylwester_polnoc", "sylwester_final",
            "wspolny_obrona", "wspolna_kopalnia", "wspolna_kolacja", "wspolny_proch", "lowca_boss_druzyna", "podroznik_wspolna");

    private record NpcSpec(String id, EntityType type, String name, String particle, List<String> dialog) {}

    // ================================================================ przedmioty

    private static ItemStack item(Material m, int amount, String name, String... lore) {
        ItemStack it = new ItemStack(m, amount);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Util.mm(name));
        if (lore.length > 0) {
            List<net.kyori.adventure.text.Component> l = new ArrayList<>();
            for (String s : lore) l.add(Util.mm(s));
            meta.lore(l);
        }
        it.setItemMeta(meta);
        return it;
    }

    private static Enchantment ench(String key) {
        return RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).get(NamespacedKey.minecraft(key));
    }

    private static ItemStack santaHat() {
        ItemStack it = new ItemStack(Material.LEATHER_HELMET);
        LeatherArmorMeta m = (LeatherArmorMeta) it.getItemMeta();
        m.setColor(Color.RED);
        m.displayName(Util.mm("<red><bold>Czapka Mikołaja"));
        m.lore(List.of(Util.mm("<gray>Ciepła i bardzo świąteczna."), Util.mm("<dark_gray>Nagroda z Zimowej Wioski")));
        Enchantment prot = ench("protection");
        Enchantment unb = ench("unbreaking");
        if (prot != null) m.addEnchant(prot, 2, true);
        if (unb != null) m.addEnchant(unb, 2, true);
        it.setItemMeta(m);
        return it;
    }

    private static ItemStack winterBoots() {
        ItemStack it = new ItemStack(Material.LEATHER_BOOTS);
        LeatherArmorMeta m = (LeatherArmorMeta) it.getItemMeta();
        m.setColor(Color.fromRGB(180, 230, 255));
        m.displayName(Util.mm("<aqua><bold>Śnieżne Buty"));
        m.lore(List.of(Util.mm("<gray>Lekkie jak śnieżynka."), Util.mm("<dark_gray>Nagroda z Zimowej Wioski")));
        Enchantment ff = ench("feather_falling");
        Enchantment unb = ench("unbreaking");
        if (ff != null) m.addEnchant(ff, 2, true);
        if (unb != null) m.addEnchant(unb, 2, true);
        it.setItemMeta(m);
        return it;
    }

    private static ItemStack fireworks(int amount) {
        ItemStack it = new ItemStack(Material.FIREWORK_ROCKET, amount);
        FireworkMeta m = (FireworkMeta) it.getItemMeta();
        m.setPower(2);
        m.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.BALL_LARGE)
                .withColor(Color.RED, Color.YELLOW, Color.LIME).withFade(Color.WHITE).trail(true).flicker(true).build());
        m.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.STAR)
                .withColor(Color.AQUA, Color.BLUE).withFade(Color.FUCHSIA).flicker(true).build());
        m.displayName(Util.mm("<gold><bold>Fajerwerki Sylwestrowe"));
        m.lore(List.of(Util.mm("<gray>Odpal o północy!")));
        it.setItemMeta(m);
        return it;
    }

    private static ItemStack champagne(int amount) {
        return item(Material.HONEY_BOTTLE, amount, "<yellow><bold>Szampan Noworoczny", "<gray>Za zdrowie i szczęśliwy Nowy Rok!");
    }

    private static ItemStack elixir(int amount) {
        ItemStack it = new ItemStack(Material.POTION, amount);
        PotionMeta m = (PotionMeta) it.getItemMeta();
        m.addCustomEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 180, 1), true);
        m.addCustomEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 20 * 180, 0), true);
        m.setColor(Color.fromRGB(255, 215, 0));
        m.displayName(Util.mm("<light_purple><bold>Eliksir Noworocznej Szansy"));
        m.lore(List.of(Util.mm("<gray>Szybkość i noktowizja na 3 minuty."), Util.mm("<dark_gray>Uwarzony przez Alchemiczkę")));
        it.setItemMeta(m);
        return it;
    }

    // ================================================================ instalacja

    private static LootManager.Entry lootEntry(ItemStack it, double chance, int min, int max) {
        LootManager.Entry e = new LootManager.Entry();
        e.item = it.clone();
        e.item.setAmount(1);
        e.chance = chance;
        e.min = min;
        e.max = max;
        return e;
    }

    private static QuestDef addQuest(QuestManager qm, String id, String npc, String name, String desc,
                                     QuestDef.Type type, String target, int amount, String repeat, String requires,
                                     int xp, int currency, ItemStack... items) {
        if (qm.quest(id) != null) return null;
        QuestDef q = qm.createQuest(id, npc);
        q.name = name;
        q.description = desc;
        q.type = type;
        q.target = target;
        q.amount = amount;
        q.repeat = repeat;
        q.requires = requires;
        q.rewardXp = xp;
        q.rewardCurrency = currency;
        for (ItemStack it : items) q.rewardItems.add(it);
        return q;
    }

    private static void addIfMissing(LootManager lm, String tableId, Material m, double chance, int min, int max) {
        LootManager.Table t = lm.get(tableId);
        if (t == null) return;
        for (LootManager.Entry e : t.entries) if (e.item.getType() == m && !e.item.hasItemMeta()) return;
        t.entries.add(lootEntry(new ItemStack(m), chance, min, max));
    }

    private static Location far(World w, Location center, double angleDeg, double dist) {
        double a = Math.toRadians(angleDeg);
        for (int i = 0; i < 8; i++) {
            double x = center.getX() + Math.cos(a) * dist;
            double z = center.getZ() + Math.sin(a) * dist;
            Location l = new Location(w, x, 64, z);
            if (w.getWorldBorder().isInside(l)) {
                int y = w.getHighestBlockYAt((int) x, (int) z, HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1;
                return new Location(w, x, y, z);
            }
            dist *= 0.6;
        }
        return center.clone();
    }

    public static String installWinter(EventSmpPlugin plugin, Player admin, boolean reset) {
        QuestManager qm = plugin.quests();
        World w = admin.getWorld();
        Location c = admin.getLocation();

        if (reset) for (String id : QUEST_IDS) if (qm.quest(id) != null) qm.removeQuest(id);

        // ---------- składniki do eventówek w lootach airdropów i bossów (tylko jeśli ich jeszcze nie ma)
        LootManager lm = plugin.loot();
        addIfMissing(lm, "airdrop", Material.ENDER_PEARL, 35, 2, 6);
        addIfMissing(lm, "airdrop", Material.BLAZE_ROD, 30, 2, 5);
        addIfMissing(lm, "airdrop", Material.PHANTOM_MEMBRANE, 30, 2, 6);
        addIfMissing(lm, "airdrop", Material.GOLD_BLOCK, 20, 1, 2);
        addIfMissing(lm, "airdrop", Material.EMERALD, 35, 4, 12);
        addIfMissing(lm, "airdrop", Material.SLIME_BALL, 25, 4, 10);
        addIfMissing(lm, "boss", Material.ENDER_PEARL, 100, 4, 8);
        addIfMissing(lm, "boss", Material.BLAZE_ROD, 60, 3, 6);
        addIfMissing(lm, "boss", Material.DIAMOND_BLOCK, 40, 1, 2);
        addIfMissing(lm, "boss", Material.NETHERITE_SCRAP, 50, 1, 3);
        lm.save();

        // ---------- tabela lootu na prezenty
        boolean lootCreated = false;
        if (plugin.loot().get("noworoczny") == null) {
            LootManager.Table t = plugin.loot().create("noworoczny");
            t.entries.add(lootEntry(new ItemStack(Material.COOKIE), 100, 3, 6));
            t.entries.add(lootEntry(fireworks(1), 100, 4, 8));
            t.entries.add(lootEntry(champagne(1), 60, 1, 2));
            t.entries.add(lootEntry(new ItemStack(Material.GOLDEN_APPLE), 40, 1, 2));
            t.entries.add(lootEntry(item(Material.CAKE, 1, "<gold>Tort Noworoczny"), 30, 1, 1));
            t.entries.add(lootEntry(new ItemStack(Material.DIAMOND), 25, 1, 3));
            t.entries.add(lootEntry(new ItemStack(Material.NAME_TAG), 20, 1, 1));
            plugin.loot().save();
            lootCreated = true;
        }

        // ---------- domyślny sklep za diamenty (tylko jeśli sklep jest pusty)
        ShopManager sh = plugin.shop();
        boolean shopCreated = false;
        if (sh.all().isEmpty()) {
            sh.create(new ItemStack(Material.GOLDEN_APPLE, 2), 4, "BUY", 0, 0);
            sh.create(new ItemStack(Material.ENDER_PEARL, 8), 5, "BUY", 0, 0);
            sh.create(new ItemStack(Material.EXPERIENCE_BOTTLE, 16), 6, "BUY", 600, 0);
            sh.create(new ItemStack(Material.NAME_TAG, 1), 4, "BUY", 0, 0);
            sh.create(new ItemStack(Material.COOKED_BEEF, 32), 2, "BUY", 0, 0);
            sh.create(fireworks(16), 4, "BUY", 600, 3);
            sh.create(champagne(2), 5, "BUY", 0, 2);
            sh.create(elixir(1), 8, "BUY", 0, 2);
            sh.create(new ItemStack(Material.EMERALD, 16), 1, "SELL", 0, 0);
            sh.create(new ItemStack(Material.PHANTOM_MEMBRANE, 4), 2, "SELL", 0, 0);
            sh.create(new ItemStack(Material.NETHERITE_SCRAP, 2), 5, "SELL", 0, 0);
            sh.save();
            shopCreated = true;
        }

        // ---------- NPC
        List<NpcSpec> specs = List.of(
                new NpcSpec("mikolaj", EntityType.VILLAGER, "<red><bold>Święty Mikołaj", "SNOWFLAKE", List.of(
                        "<gray>Ho, ho, ho! Czyżby kolejny grzeczny podróżnik?",
                        "<gray>Elfy w warsztacie nie nadążają z pakowaniem prezentów…",
                        "<gray>Pomóż mi, a Mikołaj o tym nie zapomni!")),
                new NpcSpec("straznik_zimy", EntityType.IRON_GOLEM, "<aqua><bold>Strażnik Zimy", "SNOWFLAKE", List.of(
                        "<gray>Zamieć wzmaga się z każdą nocą. Wioska potrzebuje obrońców.",
                        "<gray>Lód skrywa więcej, niż widać na pierwszy rzut oka…")),
                new NpcSpec("alchemiczka", EntityType.WITCH, "<light_purple><bold>Alchemiczka Szczęścia", "HAPPY_VILLAGER", List.of(
                        "<gray>Szszsz… czujesz? Szczęście na nowy rok trzeba samemu uwarzyć.",
                        "<gray>Przynieś mi składniki, a ja zrobię resztę…")),
                new NpcSpec("kowal_zimowy", EntityType.VILLAGER, "<gold><bold>Kowal Zimowy", "FLAME", List.of(
                        "<gray>Młot sam się nie podniesie, przyjacielu.",
                        "<gray>Zima jest długa, a piece wciąż głodne opału i rudy.")),
                new NpcSpec("lowca_duchow", EntityType.PILLAGER, "<dark_red><bold>Łowca Duchów", "END_ROD", List.of(
                        "<gray>Słyszysz to wycie? To nie wiatr.",
                        "<gray>Duchy zimowej nocy czyhają za zakrętem. Uważaj na plecy.")),
                new NpcSpec("podroznik", EntityType.WANDERING_TRADER, "<green><bold>Zagubiony Podróżnik", "NOTE", List.of(
                        "<gray>Widziałem światła daleko za horyzontem… nie wiem, co to było.",
                        "<gray>Mapa? Po co mapa, skoro masz nogi!")),
                new NpcSpec("pan_sylwester", EntityType.EVOKER, "<yellow><bold>Pan Sylwester", "FIREWORK", List.of(
                        "<gray>Szanowni państwo! Do północy coraz bliżej!",
                        "<gray>Proch, szampan i dobra zabawa – oto przepis na Nowy Rok!")),
                new NpcSpec("kupiec_diamentow", EntityType.VILLAGER, "<aqua><bold>Kupiec Diamentów", "END_ROD", List.of(
                        "<gray>Diament to dziś najcenniejsza waluta! Kupuj i sprzedawaj u mnie.",
                        "<gray>Dobre ceny, uczciwa waga – zapraszam do sklepu!")),
                new NpcSpec("skarbnik_granicy", EntityType.WANDERING_TRADER, "<gold><bold>Skarbnik Granicy", "NOTE", List.of(
                        "<gray>Wspólny skarbiec rośnie diament po diamencie.",
                        "<gray>Gdy się zapełni, granica świata się odsunie – dla nas wszystkich!")));

        int npcCreated = 0;
        double step = 2 * Math.PI / specs.size();
        for (int i = 0; i < specs.size(); i++) {
            NpcSpec s = specs.get(i);
            if (qm.npc(s.id()) != null) continue;
            double ang = i * step;
            int x = (int) Math.floor(c.getX() + Math.cos(ang) * 6);
            int z = (int) Math.floor(c.getZ() + Math.sin(ang) * 6);
            int y = w.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1;
            if (Math.abs(y - c.getBlockY()) > 8) y = c.getBlockY();
            Location l = new Location(w, x + 0.5, y, z + 0.5);
            NpcDef n = qm.createNpc(s.id(), l);
            n.type = s.type();
            n.name = s.name();
            n.particle = s.particle();
            n.dialog = new ArrayList<>(s.dialog());
            n.action = switch (s.id()) {
                case "kupiec_diamentow" -> "SHOP";
                case "skarbnik_granicy" -> "FUND";
                default -> "QUESTS";
            };
            double dx = c.getX() - l.getX(), dz = c.getZ() - l.getZ();
            n.yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            qm.saveNpcs();
            qm.respawnNpc(n);
            npcCreated++;
        }

        // ---------- questy (dłuższe łańcuchy, większe ilości)
        int q = 0;
        QuestDef.Type K = QuestDef.Type.KILL, M = QuestDef.Type.MINE, D = QuestDef.Type.DELIVER, V = QuestDef.Type.VISIT;

        // Mikołaj
        q += add(addQuest(qm, "mikolaj_pierniczki", "mikolaj", "<red>Pierniczki dla elfów",
                "Elfy zgłodniały przy pakowaniu. Potrzebuję mnóstwa ciasteczek!", D, "COOKIE", 64, "ONCE", "", 200, 2,
                new ItemStack(Material.GOLDEN_APPLE, 1)));
        q += add(addQuest(qm, "mikolaj_niegrzeczne", "mikolaj", "<red>Lista niegrzecznych",
                "Niegrzeczne zombie straszą w nocy. Wybij całą hordę.", K, "ZOMBIE", 150, "ONCE", "mikolaj_pierniczki", 400, 4,
                new ItemStack(Material.GOLDEN_APPLE, 2)));
        q += add(addQuest(qm, "mikolaj_prezenty", "mikolaj", "<red>Złoto na prezenty",
                "Prezenty same się nie kupią. Przynieś mi sztabki złota.", D, "GOLD_INGOT", 48, "ONCE", "mikolaj_niegrzeczne", 500, 6, santaHat()));
        q += add(addQuest(qm, "mikolaj_sniezki", "mikolaj", "<white>Śnieżki dla dzieciaków",
                "Dzieci chcą bitwy na śnieżki! Codziennie przyda się świeża dostawa.", D, "SNOWBALL", 32, "DAILY", "", 80, 1,
                new ItemStack(Material.COOKIE, 4)));
        q += add(addQuest(qm, "mikolaj_wigilia", "mikolaj", "<red>Tygodniowa Wigilia",
                "Raz w tygodniu wydajemy wielką kolację. Przynieś dwa torty.", D, "CAKE", 2, "WEEKLY", "mikolaj_pierniczki", 400, 4, elixir(1)));

        // Strażnik Zimy
        q += add(addQuest(qm, "straznik_szkielety", "straznik_zimy", "<aqua>Szkielety w zamieci",
                "W zamieci grasują szkielety. Oczyść okolicę!", K, "SKELETON", 80, "ONCE", "", 300, 3));
        q += add(addQuest(qm, "straznik_pajaki", "straznik_zimy", "<aqua>Lodowe pająki",
                "Pająki zaplątały lodowe sieci wokół wioski.", K, "SPIDER", 80, "ONCE", "straznik_szkielety", 400, 4,
                new ItemStack(Material.GOLDEN_APPLE, 2)));
        q += add(addQuest(qm, "straznik_mroz", "straznik_zimy", "<aqua>Mróz w kościach",
                "Ostatnia próba: wybij trzysta potworów, zanim zima zamknie wioskę.", K, "ANY", 300, "ONCE", "straznik_pajaki", 600, 6, winterBoots()));
        q += add(addQuest(qm, "straznik_patrol", "straznik_zimy", "<aqua>Nocny patrol",
                "Codzienny patrol: wybij potwory zbliżające się do wioski.", K, "ANY", 120, "DAILY", "", 150, 2));
        q += add(addQuest(qm, "straznik_tydzien", "straznik_zimy", "<aqua>Wielkie polowanie",
                "Tygodniowe wyzwanie dla najtwardszych: siedemset potworów.", K, "ANY", 700, "WEEKLY", "straznik_szkielety", 700, 8,
                new ItemStack(Material.ENDER_PEARL, 4)));

        // Alchemiczka
        q += add(addQuest(qm, "alchemiczka_cukier", "alchemiczka", "<light_purple>Słodki eliksir",
                "Eliksir szczęścia musi być słodki. Przynieś mi dużo cukru.", D, "SUGAR", 64, "ONCE", "", 150, 0, elixir(1)));
        q += add(addQuest(qm, "alchemiczka_iskra", "alchemiczka", "<light_purple>Iskra szczęścia",
                "Do drugiej warki potrzebuję świecącego pyłu.", D, "GLOWSTONE_DUST", 48, "ONCE", "alchemiczka_cukier", 300, 3, elixir(1)));
        q += add(addQuest(qm, "alchemiczka_plomien", "alchemiczka", "<light_purple>Płomień Nowego Roku",
                "Ostatni składnik wymaga ognia z Netheru. Przynieś proszek z płomyków.", D, "BLAZE_POWDER", 32, "ONCE", "alchemiczka_iskra", 600, 6, elixir(2)));

        // Kowal
        q += add(addQuest(qm, "kowal_rudy", "kowal_zimowy", "<gold>Żyła zimowego złota",
                "Piece wystygły. Przynieś kruszcu z głębin – wykop rudy!", M, "ORES", 250, "ONCE", "", 400, 6));
        q += add(addQuest(qm, "kowal_choinki", "kowal_zimowy", "<gold>Choinki dla wioski",
                "Potrzebuję drewna na ozdoby i opał. Zetnij sporo drzew.", M, "LOGS", 300, "ONCE", "", 250, 3,
                new ItemStack(Material.GOLDEN_APPLE, 3)));
        q += add(addQuest(qm, "kowal_gleboka_zyla", "kowal_zimowy", "<gold>Głęboka żyła",
                "Najcenniejszy kruszec leży najgłębiej. Wykop szczątki starożytne z Netheru.", M, "ANCIENT_DEBRIS", 6, "ONCE", "kowal_rudy", 800, 10,
                new ItemStack(Material.DIAMOND_BLOCK, 1)));
        q += add(addQuest(qm, "kowal_wegiel", "kowal_zimowy", "<gold>Zapas węgla",
                "Co dzień palę w piecu. Przynieś węgiel, a nie pożałujesz.", D, "COAL", 64, "DAILY", "", 100, 2));

        // Łowca Duchów
        q += add(addQuest(qm, "lowca_creepery", "lowca_duchow", "<dark_red>Wybuchowe duchy",
                "Creepery zamieniają zimowe noce w piekło. Pozbądź się ich.", K, "CREEPER", 60, "ONCE", "", 400, 5,
                new ItemStack(Material.GOLDEN_APPLE, 2)));
        q += add(addQuest(qm, "lowca_enderman", "lowca_duchow", "<dark_red>Cienie nocy",
                "Wysokie cienie wędrują o północy. Zabij je, ale nie patrz im w oczy.", K, "ENDERMAN", 25, "ONCE", "lowca_creepery", 700, 8, elixir(1)));
        q += add(addQuest(qm, "lowca_boss", "lowca_duchow", "<dark_red>Pogromca Tytana",
                "Prawdziwy test. Pokonaj bossa eventowego, a staniesz się legendą.", QuestDef.Type.KILL_BOSS, "ANY", 1, "ONCE", "lowca_enderman",
                1500, 15, fireworks(16), champagne(2)));
        q += add(addQuest(qm, "lowca_boss_trojka", "lowca_duchow", "<dark_red>Trzykrotny Pogromca",
                "Tylko trzech bossów starczy, by udowodnić, że to nie przypadek.", QuestDef.Type.KILL_BOSS, "ANY", 3, "ONCE", "lowca_boss",
                3000, 30, new ItemStack(Material.NETHERITE_SCRAP, 2), new ItemStack(Material.TOTEM_OF_UNDYING, 1)));

        // Podróżnik (wizyty, coraz dalej)
        QuestDef v1 = addQuest(qm, "podroznik_swiatelko", "podroznik", "<green>Światełko na horyzoncie",
                "Dojdź tam, gdzie widziałem światła. To kawał drogi.", V, "ANY", 1, "ONCE", "", 400, 4, fireworks(8));
        if (v1 != null) {
            Location l = far(w, c, 45, 600);
            v1.world = w.getName();
            v1.vx = l.getBlockX();
            v1.vy = l.getBlockY();
            v1.vz = l.getBlockZ();
            v1.radius = 10;
            q++;
        }
        QuestDef v2 = addQuest(qm, "podroznik_pocztowka", "podroznik", "<green>Pocztówka z daleka",
                "Jeszcze dalej! Dotrzyj na przeciwny koniec świata.", V, "ANY", 1, "ONCE", "podroznik_swiatelko", 800, 8,
                item(Material.SPYGLASS, 1, "<green>Luneta Podróżnika", "<gray>Dla tych, co patrzą dalej."));
        if (v2 != null) {
            Location l = far(w, c, 225, 1200);
            v2.world = w.getName();
            v2.vx = l.getBlockX();
            v2.vy = l.getBlockY();
            v2.vz = l.getBlockZ();
            v2.radius = 10;
            q++;
        }
        QuestDef v3 = addQuest(qm, "podroznik_koniec_swiata", "podroznik", "<green>Koniec świata",
                "Ostatnia wyprawa. Tam, gdzie kończą się mapy.", V, "ANY", 1, "ONCE", "podroznik_pocztowka", 1500, 15,
                new ItemStack(Material.GOLDEN_APPLE, 4), champagne(2));
        if (v3 != null) {
            Location l = far(w, c, 135, 2000);
            v3.world = w.getName();
            v3.vx = l.getBlockX();
            v3.vy = l.getBlockY();
            v3.vz = l.getBlockZ();
            v3.radius = 10;
            q++;
        }

        // Pan Sylwester
        q += add(addQuest(qm, "sylwester_proch", "pan_sylwester", "<yellow>Proch na 31 grudnia",
                "Na pokaz potrzeba prochu! Sto dwadzieścia osiem porcji.", D, "GUNPOWDER", 128, "ONCE", "", 300, 0, fireworks(16)));
        q += add(addQuest(qm, "sylwester_polnoc", "pan_sylwester", "<yellow>Pięćset potworów do północy",
                "Zanim wybije północ, uprzątnij pięćset potworów. Nikt nie chce ich na imprezie!", K, "ANY", 500, "ONCE", "sylwester_proch", 800, 8, champagne(2)));
        q += add(addQuest(qm, "sylwester_final", "pan_sylwester", "<yellow>Wielki Finał Roku",
                "Dla prawdziwego mistrza zabawy: trzydzieści dwa diamenty na wielki finał.", D, "DIAMOND", 32, "ONCE", "sylwester_polnoc",
                2500, 25, fireworks(32), champagne(3), item(Material.CAKE, 1, "<gold><bold>Tort Noworoczny", "<gray>Nagroda Wielkiego Finału")));

        // ---------- wspólne cele i questy drużynowe
        q += add(coop(addQuest(qm, "wspolny_obrona", "straznik_zimy", "<aqua>Wielka Obrona Wioski",
                "Cała wioska musi stanąć razem: wspólnie wybijcie 2000 potworów. Nikt nie zrobi tego sam.", K, "ANY", 2000, "WEEKLY", "",
                800, 10, new ItemStack(Material.GOLDEN_APPLE, 3), fireworks(8)), true, 3));
        q += add(coop(addQuest(qm, "wspolna_kopalnia", "kowal_zimowy", "<gold>Wspólna kopalnia",
                "Odbudujmy zapasy wioski! Razem wykopcie 1500 rud.", M, "ORES", 1500, "WEEKLY", "",
                800, 12, new ItemStack(Material.DIAMOND, 6)), true, 2));
        q += add(coop(addQuest(qm, "wspolna_kolacja", "mikolaj", "<red>Wielka kolacja",
                "Wspólna kolacja dla całej wioski: zbierzcie razem 400 ciasteczek.", D, "COOKIE", 400, "WEEKLY", "",
                500, 8, champagne(2), item(Material.CAKE, 1, "<gold><bold>Tort Noworoczny", "<gray>Nagroda za wspólną kolację")), true, 2));
        q += add(coop(addQuest(qm, "wspolny_proch", "pan_sylwester", "<yellow>Wspólny proch na pokaz",
                "Na wielki pokaz potrzeba 600 prochu. Złóżcie się wszyscy!", D, "GUNPOWDER", 600, "WEEKLY", "",
                600, 10, fireworks(32), champagne(2)), true, 3));
        q += add(coop(addQuest(qm, "lowca_boss_druzyna", "lowca_duchow", "<dark_red>Polowanie w watasze",
                "Tytana nie pokona jeden śmiałek. Pokonajcie bossa razem, w co najmniej dwie osoby.", QuestDef.Type.KILL_BOSS, "ANY", 1, "ONCE", "lowca_boss",
                2000, 20, new ItemStack(Material.TOTEM_OF_UNDYING, 1), new ItemStack(Material.NETHERITE_SCRAP, 2)), false, 2));
        QuestDef vw = coop(addQuest(qm, "podroznik_wspolna", "podroznik", "<green>Wyprawa we dwoje",
                "Dotrzyjcie razem do punktu, który wskażę. Samotnik tego nie zaliczy.", V, "ANY", 1, "ONCE", "podroznik_swiatelko",
                800, 8, fireworks(8), champagne(1)), false, 2);
        if (vw != null) {
            Location l = far(w, c, 315, 800);
            vw.world = w.getName();
            vw.vx = l.getBlockX();
            vw.vy = l.getBlockY();
            vw.vz = l.getBlockZ();
            vw.radius = 12;
            q++;
        }

        qm.saveQuests();

        if (reset) return "<green>Zaktualizowano questy „Zimowej Wioski” (<white>" + q + "<green> questów, dłuższe łańcuchy i większe ilości). "
                + "Postęp i ukończone questy graczy zostają.";
        if (npcCreated == 0 && q == 0 && !lootCreated && !shopCreated) return "<yellow>Paczka „Zimowa Wioska” jest już zainstalowana. Aby wgrać nowe, trudniejsze questy: Shift+PPM w panelu albo /esmp pack zima reset.";
        return "<green>Zainstalowano „Zimową Wioskę”: <white>" + npcCreated + "<green> NPC, <white>" + q + "<green> questów"
                + (lootCreated ? ", tabela lootu „noworoczny”" : "") + (shopCreated ? ", domyślny sklep za diamenty" : "") + ". NPC stoją w kółku wokół Ciebie.";
    }

    private static QuestDef coop(QuestDef q, boolean community, int minTeam) {
        if (q != null) {
            q.community = community;
            q.minTeam = minTeam;
        }
        return q;
    }

    private static int add(QuestDef q) {
        return q == null ? 0 : 1;
    }
}
