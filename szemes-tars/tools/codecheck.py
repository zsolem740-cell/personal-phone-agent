#!/usr/bin/env python3
"""Kódellenőr szkript-része: ismert kódminta-hibák keresése feltöltés előtt.

Ami mintával kereshető, azt ez a szkript keresi; a többi (hiányzó
return, suspend-hívás környezete, nem létező Android API, tervhűség,
kódminőség) a Kódellenőr ügynök-ítélete marad. Verdikt:
RENDBEN/MEGÁLLNI, elutasításnál ok és visszadobás az Íróhoz.

Használat:
    python3 szemes-tars/tools/codecheck.py <fájl vagy mappa> [...]

Kilépési kód: 0 = RENDBEN, 1 = MEGÁLLNI.
"""

import os
import re
import sys

SILENCE_EXTRAS = [
    "EXTRA_SPEECH_INPUT_" + "COMPLETE_SILENCE_LENGTH_MILLIS",
    "EXTRA_SPEECH_INPUT_" + "POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS",
]

# Stílusutasítás-jellegű szöveg, ami felolvasandó szövegbe nem kerülhet.
STYLE_PHRASES = ["Beszélj " + "kíváncsian", "Beszélj " + "nyugodtan hangon"]


def iter_kotlin_files(paths):
    for path in paths:
        if os.path.isfile(path):
            yield path
        elif os.path.isdir(path):
            for dirpath, dirnames, filenames in os.walk(path):
                dirnames[:] = [d for d in dirnames if d not in {".git", "build"}]
                for name in sorted(filenames):
                    if name.endswith((".kt", ".kts")):
                        yield os.path.join(dirpath, name)


def strip_strings_and_comments(text):
    """Stringeket és kommenteket szóközre cserél, sorhossz megőrzésével."""
    result = []
    i = 0
    n = len(text)
    while i < n:
        if text.startswith('"""', i):
            end = text.find('"""', i + 3)
            end = n if end == -1 else end + 3
            result.append("".join("\n" if c == "\n" else " " for c in text[i:end]))
            i = end
        elif text[i] == '"':
            j = i + 1
            while j < n and text[j] not in '"\n':
                j += 2 if text[j] == "\\" else 1
            j = min(j + 1, n)
            result.append(" " * (j - i))
            i = j
        elif text.startswith("//", i):
            end = text.find("\n", i)
            end = n if end == -1 else end
            result.append(" " * (end - i))
            i = end
        elif text.startswith("/*", i):
            end = text.find("*/", i + 2)
            end = n if end == -1 else end + 2
            result.append("".join("\n" if c == "\n" else " " for c in text[i:end]))
            i = end
        else:
            result.append(text[i])
            i += 1
    return "".join(result)


def code_before_comment(line):
    """A sor a sorvégi // kommentig; az idézőjelen belüli // (pl. https://) nem komment."""
    in_string = False
    i = 0
    n = len(line)
    while i < n:
        ch = line[i]
        if in_string:
            if ch == "\\":
                i += 2
                continue
            if ch == '"':
                in_string = False
        elif ch == '"':
            in_string = True
        elif line.startswith("//", i):
            return line[:i]
        i += 1
    return line


def check_file(path, findings):
    try:
        with open(path, "r", encoding="utf-8", errors="strict") as handle:
            text = handle.read()
    except (OSError, UnicodeDecodeError):
        findings.append((path, 0, "nem olvasható fájl"))
        return
    lines = text.splitlines()
    for lineno, line in enumerate(lines, start=1):
        for extra in SILENCE_EXTRAS:
            if extra in line:
                findings.append((path, lineno, "tiltott felismerő silence-extra"))
        for phrase in STYLE_PHRASES:
            if phrase in line:
                findings.append(
                    (path, lineno, "stílusutasítás-jellegű szöveg a kódban")
                )
        # Valódi sortörés string literálban: páratlan, nem escape-elt
        # idézőjel egy sorban (háromszoros idézőjel és komment kivétel).
        code_part = code_before_comment(line)
        if '"""' not in code_part:
            unescaped = re.sub(r"\\.", "", code_part)
            unescaped = re.sub(r"'.'", "", unescaped)
            if unescaped.count('"') % 2 == 1:
                findings.append(
                    (path, lineno, "valódi sortörés gyanúja string literálban")
                )
    cleaned = strip_strings_and_comments(text)
    for opening, closing, label in [("(", ")", "zárójel"), ("{", "}", "kapcsos zárójel"), ("[", "]", "szögletes zárójel")]:
        if cleaned.count(opening) != cleaned.count(closing):
            findings.append(
                (
                    path,
                    0,
                    f"{label}-egyensúly hibás "
                    f"({cleaned.count(opening)} nyitó, {cleaned.count(closing)} záró)",
                )
            )


def main(argv):
    if not argv:
        print("MEGÁLLNI – nincs megadva ellenőrizendő fájl vagy mappa.")
        print("Használat: codecheck.py <fájl vagy mappa> [...]")
        return 1
    findings = []
    checked = 0
    for path in iter_kotlin_files(argv):
        checked += 1
        check_file(path, findings)
    if checked == 0:
        print("MEGÁLLNI – nem találtam Kotlin fájlt a megadott helyen.")
        return 1
    if findings:
        print("MEGÁLLNI – a kódellenőrzés hibát talált, feltöltés nem lehet.")
        for path, lineno, reason in findings:
            place = f"{path}:{lineno}" if lineno else path
            print(f"  - {place} – {reason}")
        print("Visszadobás az Íróhoz javításra, utána újra kódellenőrzés.")
        print("A Kódellenőr maga nem javít. Kiskapu tilos.")
        return 1
    print(f"RENDBEN – kódminta-ellenőrzés tiszta ({checked} Kotlin fájl).")
    print("Megjegyzés: a tervhűség, kódminőség és a mintával nem kereshető")
    print("hiba-minták a Kódellenőr ügynök-ítélete maradnak.")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
