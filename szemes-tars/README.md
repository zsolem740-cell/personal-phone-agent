# Szemes társ (Android)

Animált szemű, magyarul beszélgető asztali AI-társ. Online a felhős Gemini válaszol (Google Search-csel),
offline a telefonon futó Gemini Nano (ML Kit Prompt API).

## Indítás
1. Android Studio (friss) > File > Open > ez a mappa. Hagyd, hogy szinkronizáljon.
2. Másold a `local.properties.example` fájlt `local.properties` néven, és írd be a Gemini API-kulcsot
   (Google AI Studio). A `GEMINI_MODEL` értékét állítsd az AI Studióban látható modellnévre.
3. Csatlakoztasd a telefont, futtasd az `app` modult.

## Használat
- Koppintás: beszélgetés indítása / megszakítása.
- Hosszú nyomás: folyamatos beszélgetés be/ki.
- Képernyő alján: online vagy offline jelzés és az aktuális szöveg.

## Tudnivalók
- Beszédfelismerés: Android rendszerszolgáltatás, hu-HU. (Az ML Kit GenAI beszédfelismerés
  támogatott nyelvlistájában a magyar nem szerepel, ezért nem azt használja.)
- Gemini Nano: csak támogatott készüléken és AICore-ral működik, a magyar tudása gyengébb lehet.
- Az ingyenes Gemini szinten a Google a tartalmat felhasználhatja a termékei fejlesztésére.
- Az API-kulcs a BuildConfigban benne van az APK-ban: csak saját használatra jó, terjesztésre nem.
