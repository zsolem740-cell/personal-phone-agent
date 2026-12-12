#!/usr/bin/env python3
"""Őr: a tiltások gépi ellenőrzése CI-ban és helyben.

A szkript a forrás: determinisztikusan dönt, verdiktet ad
(RENDBEN/MEGÁLLNI), elutasításnál okot jelez. Titok értékét soha nem
írja ki, csak a helyét és típusát.

Használat:
    python3 szemes-tars/tools/policy_guard.py [útvonal ...]

Útvonal nélkül a repó gyökerét ellenőrzi (a szkript helyéből
számolva). Kilépési kód: 0 = RENDBEN, 1 = MEGÁLLNI.
"""

import os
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

FORBIDDEN_FILENAMES = [
    (".env fájl", re.compile(r"(^|/)\.env(\..*)?$")),
    ("kulcsfájl", re.compile(r"\.(pem|key|p12|keystore|jks)$", re.IGNORECASE)),
    ("hitelesítő fájl", re.compile(r"(^|/)(credentials|secrets?)(\.|$)", re.IGNORECASE)),
]

# Tiltott kódminták csak Kotlin forrásban (múltbeli hibák szabályban).
SILENCE_EXTRAS = [
    "EXTRA_SPEECH_INPUT_" + "COMPLETE_SILENCE_LENGTH_MILLIS",
    "EXTRA_SPEECH_INPUT_" + "POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS",
]

MODE_NAMES = ["játékos" + "-kíváncsi", "bölcs" + "-nyugodt", "vagány" + "-humoros"]

SKIP_DIRS = {".git", "build", ".gradle", "__pycache__", "node_modules"}
TEXT_EXTENSIONS = {
    ".kt", ".kts", ".java", ".py", ".md", ".json", ".xml", ".yml", ".yaml",
    ".txt", ".properties", ".toml", ".gradle", ".sh",
}


def iter_files(paths):
    for path in paths:
        if os.path.isfile(path):
            yield path
        elif os.path.isdir(path):
            for dirpath, dirnames, filenames in os.walk(path):
                dirnames[:] = [d for d in dirnames if d not in SKIP_DIRS]
                for name in sorted(filenames):
                    yield os.path.join(dirpath, name)


def read_text(path):
    try:
        with open(path, "r", encoding="utf-8", errors="strict") as handle:
            return handle.read()
    except (UnicodeDecodeError, OSError):
        return None


def check_file(path, findings):
    normalized = path.replace(os.sep, "/")
    for label, pattern in FORBIDDEN_FILENAMES:
        if pattern.search(normalized):
            findings.append((path, 0, "tiltott fájl: " + label))
            return
    if os.path.splitext(path)[1].lower() not in TEXT_EXTENSIONS:
        return
    text = read_text(path)
    if text is None:
        return
    for lineno, line in enumerate(text.splitlines(), start=1):
        for label, pattern in SECRET_PATTERNS:
            if pattern.search(line):
                findings.append((path, lineno, "titokminta: " + label))
        if path.endswith(".kt"):
            for extra in SILENCE_EXTRAS:
                if extra in line:
                    findings.append(
                        (path, lineno, "tiltott felismerő silence-extra")
                    )
    if normalized.endswith("assets/personality.json"):
        for mode in MODE_NAMES:
            if mode in text:
                findings.append(
                    (path, 0, "hangnem neve a személyiségben: " + mode)
                )


def main(argv):
    if argv:
        paths = argv
    else:
        script_dir = os.path.dirname(os.path.abspath(__file__))
        repo_root = os.path.abspath(os.path.join(script_dir, "..", ".."))
        paths = [repo_root]
    findings = []
    checked = 0
    for path in iter_files(paths):
        checked += 1
        check_file(path, findings)
    if findings:
        print("MEGÁLLNI – az Őr tiltást talált, a build nem mehet tovább.")
        for path, lineno, reason in findings:
            place = f"{path}:{lineno}" if lineno else path
            print(f"  - {place} – {reason} (érték nem kerül kiírásra)")
        print("Visszadobás javításra: a tiltott tartalmat el kell távolítani,")
        print("utána újra Őr-ellenőrzés. Kiskapu tilos.")
        return 1
    print(f"RENDBEN – Őr-ellenőrzés tiszta ({checked} fájl átnézve).")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
