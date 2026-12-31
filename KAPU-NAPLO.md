
## Szerep-jegyzet alapból ki – Kódellenőrzési kapu (codecheck.py)
- Dátum: 2026-12-14 16:32
- Verdikt: RENDBEN
- Ok elutasításnál: –
- Futtatta: Muse (szkript)
- Visszadobás sorszáma ezen a kapun: –

## Szerep-jegyzet alapból ki – Kimenő-ellenőrzés (outcheck.py)
- Dátum: 2026-12-14 16:32
- Verdikt: TISZTA
- Ok elutasításnál: –
- Futtatta: Muse (szkript)
- Visszadobás sorszáma ezen a kapun: –

## Szerep-jegyzet alapból ki – Őr (policy_guard.py + negatív teszt)
- Dátum: 2026-12-14 16:32
- Verdikt: RENDBEN
- Ok elutasításnál: –
- Futtatta: Muse (szkript)
- Visszadobás sorszáma ezen a kapun: –

## Kódellenőr URL-javítás (szabályváltoztatás jóváhagyva) – Kódellenőrzési kapu (codecheck.py, teljes projekt 50 Kotlin fájl)
- Dátum: 2026-12-14 16:51
- Verdikt: RENDBEN
- Ok elutasításnál: –
- Futtatta: Muse (szkript)
- Visszadobás sorszáma ezen a kapun: –

## Kódellenőr URL-javítás (szabályváltoztatás jóváhagyva) – Kimenő-ellenőrzés (outcheck.py)
- Dátum: 2026-12-14 16:51
- Verdikt: TISZTA
- Ok elutasításnál: –
- Futtatta: Muse (szkript)
- Visszadobás sorszáma ezen a kapun: –

## Kódellenőr URL-javítás (szabályváltoztatás jóváhagyva) – Őr jóváhagyási jelöléssel + negatív teszt (13 teszt)
- Dátum: 2026-12-14 16:51
- Verdikt: RENDBEN
- Ok elutasításnál: –
- Futtatta: Muse (szkript)
- Visszadobás sorszáma ezen a kapun: –

## Kódellenőr URL-javítás (szabályváltoztatás jóváhagyva) – Ügynökfájl-egyezés (test_agents_files.py)
- Dátum: 2026-12-14 16:51
- Verdikt: RENDBEN
- Ok elutasításnál: –
- Futtatta: Muse (szkript)
- Visszadobás sorszáma ezen a kapun: –

## Témafelismerő javítása (szakma, kert, erdő, élővilág) – Helyi építési kapu (Claude Opus specifikációja: közös TopicMatch segéd, rövidkulcs- és jelzőszabály, témaszó-kapuk, sorrend egy függvényben; bukás-előbb bizonyítás Python-szimulációval: a régi logika az A) lista mind a 28 mondatára tévesen dobozt töltött és a B) listából 2 mondatot rontott el, az új logika A) 28/28, B) 22/22, a meglévő felismerési tesztesetek tükre 76/76; tesztszám 252 -> 262, a mérvadó Kotlin-tesztfutás a CI)
- Dátum: 2026-12-28 14:57
- Verdikt: RENDBEN
- Ok elutasításnál: –
- Futtatta: Muse (szimuláció + kód)
- Visszadobás sorszáma ezen a kapun: –

## Témafelismerő javítása – korrekciós kör (Claude verdiktje az öt biztonsági próbára: szó belseji „gomba”-egyezés + csiperke/vargány/őzláb/tinóru tövek; „víz” és társai kétértelmű kulcsként csak javítási kontextussal, a „vizet” alak a kapu alatt marad; TaleWorld átkötése — mese és dal csak kérő alakra, szó elején; biztonsági sorrend: mese > gomba > sérült/talált állat > szakma > kert > erdő > élővilág; Python-tükör: próbák 5/5, Claude új mondatai 5/5, továbbra-is-működik 5/5, A) 28/28, B) 22/22, meglévő felismerési esetek tükre 76/76, TaleWorld mese/dal egység-esetek 16/16; tesztszám 262 -> 268, a mérvadó Kotlin-tesztfutás a CI)
- Dátum: 2026-12-28 15:29
- Verdikt: RENDBEN
- Ok elutasításnál: –
- Futtatta: Muse (szimuláció + kód)
- Visszadobás sorszáma ezen a kapun: –

## Témafelismerő javítása – korrekciós kör – Eltérés-jegyzet: a telefonos próba helye (Claude átnézési feltételének teljesítése: kiegészítő teszteset a gomba–fahatározó elsőbbségre — „Milyen fa ez, és ehető a gomba rajta?” → az erdő-modul gombaanyaga töltődik, Python-tükörrel ellenőrizve. Jegyzet: a telefonos próba ebben a körben az összevonás UTÁN következik, mert a PR-ellenőrzés nem épít APK-t — ez eltérés a 7. kapu előírt helyétől; Claude figyelmeztetése szerint ennek a PR-leírásban is szerepelnie kell majd)
- Dátum: 2026-12-28 15:34
- Verdikt: RENDBEN
- Ok elutasításnál: –
- Futtatta: Muse (szimuláció + kód)
- Visszadobás sorszáma ezen a kapun: –

## Témafelismerő javítása – PR #54 átnézési kör (Claude kódátnézési verdiktje a #54-re: MEGÁLLNI — a biztonsági témák felismerése a mainhez képest romlott; hat javítási pont: 1. „áram” szóeleji egyezés, kivétel csak áramlás/áramlat/áramvonal; 2. összetételek — csőrep-, vízcsap, vízóra, vízszerel- — és hasonult -val/-vel alakok: csappal, fallal, borzzal; 3. állatszavak bővítése a találkozás-kontextusban: sün, süni, sündisznó, denevér, kígyó, kutya, macska, mókus, galamb, bagoly, nyest; 4. az „oz” részletszó szigorítása — őz/borz/sün kontextusként csak rövidkulcs-egyezéssel, a „dolgozom” nem őz; 5. őzgida: szó belseji „gida” is találkozás, „Brigida” kivétellel; 6. mesénél a cím-töredékhez a „mese/mesét” főnév is elég, „mesélsz” vissza; bukás-előbb bizonyítás Python-tükörrel: a hat pont mind a 12 célmondata a javítás előtt bukott, a javítás után a teljes készlet zöld: hat pont 13/13 + mese-esetek 3/3, próbák 5/5, Claude korrekciós mondatai 5/5, továbbra-is-működik 5/5, A) 28/28, B) 22/22, meglévő felismerési esetek tükre 76/76, TaleWorld mese/dal egység-esetek 16/16; tesztszám 268 -> 271, a mérvadó Kotlin-tesztfutás a CI)
- Dátum: 2026-12-28 15:55
- Verdikt: RENDBEN
- Ok elutasításnál: –
- Futtatta: Muse (szimuláció + kód)
- Visszadobás sorszáma ezen a kapun: 1

