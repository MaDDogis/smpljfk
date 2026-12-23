# EventSMP (Paper 1.21.x)

Osobny plugin: groby po śmierci, airdropy, bossowie, zlecenia na głowy,
granica świata, sezony i rankingi, logi (plik + Discord).
WSZYSTKO ustawiasz w grze: **/esmp admin**.

## Budowanie
Java 21 + Maven: `mvn clean package` -> `target/EventSMP.jar` -> do `plugins/`.
Albo wgraj projekt na GitHub: build robi się sam (Actions -> Artifacts).

## Szybki start
1. `/esmp admin` - panel admina.
2. Airdropy/bossowie: ustaw Obszar eventów, tabele lootu, włącz harmonogram.
3. Zlecenia: `/esmp board` (Tablica Zleceń), `/esmp compass` (Kompas Tropiciela).

## Opcjonalnie: logowanie craftów z EventItems
W EventItems, w CraftService.craft() po udanym craftcie dodaj:
    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "esmp hook craft " + p.getName() + " " + d.id + " " + plugin.data().total(d.id));
(jeśli EventSMP nie jest zainstalowany, komenda po prostu nic nie robi)

## NPC i questy
`/esmp admin` -> NPC i questy. NPC to własne moby (wieśniak itp.) stawiane tam, gdzie stoisz.
Typy questów: zabijanie (moby/gracze/bossy), kopanie, oddawanie przedmiotów, wizyta w miejscu.
Gracze: `/quests` (dziennik), prawy klik na NPC (rozmowa i odbiór nagrody).

## Zimowa Wioska i Nowy Rok
`/esmp admin` -> NPC i questy -> "Paczka: Zimowa Wioska" (Shift+LPM) albo `/esmp pack zima`.
7 NPC w kółku wokół Ciebie i ok. 20 questów. O północy 1 stycznia: odliczanie, pokaz fajerwerków i prezenty
(`/esmp admin` -> Nowy Rok; testy: `/esmp newyear test|countdown|fireworks`).
