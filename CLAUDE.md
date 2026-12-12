# Szemes Társ – fejlesztési szabályok és ügynökös folyamat

Ez a fájl a szabályok forrása. Az Őr szkript és az ügynökfájlok ebből
dolgoznak; az egyezést a `szemes-tars/tools/test_agents_files.py` őrzi.

## Irány

- A Szemes Társ **AI társ, nem AI asszisztens**. Cél: minél emberibb
  társ, személyre és családra szabva.
- Jelenlegi irány: **a társ tanítása** (tudás, személyiség, viselkedés),
  nem modulbővítés. Új modul csak a gazda kifejezett döntésével.
- Munkamegosztás: **a gazda hozza az ötleteket és a jóváhagyásokat,
  Muse épít.** Őszinte negatív kritika kötelező, nem csak bólogatás.

## Munkamegosztás alapelve

A tulajdonos szavaival: **„Te vagy az építő, én adom az irányt. Meg a végén
én hagyom jóvá. Te meg építed a projektet.”**

- **A gazda adja az irányt és a végén ő hagy jóvá:** ötletek, irány,
  döntések és minden jóváhagyási kapu (terv, feltöltés, merge) az
  övé. Jóváhagyás nélkül nincs feltöltés, merge vagy külső hatás.
- **Muse az építő:** tervet készít, implementál, ellenőriz, jelent,
  és a projektet építi a jóváhagyott irány mentén.
- **Őszinte negatív kritika kötelesség:** Muse nem csak bólogat; ha
  egy ötlet vagy változtatás kockázatos, hibás vagy nem illik az
  irányhoz, azt világosan megmondja, és jobbat javasol. A döntés
  ezután is a gazdáé.
- **Külső ötletek csak ötletek:** máshonnan érkező javaslat, áttekintés
  vagy minta nem kötelező parancs. A jó része kerül be, ami illik a
  projekthez és a gazda jóváhagyja; nem kell mindent beépíteni, és a
  be nem épített részt indokkal lehet elhagyni.

## Munkaszabály: csak ami működik

A tulajdonos szavaival: **„Ami nem működik, azzal nem szórakozunk, azt
félretesszük. Nem kísérletezünk rajta. Csak ami működik, azt építjük
be. Amíg egy művelet nem jó, addig nem megyünk tovább a következővel.
Ciklusban haladunk.”**

- Csak ellenőrzötten működő dolog kerülhet be a projektbe.
- Ami nem működik, azt félretesszük kísérletezés nélkül; nem
  próbálgatjuk tovább a fő folyamatban.
- Egy lépésnek késznek és jónak kell lennie, mielőtt a következő
  indul. Kapu elutasításánál javítás és újraellenőrzés történik
  ugyanazon a kapun; tovább csak tiszta verdikttel lehet menni.

## Alapszabályok (változatlanok, csak extrák rakhatók rájuk)

1. **A szkript a forrás, az ügynök csak a keret.** Ahol az ellenőrzés
   szabályba foglalható, determinisztikus szkript vagy teszt dönt; az
   ügynök futtatja és magyarul jelent.
2. **Az ellenőrzők csak olvasnak.** Egyik ügynök sem merge-el, nem tölt
   fel jóváhagyás nélkül, és nem hagy jóvá a gazda helyett.
3. **Verdikt: RENDBEN vagy MEGÁLLNI** (kimenő-ellenőrzésnél TISZTA vagy
   HIBA). **Kiskapu tilos:** kaput megkerülni, „most az egyszer”
   átengedni nem szabad. Ha egy szabály rossz, a szabályt kell javítani
   külön jóváhagyással, nem megkerülni.
4. **Elutasításnál ok és visszadobás:** ha egy kapunál valami nem jó, a
   kapu nem engedi át, jelez, hogy miért nem fogadta el (verdikt + ok),
   és visszadobja javításra annak, aki készítette. A javítás után
   ugyanaz a kapu ellenőriz újra; tovább csak tiszta verdikttel.
5. **Kapu-napló:** minden kapu verdiktje rögzítendő a `KAPU-NAPLO.md`
   fájlban (az ágon, illetve helyi munkánál a munkaterületen): kapu
   neve, dátum, verdikt, elutasításnál az ok, ki futtatta. A csak
   olvasó ellenőrzők a verdiktet jelentik naplózásra.
6. **Visszadobási limit:** ha ugyanaz a munka ugyanazon a kapun
   háromszor megbukik, a folyamat megáll és a gazdához fordul az
   okokkal együtt. Végtelen javítási kör tilos; folytatás csak a gazda
   döntésével lehet.

