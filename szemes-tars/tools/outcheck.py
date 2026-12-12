#!/usr/bin/env python3
"""Kimenő-ellenőr szkript-része: titok- és személyesadat-szűrés.

Feltöltés, PR-szöveg vagy külső szöveg előtt fut. Verdikt: TISZTA
vagy HIBA: ne küldd ki. Talált értéket soha nem ír ki, csak helyet
és típust.

Használat:
    python3 szemes-tars/tools/outcheck.py <fájl> [fájl ...]
    cat szoveg.txt | python3 szemes-tars/tools/outcheck.py -

Kilépési kód: 0 = TISZTA, 1 = HIBA.
"""

import re
import sys

# A mintákat darabokból rakjuk össze, hogy a szkript saját magát ne
# jelezze találatként.
SECRET_PATTERNS = [
    ("OpenAI-jellegű kulcs", re.compile(r"\b" + "s" + r"k-[A-Za-z0-9_\-]{20,}")),
    ("Google API-kulcs", re.compile(r"\b" + "AI" + r"za[0-9A-Za-z_\-]{20,}")),
    ("Groq API-kulcs", re.compile(r"\b" + "gs" + r"k_[A-Za-z0-9]{20,}")),
    ("GitHub token", re.compile(r"\b" + "gh" + r"[pousr]_[A-Za-z0-9]{20,}")),
    ("privát kulcs blokk", re.compile(r"-----BEGIN [A-Z ]*PRIVATE KEY-----")),
    (
        "kulcsérték hozzárendelésben",
        re.compile(
            r"(?i)\b(api[_-]?key|secret|token|password|passwd)\b\s*[:=]\s*"
            r"[\"'][A-Za-z0-9_\-./+]{16,}[\"']"
        ),
    ),
]

PERSONAL_PATTERNS = [
    ("e-mail cím", re.compile(r"\b[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}\b")),
    ("magyar telefonszám", re.compile(r"(?:\+36|06)[\s\-]?(?:20|30|31|50|70)[\s\-]?\d{3}[\s\-]?\d{4}\b")),
    ("IBAN-szerű számlaszám", re.compile(r"\bHU\d{2}(?:[\s]?\d{4}){5,6}\b")),
]


def check_text(name, text, findings):
    for lineno, line in enumerate(text.splitlines(), start=1):
        for label, pattern in SECRET_PATTERNS + PERSONAL_PATTERNS:
            if pattern.search(line):
                findings.append((name, lineno, label))


def main(argv):
    if not argv:
        print("HIBA: ne küldd ki – nincs megadva ellenőrizendő fájl.")
        print("Használat: outcheck.py <fájl> [fájl ...] vagy - a szabványos bemenethez.")
        return 1
    findings = []
    for path in argv:
        if path == "-":
            check_text("<szabványos bemenet>", sys.stdin.read(), findings)
            continue
        try:
            with open(path, "r", encoding="utf-8", errors="strict") as handle:
                check_text(path, handle.read(), findings)
        except (OSError, UnicodeDecodeError) as error:
            findings.append((path, 0, f"nem olvasható fájl ({error.__class__.__name__})"))
    if findings:
        print("HIBA: ne küldd ki – a kimenő tartalom nem tiszta.")
        for name, lineno, label in findings:
            place = f"{name}:{lineno}" if lineno else name
            print(f"  - {place} – {label} (érték nem kerül kiírásra)")
        print("Visszadobás javításra: a talált tartalmat el kell távolítani,")
        print("utána újra kimenő-ellenőrzés. Kiskapu tilos.")
        return 1
    print("TISZTA – kimenő-ellenőrzés rendben, titok és személyes adat nem található.")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