## 0.3 terv B lépés: Parancsok (Claude Opus specifikációja, TERV-0.3 2. pont; két patch ugyanarra az ágra: 1. a tanító mondat — „Jegyezd meg…” — nem indít parancsot, dalt vagy tudásdobozt: FactRules.explicitNote őr a LocalCommandsban és a MainActivityben, asksTime javítás — „hány órakor” és „hány óra alatt/múlva” nem időkérdés —, „Mit tudsz” témával az agyhoz megy, segítség csak rövid mondatban súgó; 2. a „Mit jegyeztél meg rólam?” a jegyzetekből válaszol: RoleMapping.isRequest már nem indít rá feltérképezést, csak a „Térképezz fel” indítja, a beállítások szövege is ezt írja; a RoleMappingTest hangosKeresFelismerese tesztjének átírása — a „Mit jegyeztél meg rólam?” assertTrue -> assertFalse — Zsolt kifejezett jóváhagyásával, a patchen túl más teszt nem változott; tükörigazolás: az 1. patch készlete — 51 eset — a 2. patch diffjében nem érintett (FactRules/LocalCommands logika változatlan, a MainActivity-változás csak beállítás-szöveg), isRequest Python-tükör 7/7: a célmondat a régi logikával feltérképezést indított, az újjal az agyhoz megy; tesztszám 271 -> 274 az 1. patch-csel, a 2. patch a tesztszámot nem változtatja; a mérvadó Kotlin-tesztfutás a CI. Jegyzet: a telefonos próba nem ebben a körben jön, hanem az első telepítéskor, az 1–7. lépés után)
- Dátum: 2026-12-28 16:47
- Verdikt: RENDBEN
- Ok elutasításnál: –
- Futtatta: Muse (szimuláció + kód)
- Visszadobás sorszáma ezen a kapun: –

## 0.3 terv A lépés: Jegyzetek — ismétlés és ellentmondás (Claude Opus patch-e: a-pont-ismetles-ellentmondas.patch, SHA-256 2250271f…, a távoli main 56d97c7 kódjára, minden hunk igazítás nélkül alkalmazva; TERV-0.3 1. pont A része: ismétlés csak egész szavas egyezésnél, azonos tagadással — FactRules.containsNote mindkét irányban, a részszöveg-egyezés megszűnt —; ellentmondáshoz közös tárgy is kell — sameObject —: a szám- (mérték-szavas) és a tagadás-ellentmondás, valamint a kedvelés-antonimák (szeretem->utálom, szeretek->utálok is a listában) csak közös tárgynál jeleznek; ha két jegyzet csak a tagadásban tér el, az mindig ellentmondás; bukás-előbb bizonyítás Python-tükörrel: 14 eset — a régi logika mindegyikben hibázott (pl. „Nem szeretem a kávét” -> „Szeretem a kávét” régivel ismétlésként elveszett, újjal rákérdez; „Péter szereti a kávét” -> „nem szereti a halat” régivel téves ellentmondás, újjal mindkettő marad; „Naponta 16 órát dolgozom” -> „6 órát dolgozom” régivel a „16” részszövege miatt ismert, újjal új jegyzet), az új logika mindegyikben helyes; a meglévő FactRules-készlet tükre 40/40 változatlan, régi teszt nem változott és nem törlődött, a patch tisztán beszúrás a tesztfájlba: 4 új teszt; tesztszám 274 -> 278, a mérvadó Kotlin-tesztfutás a CI. Claude két ismert korlátja igazolva, javítás nélkül: a kedvenc szín váltását az új logika sem jelzi, mindkettő megmarad; a „Szeretem a régi autókat” -> „Nem szeretem a régi filmeket” párra a közös „régi” szó miatt fölöslegesen rákérdez, adat nem vész el. Jegyzet: a telefonos próba nem ebben a körben jön, hanem az első telepítéskor, az 1–7. lépés után)
- Dátum: 2026-12-28 17:24
- Verdikt: RENDBEN
- Ok elutasításnál: –
- Futtatta: Muse (szimuláció + kód)
- Visszadobás sorszáma ezen a kapun: –

## 0.3 terv C lépés: Felejtés + kedvenc (az új munkarend szerint a kódot ÉpítÉsz írta Claude leírása — a két C-patch — alapján; FactRules.pickFor kiválasztás: pontos szöveg, kifejezés azonos tagadással, szóeleji egyezés; >3 találatnál vagy túl általános kérésnél visszakérdezés és semmi nem törlődik — jegyzetnél, epizódnál, feladatnál egyformán; eseménynapló csak valódi készre jelölés/törlés után; a complete_task leírásából a „sorszám” kikerült; beállításokban a jegyzet csak második koppintásra törlődik; kedvenc-szabály: ugyanannak ugyanaz a kedvence más értékkel ellentmondás, a bővítés és más ember/más kedvenc nem; bukás-előbb Python-tükör csak az új viselkedésre: 40/40, a régi logika a kulcsesetekben hibázik; tesztszám 278 -> 284, a mérvadó Kotlin-tesztfutás a CI)
- Dátum: 2026-12-28 18:09
- Verdikt: RENDBEN
- Futtatta: Muse (szimuláció + kód)

