package hu.szemes.tars

/** Egy súgó-elem: mit tud, hogyan mondd, és internet nélkül is működik-e. */
data class HelpItem(val title: String, val text: String, val example: String, val offline: Boolean)

/** Egy súgó-csoport (a képernyős súgó egy fejezete). */
data class HelpGroup(val title: String, val items: List<HelpItem>)

/**
 * A súgó központi, kézzel írt tartalma. Ezt használja a képernyős súgó (teljes lista)
 * és a szóbeli válasz (rövid lista). Ha új eszköz kerül be, ezt a listát is bővíteni kell.
 */
object HelpContent {

    val groups: List<HelpGroup> = listOf(
        HelpGroup(
            "Idő és időjárás",
            listOf(
                HelpItem("Pontos idő és dátum", "Megmondja, hány óra van, és milyen nap van ma.", "„Hány óra van?”", true),
                HelpItem("Időjárás", "Megmondja az időjárást egy településre, több napra is.", "„Milyen idő lesz holnap Budapesten?”", false),
                HelpItem("Aktuális információ", "Híreket, árakat, tényeket keres az interneten.", "„Mi a legfrissebb hír a fociról?”", false),
            ),
        ),
        HelpGroup(
            "Időzítő és ébresztő",
            listOf(
                HelpItem("Időzítő", "Visszaszámlálót állít be az óraalkalmazásban.", "„Állíts be 10 perces időzítőt.”", true),
                HelpItem("Ébresztő", "Ébresztőt állít be adott időpontra.", "„Ébressz reggel 7-kor.”", true),
            ),
        ),
        HelpGroup(
            "Telefon",
            listOf(
                HelpItem("Appnyitás", "Megnyit egy appot a nevéről.", "„Nyisd meg a YouTube-ot.”", true),
                HelpItem("Tárcsázás", "Megnyitja a tárcsázót a számmal, a hívást te indítod.", "„Hívd fel Annát.”", false),
                HelpItem("Névjegykeresés", "Megkeresi a névjegyet és a telefonszámát.", "„Mi Anna telefonszáma?”", false),
            ),
        ),
        HelpGroup(
            "Naptár",
            listOf(
                HelpItem("Naptár nézése", "Megmondja, mi van a naptáradban a következő napokban.", "„Mi van holnap a naptáramban?”", false),
                HelpItem("Új esemény", "Megnyitja az új esemény szerkesztőjét, te mented el.", "„Vegyél fel egy találkozót péntekre.”", false),
            ),
        ),
        HelpGroup(
            "Feladatok és emlékeztetők",
            listOf(
                HelpItem("Feladat és emlékeztető", "Felveszi a feladatot, és hanggal meg értesítéssel szól, ha eljön az ideje.", "„Emlékeztess 10 perc múlva, hogy hívjam fel egy családtagot.”", true),
                HelpItem("Feladatok listázása", "Felsorolja a feladataidat.", "„Mik a feladataim?”", false),
                HelpItem("Készre jelölés", "Készre jelöli a feladatot.", "„Kész a bevásárlás.”", false),
                HelpItem("Halasztás", "Elhalasztja az emlékeztetőt.", "„Halaszd el egy órával.”", false),
            ),
        ),
        HelpGroup(
            "Jegyzetek és memória",
            listOf(
                HelpItem("Megjegyzés", "Tartós jegyzetet ment rólad, a családodról, a szokásaidról.", "„Jegyezd meg: Anna kedvenc étele a dödöle.”", false),
                HelpItem("Felejtés", "Törli a jegyzetet.", "„Felejtsd el, hogy Péter katona.”", false),
                HelpItem("Ellentmondás-ellenőrzés", "Ha egy új jegyzet ellentmond egy réginek, rákérdez, melyik az igaz.", "„Van ellentmondás a jegyzeteimben?”", false),
            ),
        ),
        HelpGroup(
            "Értesítések",
            listOf(
                HelpItem("Ki írt", "Megmondja, ki írt neked (Messenger, WhatsApp, Viber, SMS, Gmail, Telefon), csak ha kérdezed.", "„Ki írt nekem?”", false),
                HelpItem("Értesítések törlése", "Törli a tárolt értesítéseket.", "„Töröld az értesítéseimet.”", false),
            ),
        ),
        HelpGroup(
            "Beszélgetés",
            listOf(
                HelpItem("Beszélőváltás", "Megmondhatod, ki beszél éppen, hogy ne keverje össze a beszélőket; a főképernyőn a „Most: …” sorra koppintva is válthatsz.", "„Anna vagyok.”", true),
                HelpItem("Nehéz kérdések", "Elemzős, tervezős kérdésekre a nagy agy válaszol.", "„Tervezd meg a hétvégémet.”", false),
                HelpItem("Hangulat", "Érzékeli a hangulatodat, és a válaszai hangnemében igazodik hozzá.", "„Fáradt vagyok.”", false),
                HelpItem("Beszélgetés-összefoglalók", "Az ülés végén összefoglalja a beszélgetést, és később visszautal rá.", "„Emlékszel, miről beszélgettünk tegnap?”", false),
            ),
        ),
        HelpGroup(
            "Háztartási javítás",
            listOf(
                HelpItem("Hibakeresés otthon", "Háztartási hibáknál (víz, áram, fa, fal) megmondja a valószínű okokat és a biztonságos ellenőrzés módját.", "„Csöpög a csap, mi lehet a baj?”", false),
                HelpItem("Biztonságos kis munkák", "Lépésről lépésre végigvezet a biztonságos otthoni munkákon, szerszám- és anyaglistával.", "„Hogyan tisztítsam ki a szifont?”", false),
                HelpItem("Mikor kell szakember", "Veszélyes munkánál — főkapcsolón túli áram, gáz, teherhordó szerkezet — nem vezet végig, hanem megállít és szakembert javasol.", "„Kicserélhetem magam a konnektort?”", false),
            ),
        ),
        HelpGroup(
            "Kert",
            listOf(
                HelpItem("Vetési naptár", "Megmondja, mit érdemes vetni és ültetni az adott hónapban, a környék klímájához igazítva.", "„Mit vessek márciusban?”", false),
                HelpItem("Növénygondozás", "Gyakori kerti növények gondozását mondja el: fény, öntözés, tápanyag.", "„Hogyan gondozzam a paradicsomot?”", false),
                HelpItem("Kerti problémák", "Kerti bajoknál — sárguló levél, levéltetű, lisztharmat — megmondja a valószínű okokat és az első biztonságos lépést.", "„Sárgulnak a levelek, mi lehet a baj?”", false),
                HelpItem("Növényhatározás", "Kérdésekkel segít behatárolni, milyen növény lehet; ismeretlen növény vagy bogyó ehetőségéről sosem mond igent.", "„Milyen növény ez?”", false),
            ),
        ),
        HelpGroup(
            "Erdő és természet",
            listOf(
                HelpItem("Fák és erdők", "Elmondja a környék fáinak felismerési jegyeit — levél, kéreg, termés — és az erdőtípusokat.", "„Hogy ismerem fel a bükköt?”", false),
                HelpItem("Fahatározás", "Kérdésekkel segít behatárolni, milyen fa lehet; a válasza javaslat, nem bizonyosság.", "„Milyen fa ez?”", false),
                HelpItem("Erdei viselkedés", "Megmondja az erdei szabályokat: jelzett utak, tűz, kutya, vaddisznó, kullancs.", "„Mire figyeljek az erdőben?”", false),
                HelpItem("Gombaismeret", "Tanít a gombákról és a veszélyes fajokról, de ehetőségről sosem ad ítéletet — ahhoz mindig gombaszakértőhöz irányít.", "„Ehető ez a gomba?”", false),
            ),
        ),
        HelpGroup(
            "Élővilág",
            listOf(
                HelpItem("Állatok a tájon", "Elmondja a környék állatainak felismerési jegyeit és életmódját: őz, vaddisznó, róka, borz, nyúl, fácán.", "„Hogy ismerem fel a borzot?”", false),
                HelpItem("Madarak és énekük", "A gyakori madarakat a megjelenésük és főleg az énekük alapján mutatja be.", "„Milyen hangja van a széncinegének?”", false),
                HelpItem("Madárhang-tanulás", "Megtanítja, hogyan érdemes a madárhangokat figyelni és megkülönböztetni; a biztos határozáshoz a Merlin Bird ID alkalmazást ajánlja.", "„Melyik madár énekel ilyen szépen?”", false),
                HelpItem("Nyomok és jelek", "Segít olvasni a nyomokat: őznyom, vaddisznó-túrás, borzvár, tollak és köpetek.", "„Mi ez a túrás az erdőben?”", false),
                HelpItem("Találkozás vadállattal", "Megmondja, mi a teendő talált gidánál, fiókánál vagy sérült állatnál — és mikor kell vadmentőt hívni.", "„Találtam egy őzgidát, mit tegyek?”", false),
            ),
        ),
    )

