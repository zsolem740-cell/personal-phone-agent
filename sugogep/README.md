# Súgógép

Lebegő súgó-buborék Androidra, más appok felett.

## Funkciók (egy buborék, négy fül)
- **Jegyzet**: gyors, automatikusan mentődő jegyzet, másolás / beillesztés.
- **AI**: kérdés beírása, majd Claude / Perplexity / Google megnyitása előre kitöltve.
- **Védelem**: gyors telefonellenőrzés (javítási szint, képernyőzár, USB-hibakeresés, kisegítő szolgáltatások, eszközrendszergazdák, érzékeny engedélyek, nem bolti appok).
- **Súgó**: gyors beállítás-gombok, appindítók, saját gyorsszövegek (koppintásra másolódnak).

## Telepítés
1. Nyisd meg a repó **Releases** oldalát, és töltsd le a `sugogep.apk` fájlt.
2. Telepítsd (engedélyezd az ismeretlen forrásból való telepítést a böngészőnek).
3. Nyisd meg a Súgógép appot, **1.** gomb: engedély a más appok feletti megjelenítéshez.
4. **2.** gomb: indítás. A kék `?` buborék húzható, koppintásra kinyílik.
5. Leállítás: az értesítésre koppintva, vagy az app Leállítás gombjával.

## Build
GitHub Actions építi (`.github/workflows/build.yml`), minden `main`-re pusholt változás után új APK kerül a Releases oldalra.