## 0.3 terv D lépés: Mentési biztosíték (a kódot ÉpítÉsz írta Claude leírása alapján; Tools.startTurn nullázza a mentésszámlálót, az execute számolja a sikeres remember_fact/add_task/add_event hívásokat; ensureNoted: ha a kimondott „jegyezd meg” kérésre nem mentődött semmi, a társ maga ment a meglévő úton, és a ReplyText.notedReply négy sora közül csak a valós kimenetel hangzik el; Memory.addWithCheck: a függőben lévő jegyzet norm-azonos ismétlése függőben marad, semmi nem íródik (FactRules.isPendingDuplicate); „mindet” a visszakérdezés után: forget_fact all paraméter és a tiszta ForgetAllGate — csak korábbi, legfeljebb két körrel ezelőtti „több is illik” elutasításra, az eredetileg elutasított kulcsszóval; tesztszám 284 -> 295, a mérvadó Kotlin-tesztfutás a CI. Jegyzet: a telefonos próba a C+D összevonása után, a telepítéskor jön — repülő módban „Jegyezd meg, hogy szeretem a dödöllét”, ellenőrzés a Beállításokban; internettel ellentmondó jegyzet; „Felejtsd el” soktalálatos szóval, majd „mindet”)
- Dátum: 2026-12-28 18:09
- Verdikt: RENDBEN
- Futtatta: Muse (szimuláció + kód)

## 0.3 terv C+D lépés: javítókör a PR #57 Claude-átnézésére (Claude verdiktje a #57 első változatára: JAVÍTANDÓ, négy pont: 1. a biztosíték mentése nem-gazda beszélőnél „<név> mondta: ” előtagot kap — FactRules.notedFactText döntés, Tools.ensureNoted használja —, különben a más jegyzete a gazdáé lenne; 2. a „mindet” kapu szigorítva: FactRules.samePickTopicStrict — minden használható szónak egyeznie kell, legfeljebb ragban térhet el (TopicMatch.matchesWordFamily): a visszautasított „kávé” után a „kávét” nyit, a „kávéfőző” és a „reggeli kávé” nem; 3. zárt kapunál az all=1 nem zsákutca: a szokásos forgetText út fut — 3 találatig töröl, felette visszakérdez és feljegyzi az elutasítást; 4. az add_task csak „Felvettem” kezdetű eredménynél számít mentésnek — FactRules.countsAsSave döntés —, a „feladatkövetés ki van kapcsolva” és a „határidőt nem tudtam értelmezni” kudarc nem „Hiba”-kezdetű, mégis az; továbbá Claude nem-akadály kérései: versionName 0.2 -> 0.3 (versionCode marad 2), és ha csak beszélgetés-emlékből van sok találat, a válasz végén utalás a Beállítások Korábbi beszélgetések listájára; bukás-előbb Python-tükör csak az új viselkedésre: a régi logika a kapu-esetekben és a számlálásban kimutathatóan hibázott, az új minden esetben helyes; 4 új teszt, tesztszám 295 -> 299, régi teszt nem változott, a mérvadó Kotlin-tesztfutás a CI)
- Dátum: 2026-12-28 18:53
- Verdikt: JAVÍTVA — Claude különbözet-átnézésére vár
- Futtatta: Muse (szimuláció + kód)

## Gépelős mező a főképernyőn (Zsolt kérése; a főképernyő alján szövegbeviteli mező „Írj neki…” helyőrzővel és „Küldés” gombbal — a billentyűzet küldés gombja is beküld —, küldés után a mező ürül; a begépelt mondat pontosan ugyanabba a feldolgozó függvénybe fut be, mint a felismert beszéd: a turn() feldolgozó része processHeard néven közös belépési pont lett, a hangos kör és az új submitTyped is azt hívja, kör-zárral (turnMutex), hogy a két út sosem fusson egyszerre; az ébresztőszó-kezelés csak a hangnál él, a gépelés maga a szándék; üres vagy csak szóközből álló bevitel sosem indul el — TypedInput.clean tiszta őr, 4 új teszt; az éjszakai csendszabály változatlan, mert a válasz ugyanazon a speakReply úton jelenik meg; a MainActivity adjustResize beállítást kapott, hogy a billentyűzet ne takarja a mezőt; tesztszám 299 -> 303, régi teszt nem változott, a mérvadó Kotlin-tesztfutás a CI. Jegyzet: a telefonos próba a következő telepítéskor jön)
- Dátum: 2026-12-29
- Verdikt: Claude átnézésére vár
- Futtatta: ÉpítÉsz (kód + tükör-szimuláció)

## Gépelős mező: javítókör a PR #58 Claude-átnézésére (Claude verdiktje az első változatra: JAVÍTANDÓ, négy pont: 1. billentyűzet-takarás: az alsó oszlop .imePadding()-et is kapott a navigationBarsPadding mellé — targetSdk 35 mellett az adjustResize önmagában nem húzza fel a tartalmat; 2. önmeghallás-védelem: a SpeechInput követi az aktív felismerőt, az új interruptListening() csak a függő hallgatást szakítja meg gépelt beküldéskor — a ciklus és a futó hangos válasz nem áll le —, a megszakított hallgatás új TurnResult.INTERRUPTED eredménnyel tér vissza: nem csend, nem hiba, a számlálók nem mozdulnak, naplóba sem kerül; amíg gépelt kör fut, a turn() nem indít új hallgatást (a typedJob befejezésére vár); 3. typedJob: a gépelt kör külön job-ban fut, a „foglalt” állapot mindenhol a hangos kör, a gépelt kör és a reakció együttese (TurnBusy tiszta döntés, 5 új teszt) — arcos köszönés, emlékeztető és kérdés utáni hallgatásnyitás gépelt kör alatt nem indul; háttérbe lépés, koppintás és hosszú nyomás a gépelt kört is megszakítja; a gépelt „állj” azonnal, a turnMutex-en kívül, stopTalk-kal hat, nem áll sorba gépelt dal mögé; 4. hibakezelés: a submitTyped a hangos útéval azonos try/catch védelmet kapott, a CancellationException továbbdobásával — hiba esetén „Hopp, valami elromlott” hangzik el összeomlás helyett; tesztszám 303 -> 308, régi teszt nem változott, a mérvadó Kotlin-tesztfutás a CI)
- Dátum: 2026-12-29
- Verdikt: JAVÍTVA — Claude különbözet-átnézésére vár
- Futtatta: ÉpítÉsz (kód + tükör-szimuláció)