    /** Hogyan kell beszélni hozzá (a képernyős súgó külön fejezete). */
    val howTo: List<HelpItem> = listOf(
        HelpItem("Koppintás a szemre", "Egy kérdés, egy válasz.", "Koppints a szemre, majd mondj valamit.", true),
        HelpItem("Hosszú nyomás", "Folyamatos beszélgetés, nem kell megnyomni a szemet minden válasz után.", "Tartsd lenyomva a szemet.", true),
        HelpItem("Ébresztő szó", "„Hé, Szem” — amíg az app nyitva van, figyel.", "„Hé, Szem!”", true),
        HelpItem("Kilépés", "„állj” vagy „elég” szó, vagy hosszú nyomás újra.", "„Elég.”", true),
        HelpItem("Kérdés utáni figyelés", "Ha a társ kérdez, magától figyel, nem kell megnyomni a szemet.", "", true),
    )

    /** Amit a társ nem tud (a képernyős súgó külön fejezete). */
    val cannotDo: List<String> = listOf(
        "Nem indít hívást magától, csak megnyitja a tárcsázót.",
        "Nem menti a naptáreseményt magától, megnyitja a szerkesztőt, te mented el.",
        "Nem küld üzenetet, csak elolvassa, ki írt, ha kérdezed.",
        "Nincs ismétlődő feladat (egyelőre).",
        "Offline csak az időt, a dátumot, az időzítőt, az ébresztőt, az emlékeztetőt, a feladatfelvételt és az appnyitást tudja; a szabad beszélgetéshez internet kell (vagy a letöltött helyi modell, gyengébb magyar tudással).",
    )

    /** A „Mit tudsz?” kérdésre kimondott rövid válasz (helyi, offline is működik). */
    val spokenAnswer: String =
        "Tudok időt és időjárást mondani, időzítőt és ébresztőt beállítani, appokat megnyitni és névjegyeket keresni, " +
            "naptárat nézni, feladatokat felvenni és emlékeztetni, jegyzeteket megjegyezni, háztartási hibáknál okot keresni és biztonságos kis munkákban segíteni, kerti kérdésekben — vetés, gondozás, problémák — is segíteni, és megmondani, ki írt neked. " +
            "Ha nincs internet, csak az időt, az időzítőt, az ébresztőt és az appnyitást tudom. " +
            "Részletesebben a Beállításokban, a Súgóban találod, példamondatokkal."
}