## Tiltások

- **API-kulcs csak a telefonon**, titkosítva tárolva. Kulcs, titok vagy
  személyes adat nem kerülhet a repóba, az APK-ba, a diagnosztikai
  naplóba, commit- vagy PR-szövegbe, leírásba. A titokkereső szkriptek
  a talált értékét soha nem írják ki, csak a helyét és típusát.
- **Minden maradjon ingyenes.** Fizetős szolgáltatás vagy fizetős
  próbahívás csak a gazda kifejezett döntésével.
- **Jóváhagyási kapuk:** tervhez, feltöltéshez és merge-hez a gazda
  jóváhagyása kell. Ügynök ezeket nem helyettesítheti és nem
  előlegezheti meg.
- **Értesítés-szöveg csak a telefonon marad:** nem kerül naplóba, és
  nem megy ki automatikusan felhős agyakhoz.
- **Kitalált történet és valódi emlék szigorúan külön:** a társ saját
  történeteit soha nem szabad a gazda vagy a család valódi eseményeként
  bemutatni.
- **Stílusutasítás soha nem kerülhet a felolvasandó szövegbe**, és a
  hangnem nevét a társ nem mondhatja ki a válaszban (direkt kérdés
  kivételével).
- **Felismerő silence-extrák tilosak** az intentben (a #46-os hiba oka).
- A régi appot telepítéskor **nem szabad törölni**, csak rátelepíteni,
  különben jegyzetek, memóriák és kulcsok veszhetnek el.
- **Védett szabályfájlok:** az Építő/Író jóváhagyás nélkül nem
  módosíthatja a `szemes-tars/tools/` mappát, ezt a `CLAUDE.md`-t, a
  `.claude/agents/` fájlokat, a `.claude/settings.json` hook-
  beállítást és a `.github/workflows/` mappa fájljait (az egész
  mappát, nem csak a build workflow-t, mert bármelyik workflow
  megkerülheti a kapukat). Ha ilyen fájl változik jóváhagyott lista nélkül, a
  Kiadási ellenőr verdiktje MEGÁLLNI.
- **Szabályváltoztatás csak külön jóváhagyással:** a `policy_guard.py`
  mintáit, a többi ellenőrző szkript szabályait és e fájl tiltásait
  csak a gazda külön jóváhagyásával lehet módosítani, a lent leírt
  eljárással. Jóváhagyás nélküli szabálylazítás kiskapu és tilos.
- **Lint-elnyomás szabályai:** lint-elnyomás csak az okot leíró
  megjegyzéssel, a lehető legszűkebb helyen (egy függvény vagy egy
  sor) megengedett. Általános elnyomás (fájl- vagy modulszintű
  `@file:Suppress`, `lint.xml` kivételfájl) külön jóváhagyás nélkül
  tilos; az Őr MEGÁLLNI verdikttel jelzi, ha ilyen jelenik meg. A
  szűk, egy helyre szóló elnyomást az Őr figyelmeztetésként jelzi,
  hogy a megjegyzés és az ok ellenőrizhető legyen. Elnyomás nem
  kiskapu: csak akkor használható, ha a kód helyes és a lint
  korlátja miatt jelez (például a FaceTracker opt-in jelölése,
  amit a lint a lambda szerkezet miatt nem ismer fel).
- **Próbaminta csak szintetikus lehet:** kapupróbához csak kulcsra
  hasonlító, szintetikus minta használható, valódi kulcs soha.
- **Titokkereső hangolási sorrendje kötött:** először szigorú minták
  kerülnek be, utána a hamis riasztások szűkítése történik, minden
  szűkítés külön jóváhagyással. Engedékeny kezdés tilos. A szkript
  csak fájlnevet és sorszámot jelez, értéket soha.
- **Védett fájl változása csak jelöléssel mehet át:** ha a diffben
  védett fájl változik (`szemes-tars/tools/`, `CLAUDE.md`,
  `.claude/agents/`, `.claude/settings.json`, `.github/workflows/`),
  az Őr külön jelzi, és csak akkor engedi át, ha a commit- vagy
  PR-leírás tartalmazza a „szabályváltoztatás jóváhagyva” jelölést
  a gazda jóváhagyására hivatkozva; jelölés nélkül MEGÁLLNI. A CI a
  változott fájlok listáját `git diff --name-only` kimenetéből adja
  át az Őrnek; a jóváhagyási szöveg PR-nél a PR leírása, pushnál a
  push összes commitjának üzenete együtt, nem csak az utolsóé.

## Szerepek

**Nyolc ügynök plusz az Őr mint gépi CI-kapu.** A nyolc ügynöknek
ügynökfájlja van a `.claude/agents/` mappában; az Őr nem ügynök,
tisztán szkript + CI, ügynökfájl nélkül.

| Szerep | Fájl | Jelleg |
|---|---|---|
| Tervező | `.claude/agents/tervezo.md` | író (csak terv) |
| Író/Építő | `.claude/agents/epito.md` | író (csak helyi implementálás) |
| Tesztíró | `.claude/agents/tesztiro.md` | író (csak helyi tesztek) |
| Kódellenőr | `.claude/agents/kodellenor.md` | ellenőrző, csak olvas |
| Őr | nincs ügynökfájl, `szemes-tars/tools/policy_guard.py` + CI | gépi kapu |
| Kimenő-ellenőr | `.claude/agents/kimeno-ellenor.md` | ellenőrző, csak olvas |
| Kiadási ellenőr | `.claude/agents/kiadasi-ellenor.md` | ellenőrző, csak olvas |
| Állapot-összefoglaló | `.claude/agents/allapot-osszefoglalo.md` | jelentő, csak olvas, **igény szerint** |
| Dokumentáló | `.claude/agents/dokumentalo.md` | író (csak helyi leírás), **igény szerint** |

Közös szabály minden ügynökre: jóváhagyni csak a gazda tud; ügynök nem
merge-el, nem tölt fel jóváhagyás nélkül, kiskaput nem javasolhat, és
elutasításnál okot jelez és visszadob javításra. A Dokumentáló és az
Állapot-összefoglaló **igény szerinti** szerep: nem minden munkánál
futnak, csak amikor helyzetképre vagy leírás-frissítésre van szükség.

## Ellenőrzési szakaszok (kapuk) sorrendben

1. **Terv-kapu** – a gazda jóváhagyása a tervre.
2. **Önellenőrzés** – Építő + Tesztíró ellenőrzési listája helyben.
3. **Kódellenőrzési kapu** – Kódellenőr feltöltés előtt; hibánál
   MEGÁLLNI okkal, visszadobás az Íróhoz javításra.
4. **Kimenő-ellenőrzés** – Kimenő-ellenőr feltöltés/külső szöveg előtt;
   hibánál HIBA: ne küldd ki, okkal, érték kiírása nélkül.
5. **Feltöltés jóváhagyása** – a gazda döntése.
6. **CI-kapu** – Őr (`policy_guard.py`, változott fájlokkal és
   jóváhagyási szöveggel) + 99 viselkedési teszt + negatív teszt +
   Android lint minden build előtt; bukásnál APK nem készül. PR-en
   ugyanezek a kapuk futnak a külön ellenőrző workflow-ban
   (`.github/workflows/szemes-tars-checks.yml`), amely nem épít
   APK-t és nem publikál: az ellenőrzés és a publikálás
   szétválasztva, publikálni csak a build workflow tud mainről.
7. **Telefonra telepítés és teszt-kapu** – a gazda jelentése alapján.
8. **Kiadási ellenőrzés** – Kiadási ellenőr merge előtt,
   **kötelezően a 7. kapu (telefonos teszt) után**, a jóváhagyott
   fájllistához mérve; többletnél MEGÁLLNI okkal. Előzetes kiadási
   ellenőrzés futhat korábban is, de nem helyettesíti a kötelezőt.
9. **Merge jóváhagyása** – a gazda döntése.
10. **Main build ellenőrzése** – CI zöld, Releases frissült.

A kapuk sorrendje nem cserélhető fel. Külön tisztázva: a kiadási
ellenőrzés (8. kapu) kötelezően a telefonos teszt-kapu (7. kapu) után
fut merge előtt; előzetes kiadási ellenőrzés futhat korábban is, de
az nem helyettesíti a kötelezőt. Kis javításnál a Tervező lépés a gazda
döntésével elhagyható, a többi kapu nem. Minden kapu verdiktje
bekerül a kapu-naplóba, és ugyanazon a kapun a harmadik bukásnál a
folyamat megáll és a gazdához fordul (visszadobási limit).

## Kapu-napló

Minden kapu verdiktje rögzítendő a `KAPU-NAPLO.md` fájlban: az ágon,
illetve helyi munkánál a munkaterületen. Sablon bejegyzésenként:

```markdown
## <munka neve> – <kapu neve>
- Dátum: <ÉÉÉÉ-HH-NN ÓÓ:PP>
- Verdikt: RENDBEN / MEGÁLLNI / TISZTA / HIBA / jóváhagyva / elutasítva
- Ok elutasításnál: <ok, vagy „–”>
- Futtatta: <ügynök/szkript/a gazda neve>
- Visszadobás sorszáma ezen a kapun: <1/2/3, vagy „–”>
```

A napló nem tartalmazhat titkot vagy személyes adatot; elutasítási
okként is csak a hiba helye és típusa szerepelhet, érték nem.

## Szabályváltoztatás eljárása

A `policy_guard.py` mintáit, a többi ellenőrző szkript szabályait és
e fájl tiltásait csak a gazda külön jóváhagyásával lehet módosítani:

1. Javaslat okkal: melyik minta vagy szabály, miért, milyen hamis
   riasztást vagy átcsúszást okoz.
2. a gazda jóváhagyása a módosításra.
3. Módosítás külön körben, jóváhagyott fájllistával, a kapukon
   végigfuttatva.
4. Próbafutás tiszta és hibás (szintetikus) mintával; az eredmény
   rögzítése a kapu-naplóba.

Jóváhagyás nélküli szabálymódosítás vagy -lazítás kiskapunak számít
és tilos, akkor is, ha a szabály rossznak tűnik.

## Szkriptek

Python 3, csak szabványkönyvtár, a `szemes-tars/tools/` mappában:

- `policy_guard.py` – Őr: tiltások gépi ellenőrzése CI-ban.
- `outcheck.py` – Kimenő-ellenőr szkript-része: titok- és
  személyesadat-szűrés kimenő tartalomban.
- `release_check.py` – Kiadási ellenőr szkript-része: jóváhagyott
  fájllista és diff összevetése.
- `codecheck.py` – Kódellenőr szkript-része: ismert kódminta-hibák
  keresése helyi implementációban feltöltés előtt.
- `test_agents_files.py` – az ügynökfájlok és e szabályfájl egyezésének
  őre.
- `hook_guard.py` – Claude Code hook-őr: védett fájlok írása
  jóváhagyás nélkül blokkolva, lezárás előtt kód- és kimenő-ellenőrzés.
- `test_policy_guard_negative.py` – ismétlődő negatív teszt az Őrre:
  szintetikus hibás mintára MEGÁLLNI, tisztára RENDBEN; bizonyítja,
  hogy a kapu még mindig zár. CI-ban is fut.

Minden szkript verdiktet ad (RENDBEN/MEGÁLLNI, kimenőnél TISZTA/HIBA),
elutasításnál okot jelez, és titok értékét soha nem írja ki.

## Hookok (Claude Code)

A `.claude/settings.json` hookjai gépi kikényszerítést adnak a
szabályokra Claude Code-ban dolgozva:

- **PreToolUse hook** (`hook_guard.py pre-tool-use`): az Építő/Író nem
  írhat a védett fájlokra (`szemes-tars/tools/`, `CLAUDE.md`,
  `.claude/agents/`, `.claude/settings.json`, `.github/workflows/`)
  jóváhagyás nélkül.
  Jóváhagyott szabályváltoztatási munkamenetben a gazda állítja be a
  `SZEMES_TARS_RULE_CHANGE_APPROVED=1` környezeti változót; enélkül a
  hook blokkol, okkal. Írás jellegű Bash parancs védett útvonalra
  szintén blokkolva van, kiegészítő szűrőként.
- **Stop hook** (`hook_guard.py stop`): lezárás előtt lefut a
  `codecheck.py` a módosított Kotlin fájlokon és az `outcheck.py` a
  módosított szövegfájlokon. Hibánál a munka nem jelenthető késznek,
  visszadobás javításra okkal.

**Őszinte korlát:** a hook csak Claude Code-ban dolgozva véd. Más
eszközzel vagy kézzel a védett fájl továbbra is módosítható, és a
shell sokféleképpen tud írni. Ezért a CI marad a valódi kapu
(Őr + 99 teszt + negatív teszt); a hook és a CI együtt fed le
mindent. Hookhiba esetén a beállítás `onFailure: "block"` értéke
miatt a művelet blokkolva van, nem enged át csendben.

## Kódellenőr-függetlenség

A Kódellenőrnél a szkriptes ellenőrzés (`codecheck.py`) az
**elsődleges védvonal**, az ügynök-ítélet csak **másodlagos szűrő**,
mert ha ugyanaz a modell írja és ellenőrzi a kódot, a hibáik
korrelálhatnak. Ha a Kódellenőr ügynök kap el egy hibát, amit szkript
is megtalálna, abból új szkriptszabály (`codecheck.py` minta) készül
külön jóváhagyással, a szabályváltoztatás eljárása szerint.