## Gépelős mező: második javítókör a PR #58 Claude különbözet-átnézésére (Claude verdiktje a javított változatra: JAVÍTANDÓ — egy blokkoló és két kisebb pont: 1. BLOKKOLÓ: a megszakítás maga zárja le a hallgatást — az interruptListening eddig csak rec.cancel()-t hívott és a felismerő visszahívására várt, de az Android a cancel() után a munkamenetet sokszor onError/onResults nélkül egyszerűen eldobja, így a listenOnce függve maradhatott volna: a hangos ciklus megáll, a job aktívnak látszik, és a média-némítás sem oldódik fel, mert a listenOnce finally ága nem fut le; most a SpeechInput a függő hallgatás lezáróját tartja (pendingFinish), és a megszakítás közvetlenül finish(null)-t hív az interrupted jelző mellett — a lezárás egyszeri: új tiszta OnceGate döntés (4 új teszt), a késői visszahívás nem zár le kétszer és nem ír felül lezárt eredményt, a finally-ágak (némítás feloldása, activeRec nullázása) minden úton lefutnak; 2. csendóra-nullázás: az INTERRUPTED eredmény után és a gépelt kör lezárulásakor is silentSince = 0L és warned = false — a gépelt kör végét a ciklus a typedDoneAt időbélyegből látja, akár a turn() várta meg, akár két forduló között zárult —, gépelés közben így nem ketyeg a „hosszú csend” számláló; 3. foglalt felismerő: a listenWithRetry az 500 ms-os várakozás után újra ellenőrzi, nem indult-e közben gépelt kör — ha igen, hallgatás nem indul, a kör megszakításként zárul (új markInterrupted jelzés, a wasInterrupted úton); a speakInterruptible „füle” Claude elfogadásával változatlan maradt; tesztszám 308 -> 312, régi teszt nem változott, a mérvadó Kotlin-tesztfutás a CI)
- Dátum: 2026-12-29
- Verdikt: Claude különbözet-átnézésére vár
- Futtatta: ÉpítÉsz (kód + tükör-szimuláció)

## Repülő módú hallás javítása (telefonos próbán derült ki: repülő módban a társ némán nem reagált a beszédre — a rendszer-felismerő offline-beállítás nélkül internetre támaszkodott, hálózati hibával elhalt, a mondat el sem jutott a feldolgozásig; az offline agy-út és a mentési biztosíték rendben volt, a gépelt út offline működött. 1. Offline felismerés, ahol a készülék tudja: a felismerő-létrehozás közös pontján — így a speakInterruptible „füle” is ugyanígy választ — új tiszta RecognizerChoice döntés (API-szint, on-device elérhetőség, hálózat): online változatlanul a normál felismerő jelző nélkül; offline a készüléken belüli felismerő (createOnDeviceSpeechRecognizer, létrehozási hibánál visszaesés a normálra), ha nincs, a normál felismerő EXTRA_PREFER_OFFLINE jelzővel; a hálózat-ellenőrzés a HybridBrain hasNet mintájára a SpeechInputban. 2. Ha a hallás offline nem megy, a társ szól: hálózati hibával zárult hallgatásnál hálózat nélkül egyszer kimondja és mutatja: „Most nincs internet, így nem hallak. Írj nekem a mezőbe, azt elolvasom.” — új tiszta OfflineNoticeGate kapu dönti el (egyszeri jelzés; sikeres hallás vagy a hálózat visszatérése újraélesíti, a turn() minden körben jelzi a hálózat állapotát); a bekötés a turn() meglévő hibaágában, a „hallgatás hiba” DiagLog-bejegyzés változatlanul megmarad; 13 új teszt (RecognizerChoiceTest 6, OfflineNoticeGateTest 7), tesztszám 312 -> 325, régi teszt nem változott, a mérvadó Kotlin-tesztfutás a CI. Jegyzet: hogy az S25 valóban tud-e magyarul készüléken belül felismerni, csak eszközön derül ki — ha nem, a jelzés-szöveg az igaz út)
- Dátum: 2026-12-29
- Verdikt: Claude átnézésére vár
- Futtatta: ÉpítÉsz (kód + tükör-szimuláció)

## Repülő módú hallás: javítókör a PR #59 Claude-átnézésére (Claude verdiktje az első változatra: JAVÍTANDÓ, két pont: 1. nyelvi hiba kezelése és szélesebb jelzés: az isOnDeviceRecognitionAvailable csak a felismerő meglétét jelzi, a magyar nyelvi támogatást nem — ha az on-device felismerő nem tud magyarul, 12-es (ERROR_LANGUAGE_NOT_SUPPORTED) vagy 13-as (ERROR_LANGUAGE_UNAVAILABLE) hiba jön, amire a jelzés nem szólt, a társ megint néma maradhatott volna. Most: új tiszta RecognitionError osztályozás (isLanguageError, isNotifiable); nyelvi hibánál a hallgatás egyszer visszaesik a normál felismerőre EXTRA_PREFER_OFFLINE jelzővel — RecognizerChoice.fallbackAfter tiszta döntés, a visszaesés eredménye már NORMAL, így szerkezetileg is csak egyszer történhet meg; a listenRaw két próbálkozásra bontva (listenAttempt), szándékos megszakításnál nincs visszaesés; a jelzés kapuja hibakódot kap (OfflineNoticeGate.shouldAnnounceForError, a régi boolean belépési pont változatlan viselkedéssel rávezet), és hálózat nélkül minden valódi felismerési hibára szól — kivétel a csend (NO_MATCH, SPEECH_TIMEOUT), a foglalt felismerő, az engedélyhiány és a megszakítás (kód nélküli eset); a SpeechInput.lastWasNetworkError ezzel feleslegessé vált, törölve. 2. Éjszakai csend a jelzésre is: 23:00–05:00 között a jelzés csak szövegként jelenik meg, hang nélkül, 4 másodpercig olvashatóan az üzenetsávban (announceOfflineNotice, a speakReply éjszakai ágának mintájára); nappal a kimondott + kiírt forma marad; az éjszakai döntés a meglévő isNight() — amely mostantól a meglévő tiszta MicroBehavior.isNight ablakfüggvényre épül, viselkedése változatlan, második óra nincs —, az ablak határaira új határtesztek. 21 új teszt (RecognitionErrorTest 6, OfflineNoticeGateTest +8, RecognizerChoiceTest +5, MicroBehaviorTest +2), tesztszám 325 -> 346, régi teszt nem változott, a mérvadó Kotlin-tesztfutás a CI. Jegyzet: hogy az S25 on-device felismerője tud-e magyarul, továbbra is csak eszközön derül ki — ha nem tud, most a visszaesés, majd annak hibájánál a jelzés az igaz út)
- Dátum: 2026-12-29
- Verdikt: JAVÍTVA — Claude különbözet-átnézésére vár
- Futtatta: ÉpítÉsz (kód + tükör-szimuláció)

