# Szemes társ (Android)

Animált szemű, magyarul beszélgető asztali AI-társ. Online a felhős Gemini válaszol (Google Search-csel),
offline a telefonon futó Gemini Nano (ML Kit Prompt API).

## Indítás
Az APK-t a GitHub Actions fordítja (Releases > szemes-tars-latest). Első indításkor az app bekéri a
Gemini API-kulcsot (Google AI Studio) és a modellnevet; ezek csak a telefonon tárolódnak, a kódban nincs titok.

## Használat
- Koppintás: beszélgetés indítása / megszakítása.
- Hosszú nyomás: folyamatos beszélgetés be/ki.
- Képernyő alján: online vagy offline jelzés és az aktuális szöveg.

## Tudnivalók
- Beszédfelismerés: Android rendszerszolgáltatás, hu-HU. (Az ML Kit GenAI beszédfelismerés
  támogatott nyelvlistájában a magyar nem szerepel, ezért nem azt használja.)
- Gemini Nano: csak támogatott készüléken és AICore-ral működik, a magyar tudása gyengébb lehet.
- Az ingyenes Gemini szinten a Google a tartalmat felhasználhatja a termékei fejlesztésére.
- Eszközök a felhős agyban: keresés, pontos idő, időzítő, ébresztő, alkalmazásnyitás, tárcsázó megnyitása.
