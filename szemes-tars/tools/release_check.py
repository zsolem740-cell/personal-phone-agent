#!/usr/bin/env python3
"""Kiadási ellenőr szkript-része: jóváhagyott fájllista és diff összevetése.

Merge előtt fut, kötelezően a telefonos teszt-kapu után: az ág
diffjének fájllistáját a jóváhagyott körhöz méri. Többlet, hiány vagy
nem jóváhagyott törlés esetén MEGÁLLNI. Védett szabályfájl
(szemes-tars/tools/, CLAUDE.md, .claude/agents/, .claude/settings.json,
.github/workflows/)
jóváhagyott lista
nélküli változása külön okkal is MEGÁLLNI verdiktet ad.

Használat:
    python3 szemes-tars/tools/release_check.py \
        --approved jovahagyott.txt --changed diff.txt

Mindkét fájl soronként egy útvonalat tartalmaz. A diff-lista lehet
git --name-status formátumú is (pl. "M\tútvonal", "D\tútvonal");
üres sor és #-kezdetű megjegyzés figyelmen kívül marad.

Kilépési kód: 0 = RENDBEN, 1 = MEGÁLLNI.
"""

import argparse
import sys

# Védett szabályfájlok: jóváhagyott lista nélkül nem változhatnak.
PROTECTED_PREFIXES = ("szemes-tars/tools/", ".claude/agents/", ".github/workflows/")
PROTECTED_FILES = {"CLAUDE.md", ".claude/settings.json"}


def is_protected(path):
    return path in PROTECTED_FILES or path.startswith(PROTECTED_PREFIXES)


def read_list(path):
    entries = {}
    with open(path, "r", encoding="utf-8") as handle:
        for raw in handle:
            line = raw.strip()
            if not line or line.startswith("#"):
                continue
            status = ""
            if "\t" in line:
                status, line = line.split("\t", 1)
                status = status.strip().upper()
                line = line.strip()
            entries[line] = status
    return entries


def main(argv=None):
    parser = argparse.ArgumentParser(description="Kiadási ellenőrzés fájllista alapján.")
    parser.add_argument("--approved", required=True, help="jóváhagyott fájllista")
    parser.add_argument("--changed", required=True, help="a diff fájllistája")
    args = parser.parse_args(argv)
    try:
        approved = read_list(args.approved)
        changed = read_list(args.changed)
    except OSError as error:
        print(f"MEGÁLLNI – lista nem olvasható: {error.filename}")
        print("Visszadobás: a listákat javítani kell, utána újra kiadási ellenőrzés.")
        return 1

    extra = sorted(set(changed) - set(approved))
    missing = sorted(set(approved) - set(changed))
    deletions = sorted(p for p, s in changed.items() if s.startswith("D"))

    problems = []
    for path in sorted(p for p in changed if is_protected(p) and p not in approved):
        problems.append(
            f"védett szabályfájl változott jóváhagyott lista nélkül: {path}"
        )
    for path in extra:
        problems.append(f"többletváltozás a jóváhagyott körön kívül: {path}")
    for path in missing:
        problems.append(f"jóváhagyott fájl hiányzik a diffből: {path}")
    for path in deletions:
        if path not in approved:
            problems.append(f"nem jóváhagyott törlés: {path}")

    if problems:
        print("MEGÁLLNI – a diff nem egyezik a jóváhagyott körrel, merge nem lehet.")
        for problem in problems:
            print(f"  - {problem}")
        print("Visszadobás: a többletet ki kell venni az ágból, vagy külön")
        print("jóváhagyást kell kérni rá Zsolttól. Utána újra kiadási ellenőrzés.")
        print("Kiskapu tilos.")
        return 1
    print(
        f"RENDBEN – a diff pontosan a jóváhagyott kört tartalmazza "
        f"({len(changed)} fájl)."
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