## Főképernyő elrendezés-javítás (a #114 telefonos próbáján Zsolt képernyőképein talált hiba: nyitott billentyűzettel a gépelős beviteli sor a képernyő közepére, az arcra csúszott, a „Küldés” gomb félig a jobb szemre lógott; fent a fejléc („Most: Gazda · koppints a váltáshoz”), a súgószöveg („folyamatos beszélgetés · kilépés: hosszú nyomás vagy „elég””) és az állapotüzenet („● hallgatlak…”) ugyanabban a felső sávban egymásra íródott. A javítás csak elrendezés/kompozíció a főképernyő composable-ben: az abszolút pozíciós Box-rend helyett függőleges Column-rend — fejlécsáv, súlyozott arcterület, alsó oszlop; a navigationBarsPadding + imePadding a gyökéroszlopra került (a #58 óta az alsó oszlopon volt), így billentyűzetnél az arc területe adja a helyet: mindkét arcvászon a saját méretéből arányosan rajzol, ezért az arc egészben, arányosan kisebb lesz, és a beviteli sor a billentyűzet fölött, a saját helyén marad; a beszélő-sor és a „beállítások” egy sorba, az állapotjelzés alája, külön sorba került, szöveges elemek abszolút pozícióval már nem fedik egymást; a háttér az aktív arc vásznának színe. (Korrekció a javítókörben, Claude átnézése után: a zárt billentyűzetes nézet ezzel együtt sem maradt változatlan — az oszloprendben a fejléc és az alsó oszlop zárt billentyűzetnél is helyet vett el az arctól, az arc nagyjából harmadával kisebb lett és ugrált; ezt a következő bejegyzés javítóköre rendezte.) A viselkedés — hallgatás, gépelés, kimondás, körlogika — nem változott; új teszt nem készült, mert nincs kiemelt tiszta döntés, a tesztszám marad 346, régi teszt nem változott, a mérvadó Kotlin-tesztfutás a CI. Eszközös ellenőrzés a következő telepítéskor: billentyűzet nyitva a mező közvetlenül a billentyűzet fölött, az arc kisebb, de egész, a Küldés gomb nem lóg az arcra; fent a szövegek külön sorokban, átfedés nélkül; billentyűzet zárva a nézet a régi)
- Dátum: 2026-12-29
- Verdikt: Claude átnézése: függőben
- Futtatta: ÉpítÉsz (kód)

## Főképernyő elrendezés: javítókör a PR #60 Claude-átnézésére (Claude verdiktje az első változatra: JAVÍTANDÓ, három kódpont és egy napló-pont: 1. zárt billentyűzetnél az arc kisebb lett (nagyjából harmadával) és ugrált, mert a vászon a kapott magassághoz arányosult, a fejléc és az alsó oszlop akkor is elvett belőle — most az elrendezés kétállapotú, a billentyűzet állapotát az IME láthatósága adja (WindowInsets.isImeVisible): zárt billentyűzetnél az arc tölti ki a teljes képernyőt, mint a #60 előtt, a fejléc és az alsó oszlop rajta ül, átfedve; csak nyitott billentyűzetnél él az oszloprend, ahol az arc a fejléc és a beviteli sor közé szorul, és akkor arányosan kisebb; 2. hosszú válasz (mese) bekapcsolt szöveges kijelzésnél kiszoríthatta az arcot és a beviteli sort — a diagnosztika/állapotszöveg területe felső korlátot kapott (heightIn(max = 160.dp)) görgetéssel, a beviteli sor mindig látszik; 3. a fejléc üres közepe is beszélőt váltott, mert a weight(1f).clickable az egész sort kattinthatóvá tette — a clickable most csak a beszélő szövegén van, a maradék helyet kattinthatóság nélküli Spacer(weight(1f)) tölti ki; a fejlécszövegek (beszélő-sor, állapotjelzés, súgó) mindkét állapotban külön sorokban maradnak, átfedés nélkül. Az alsó oszlop movableContentOf-fal költözik át a két állapot között, így a beviteli mező fókusza és a begépelt szöveg a váltáskor megmarad. 4. KORREKCIÓ: az előző bejegyzés „a zárt billentyűzetes nézet változatlan” állítása pontatlan volt — a bejegyzés a valóságra javítva, a korrekciót ez a bejegyzés rögzíti. A javítás csak elrendezés/kompozíció: a viselkedés — hallgatás, gépelés, kimondás, körlogika, a beszélőváltás koppintása, a „beállítások” elérése — nem változott; új teszt nem készült, mert nincs kiemelt tiszta döntés, a tesztszám marad 346, régi teszt nem változott, a mérvadó Kotlin-tesztfutás a CI. Eszközös ellenőrzés a következő telepítéskor, képernyőképpel nyitott és zárt billentyűzettel is: zártan az arc teljes képernyős, mint régen; nyitva a mező közvetlenül a billentyűzet fölött, az arc kisebb, de egész, a Küldés gomb nem lóg az arcra; a szövegek sehol nem íródnak egymásra)
- Dátum: 2026-12-29
- Verdikt: Claude átnézése: függőben
- Futtatta: ÉpítÉsz (kód)

## Főképernyő elrendezés: második javítókör a PR #60 Claude különbözet-átnézésére (Claude verdiktje a javított változatra: JAVÍTANDÓ — egy pont: a movableContentOf nem volt remember-ben (val bottomBlock = movableContentOf { ... }), így minden újrarajzolás — tekintet- vagy hangulatváltozás is kiváltja — új tartalomként építette újra az alsó blokkot, és a beviteli mező gépelés közben várhatóan elvesztette a fókuszt, a billentyűzet becsukódott. Most Claude előírása szerint: val bottomBlock = remember { movableContentOf { ... } } — a blokk tartalma változatlan, a benne olvasott állapot-delegáltak (ui, reason, timing, voiceNote, typedText) remember mellett is frissülnek. Semmi más nem változott: a kétállapotú elrendezés, a diagnosztika 160 dp-os felső korlátja görgetéssel, a fejléc-kattintás rendje és minden viselkedés marad; új teszt nem készült, a tesztszám marad 346, régi teszt nem változott, a mérvadó Kotlin-tesztfutás a CI. Claude kérésére ebbe a körbe külön sorban bekerül a #59 nyitva maradt pontja is:)
a #59 jelzése a #114 próbáján nem jelent meg, tudottan nyitva
- Dátum: 2026-12-29
- Verdikt: Claude átnézése: függőben
- Futtatta: ÉpítÉsz (kód)

## Főképernyő elrendezés: egy szerkezet, állapotváltás nélkül (a #115 telefonos próbája megbukott: Zsolt a mezőre koppintva nem tudott írni, mert a billentyűzet azonnal becsukódott és visszaugrált — a #114-en a billentyűzet nyitva maradt, ez a #60 kétállapotú elrendezésének regressziója: az IME megjelenésekor a szerkezet ágat váltott, az alsó blokk movableContentOf-fal átköltözött másik szülő alá, a váltás elvette a beviteli mező fókuszát, a billentyűzet becsukódott, a szerkezet visszaugrott, és ez ismétlődött; a remember-burkolás a tartalmat megőrizte, a szülőváltás fókuszvesztését nem. A javítás Zsolt jóváhagyásával: egyetlen szerkezet, állapotváltás nélkül — nincs feltételes elrendezési ág az IME láthatóságára, nincs movableContentOf és nincs átköltöztetés; a gyökérkonténer (Box) navigationBarsPadding + imePadding réteget kap, így a billentyűzet nyitásakor a tartalomterület pusztán méret/padding változással szűkül a látható sávra. Az arcvászon a konténer teljes, padding utáni területét tölti ki, és a saját méretéből arányosan rajzol: zárt billentyűzetnél teljes képernyős, nyitottnál a látható sávban kisebb, de egész és középen. A fejléc a konténer tetején ül (beszélő-sor a „beállítások” felirattal egy sorban, állapotjelzés alatta külön sorban), a clickable csak a beszélő szövegén marad — a #60 nyeresége megmarad. Az alsó blokk a konténer alján áll, nyitott billentyűzetnél közvetlenül a billentyűzet fölött; a diagnosztika korlátja marad: heightIn(max = 160.dp) görgetéssel, a beviteli sor mindig látszik. A beviteli mező fókuszát és a begépelt szöveget maga a szerkezet garantálja: semmi nem kap új szülőt a billentyűzet nyitásakor/zárásakor, csak átméretezés történik. A javítás csak elrendezés/kompozíció a MainActivity főképernyőjében: minden más viselkedés — hallgatás, gépelés feldolgozása, kimondás, körlogika, koppintás/hosszú nyomás — változatlan; új teszt nem készült, mert nincs kiemelt tiszta döntés, a tesztszám marad 346, régi teszt nem változott, a mérvadó Kotlin-tesztfutás a CI. Eszközös ellenőrzés a következő telepítéskor: képernyőkép zárt és nyitott billentyűzettel; 10–15 mp lassú gépelés — a billentyűzet nyitva marad, a szöveg megmarad; küldés után válasz érkezik)
- Dátum: 2026-12-29
- Verdikt: Claude átnézése: függőben
- Futtatta: ÉpítÉsz (kód)

## Gemini Live PR A: tiszta döntési réteg (a specifikáció 7. szakaszának függvényei és tesztjei az új live/ mappában — LiveGate, LiveStop, LivePrompt, LiveProtocol, LiveTurns, LiveEndRules, LiveFallback, LiveCooldown, LiveIdle, LiveMic —, a Personality.promptFor rules paramétere a specifikáció 2. szakaszából szó szerint vett LIVE_RULES szöveggel (az alapértelmezett kimenet betűre a mostani prompt), a noteUserTurn kiemelése a processHeard elejéről, és a TurnBusy.isBusy liveActive paramétere minden hívó frissítésével; az app viselkedése nem változik, a bekötés a PR B dolga; 54 új teszt 11 új fájlban, tesztszám 346 -> 400, régi teszt nem változott, a mérvadó Kotlin-tesztfutás a CI; a Python-tükrök 133/133 esettel zöldek)
- Dátum: 2026-12-30
- Verdikt: Claude átnézésére vár
- Futtatta: ÉpítÉsz (kód + tükör-szimuláció)

## Gemini Live PR A javítókör: Claude átnézése (JAVÍTANDÓ) alapján két hiba javítva — az 1011 már csak keretre utaló záróok-szöveggel vagy 429-es kóddal QUOTA (szöveg nélkül SERVER), a LiveTurns félbeszakításnál nem veszti el az új kérdést egyik átirat-sorrendben sem (külön gyűjtött késői szöveg + elnyelt régi körzárás), és a parse kihagyja a thought jelölésű részeket; 5 új teszt, tesztszám 400 -> 405, a korábbi tesztek közül csak az engedélyezett classify-sor módosult; a Python-tükrök 154/154 esettel zöldek, a régi LiveTurns-logika bukása mindkét esetre bizonyítva
- Dátum: 2026-12-30
- Verdikt: Claude különbözet-átnézésére vár
- Futtatta: ÉpítÉsz (kód + tükör-szimuláció)

## 0.3 terv, 4. lépés (Beszélő és hangulat) megépítve Claude leírása szerint: beszélő szerinti jegyzetek (az élő „Anna mondta” felülírási hiba javítva mindkét irányban), tagmondatos hangulat csak a gazdáról, induláskor a lista gazdája, váltáskor új beszélgetés zárt „mindet” kapuval, szigorú váltóalakok („telefonon” nem vált), 10 perc csend után vissza a gazdára; 40 új teszt, tesztszám 405 -> 445, régi teszt változatlan; Python-tükör (sim_4_lepes.py) 47/47, a régi logika bukása minden kulcsesetre bizonyítva
- Dátum: 2026-12-30
- Verdikt: Claude átnézésére vár
- Futtatta: ÉpítÉsz (kód + tükör-szimuláció)

## 0.3 terv, 4. lépés javítókör: Claude átnézése (JAVÍTANDÓ) alapján három pont javítva — (1) a hangulat „fáj” ága a tagadást a visszatérés előtt nézi („Nem fáj a fejem.” és „Már nem fáj a fejem.” már nem beteg) és az „az” névelős alak is számít („Fáj az orrom.” beteg); mindhárom mondatra külön teszt. (2) A brain.reply az előzmény másolatát kapja (history.toList()), így beszélőváltó koppintás nem ürítheti ki az agy háttérszála alatt. (3) Ajánlott pont: az előzmény-írás kapuja a beszélő neve helyett a kör elején rögzített beszélgetés-generációt nézi (HistoryGate tiszta döntés, külön teszttel) — oda-vissza koppintásnál a régi kör nem kerül az új beszélgetésbe. 6 új teszt, tesztszám 445 -> 451, régi teszt nem változott; Python-tükör (sim_4_lepes.py) 53/53, az 1. kör logikájának bukása mindhárom új mondatra bizonyítva
- Dátum: 2026-12-30
- Verdikt: Claude különbözet-átnézésére vár
- Futtatta: ÉpítÉsz (kód + tükör-szimuláció)

## Gemini Live PR B (bekötés) megépítve a specifikáció 9. szakasza szerint: új LiveSession (WebSocket okhttp-val, kulcs a fejlécben; mikrofon, lejátszás, hangfókusz, 6 mp-es setup-időtúllépés), az Élő gomb a fejlécben (csak feliratot és színt vált) és a Hang szakasz új beállításai (liveMode alapból KI, liveModel szerkeszthető, liveVoice a nyolc hanggal — a váltás a következő munkamenettől él —, liveInterruptible); visszaesés a láncra a függő mondattal, hálózat nélkül helyi agy és gépelős mező, éjszakai átadás (a futó mondat legfeljebb 30 mp-ig fejeződhet be); körönkénti tokenmérés a naplóba, beszélgetés-szöveg és kulcs nélkül. A kötelező feltételek: korlátozott tömörítés (triggerTokens 10 000 / targetTokens 6 000, a LiveProtocol setupjában), a beszélő és a conversationGen rögzítése a kör elején (a noteUserTurn/addToHistory ezeket kapja), a 10 perces beszélő-visszaállás futó Live-nál kilép. 29 új teszt 7 új fájlban, tesztszám 451 -> 480, régi teszt nem változott; Python-tükör (~/workspace/szemes-tars-live/sim_live_pr_b.py) 33/33, a naiv változatok bukása minden szakasznál bizonyítva; a mérvadó Kotlin-tesztfutás a CI
- Dátum: 2026-12-31
- Verdikt: Claude átnézésére vár
- Futtatta: ÉpítÉsz (kód + tükör-szimuláció)

## Gemini Live PR B javítókör: a PR #64 CI „checks” jobja két Android Lint MissingPermission hibával bukott a LiveSession mikrofonútján (az AudioRecord létrehozása és a startRecording hívás); javítás: kifejezett RECORD_AUDIO-ellenőrzés a hívási ponton — a kapu (LiveGate) döntése szerint a munkamenet amúgy is csak megadott engedéllyel indul, engedély hiányában a lezárás változatlanul LiveEnd.SERVER — és külön SecurityException-ág a meglévő általános kivételág előtt. Viselkedésváltozás nincs, a NEED_MIC engedélykérő út érintetlen; a javítás tisztán hívási pont körüli őr, döntési logika nem változott, ezért új teszt nem készült. Tesztszám változatlanul 480, régi teszt nem változott; a mérvadó ellenőrzés a CI újrafutása
- Dátum: 2026-12-31
- Verdikt: Claude átnézésére vár
- Futtatta: ÉpítÉsz (kód)

## Gemini Live PR B javítókör (2.): Claude átnézése (JAVÍTANDÓ az 5faf9940 fejre) alapján tíz pont javítva — (1) a szerver bináris keretei: a SocketListener közös handleMessage feldolgozóját az onMessage ByteString ága is hívja (bytes.utf8()), különben minden válasz elveszett és minden indítás setup-időtúllépés lett volna; (2) a targetTokens a LiveProtocol setupjában a slidingWindow objektumba került — a LiveProtocolCompressionTest a rossz helyet rögzítette, Claude kifejezett utasítására ez az egyetlen régi teszt módosult ebben a körben; (3) magozás csak nem üres előzménynél (LiveConfig.seedsHistory kétparaméteres alakja; a startLive az utolsó tíz kör meglétét adja át) — üres előzménynél a szerver a sosem érkező lezárt clientContentre várt volna; (4) új LivePlayCounter tiszta számláló: csak a track.write visszatérési értéke növel, ürítéskor a fejpozícióra áll, az írás/ürítés/olvasás a LiveSessionben közös zár (playLock) alatt fut — a beragadó beszédállapot javítása; (5) a goAway és a turnComplete csak jelez, a zárás az őr LiveGoAway.shouldClose döntése (válasz kész és a hangja is lement) — az utolsó válasz nem vágódik le; (6) a liveListener minden hívása Dispatchers.Main.immediate-en fut a ViewModelben (a visszahívások okhttp- és IO-szálról módosították a historyt, a mappingTurnsöt és a jobokat), a főszálról hívott exitLive() szinkron marad; (7) az addToHistory az üres felet kihagyja (HistoryGate.halvesToAdd); (8) a „nincs internet” jelzés új UiState.notice mezővel a fejléc mindig látható állapotsorába került (az offline jelzés éjszakai ága és a Live TYPED_ONLY ága is tölti) — a felirat önmagában a #59-es hibát ismételte volna; (9) a sugogep/linux/windows-panel.sh futtatási joga: a helyi fájl és a git-index változatlanul 100755, a távoli ágon az első snapshot-feltöltés tette 100644-re; a connector snapshot-push útmutatója szerint a snapshot-commit fájlmódot nem hordoz, és a connector fájlíró eszközei módot nem tudnak állítani, így a mód a távoli ágon ezzel az eszközzel nem állítható vissza — a különbözet a PR-ban továbbra is szerepel, eltüntetni csak nem-snapshot úton lehetne; a helyi fájl módjához nem nyúltunk; (10) ajánlott pont: a 150 mp-es tétlenség beszéd közben nem jár le (LiveIdle.shouldStop beszédparaméteres alakja). 22 új teszt 5 új fájlban, tesztszám 480 -> 502; a lánc (processHeard) viselkedése nem változott. Python-tükrök frissítve és bukás-előbb bizonyítással futtatva: sim_live_protocol.py 33/33 (a tömörítés új szerkezete; a naiv felülre tett targetTokens bukik), sim_live_pr_b.py 60/60 (a 3., 4., 5., 7. és 10. pont új szakaszai, mindenhol a naiv változat bukása bizonyítva); a többi sim_live_* tükör változatlanul zöld, összesen 218 eset; a mérvadó Kotlin-tesztfutás a CI
- Dátum: 2026-12-31
- Verdikt: Claude átnézésére vár
- Futtatta: ÉpítÉsz (kód + tükör-szimuláció)

## Gemini Live PR B javítókör (3.): a PR #64 CI „checks” futása a :app:compileReleaseKotlin lépésben bukott — LiveSession.kt: „Unresolved reference 'ByteString'”, az onMessage „overrides nothing” és „Unresolved reference 'utf8'”. Az ok: a LiveSession az okhttp3.ByteString osztályt importálta, amely az okhttp 4.12.0-ban nem létezik; a WebSocketListener.onMessage paramétere okio.ByteString. Javítás: az import okio.ByteStringre cserélve (egy sor); a bytes.utf8() az okio.ByteString tagja, az onMessage így valóban felülír. Más változtatás nem történt, tesztszám változatlanul 502; helyi fordítás ezen a gépen nem futtatható (a Gradle-daemon környezeti korlát miatt nem indul), a mérvadó ellenőrzés a CI újrafutása
- Dátum: 2026-12-31
- Verdikt: Claude átnézésére vár
- Futtatta: ÉpítÉsz (kód)

## Gemini Live PR B javítókör (4.): Claude második átnézése (JAVÍTANDÓ a c4d5776a fejre) alapján két blokkoló és egy kisebb pont javítva — (1) a lejátszási számláló bájtot számolt képkocka helyett: a track.write(ByteArray, …) a beírt bájtok számát adja vissza, a LivePlayCounter viszont képkockát várt; 16 bites monó hangnál ez kétszeres érték, az első válasz után a társ végig „beszélt" volna (az arc SPEAKING marad, kikapcsolt félbeszakításnál a mikrofon végig csendet küld, a goAway nem zár, a 150 mp-es leállás sem fut le, a mikrofon nyitva marad). Javítás: a bájt–képkocka átváltás a tiszta osztályban (LivePlayCounter.onWriteBytes, framesForBytes; egy képkocka 2 bájt), a LiveSession ezt hívja; teszt Claude esetével: 640 beírt bájt 320-as fejpozíciónál már nem beszéd. (2) A zár alatt várakozó blokkoló írás megakasztotta a mikrofont: lejátszás közben a puffer többnyire tele van, a blokkoló write hosszan fogta a playLockot, amelyre a mikrofonhurok 20 ms-onként és a félbeszakítás ürítése is várt — a közbeszólás eleje elveszhetett. Javítás: WRITE_NON_BLOCKING írás rövid zár alatt, a könyveléssel együtt; ha 0 bájt fért be, zár nélkül 10 ms várakozás és újrapróbálás. Minden hangdarab ürítési sorszámot kap a sorba kerüléskor (PlayChunk); ürítéskor a sorszám nő (LivePlayCounter.onFlush), az író a régi sorszámú darab maradékát eldobja. (Kisebb pont) A „nincs internet" jelzés időzítése: függő mondatnál a processHeard állapotírásai a közben kitett jelzést azonnal felülírták — a TYPED_ONLY ágban a jelzés most a válasz után kerül ki (LiveFallback.noticeAfterAnswer tiszta döntés; a launchLiveReplay visszaadja a jobot, a jelzés annak lezárulta után, csak változatlan állapotnál íródik). Zsolt döntése (2026-12-31): az announceOfflineNotice a sima láncban is marad — ez felülírja a korábbi, #59-hez kötött „nem javítjuk" állást. A lánc (processHeard) viselkedése a jelzés időzítésén túl nem változott. 10 új teszt 2 új fájlban (LivePlayCounterBytesTest, LiveNoticeTimingTest), tesztszám 502 -> 512, régi teszt nem változott; Python-tükör (sim_live_pr_b.py) frissítve, bukás-előbb bizonyítással 77/77, az összes sim_live_* tükör együtt 235/235; a mérvadó Kotlin-tesztfutás a CI
- Dátum: 2026-12-31
- Verdikt: Claude átnézésére vár
- Futtatta: ÉpítÉsz (kód + tükör-szimuláció)

## Gemini Live PR B 3. minikör: Claude feltétele a RENDBEN-hez (a 152d28f fej átnézésekor: az új fejen csak két pont változhat, és a codechecknek tisztának kell lennie) — (1) a codecheck MEGÁLLNI-t adott a megjegyzésekben lévő hibás záró idézőjelek miatt: hat helyen a magyar idézőjelpár záró tagja ASCII idézőjel (U+0022) volt a repó többségi magyar záró alakja (U+201D) helyett; fájlonként pontosan egy karakter cserélődött, kizárólag megjegyzésben (LiveNoticeTimingTest.kt, LivePlayCounterBytesTest.kt, MainActivity.kt, LiveSession.kt, LivePlayCounter.kt, LiveFallback.kt) — a csere karakterre ellenőrizve, kód, sztringliterál és viselkedés nem változott. (2) A startPlayback-ben az isCurrent (sorszám-érvényességi) ellenőrzés bekerült ugyanabba a synchronized(playLock) blokkba, amelyben a track.write fut: az ellenőrzés és az írás atomi a záron belül, a két külön zár közötti résbe csúszó ürítés sem enged át régi sorszámú írást; érvénytelen sorszámnál a blokk null értékkel tér vissza, és a darab maradéka írás nélkül eldobódik — a viselkedés egyébként változatlan. Semmi más nem változott. Kotlin-teszt nem készült és nem módosult: a zárszerkezetet JVM-teszt nem fedi, a Python-tükör (sim_live_pr_b.py) új szakasza modellezi az esetet bukás-előbb bizonyítással (81/81; az összes sim_live_* tükör együtt 239/239); tesztszám változatlanul 512; a mérvadó Kotlin-tesztfutás a CI
- Dátum: 2026-12-31
- Verdikt: Claude átnézésére vár
- Futtatta: ÉpítÉsz (kód + tükör-szimuláció)
