#!/usr/bin/env python3
"""Őr: a tiltások gépi ellenőrzése CI-ban és helyben.

A szkript a forrás: determinisztikusan dönt, verdiktet ad
(RENDBEN/MEGÁLLNI), elutasításnál okot jelez. Titok értékét soha nem
írja ki, csak a helyét és típusát.

Használat:
    python3 szemes-tars/tools/policy_guard.py [útvonal ...]
    python3 szemes-tars/tools/policy_guard.py \
        --changed-files <fájl> --approval-text <szöveg> [útvonal ...]

Útvonal nélkül a repó gyökerét ellenőrzi (a szkript helyéből
számolva). Kilépési kód: 0 = RENDBEN, 1 = MEGÁLLNI.

Védettfájl-ellenőrzés: ha a változott fájlok listája meg van adva
(--changed-files paraméterrel vagy a POLICY_GUARD_CHANGED_FILES
környezeti változóval, soronként egy repó-relatív útvonallal), az Őr
külön jelzi a védett fájlok (szemes-tars/tools/, CLAUDE.md,
.claude/agents/, .claude/settings.json, .github/workflows/)
változását. A CI a változott fájlok listáját git diff --name-only
kimenetéből adja át; a jóváhagyási szöveg PR-nél a PR leírása,
pushnál a push összes commitjának üzenete együtt. Ilyen változás csak akkor mehet át, ha
a jóváhagyási szöveg (--approval-text paraméter vagy
POLICY_GUARD_APPROVAL_TEXT környezeti változó, CI-ban a commit- vagy
PR-leírás) tartalmazza a „szabályváltoztatás jóváhagyva” jelölést;
jelölés nélkül a verdikt MEGÁLLNI. Lista nélkül ez az ellenőrzés nem
fut, a többi tiltás ellenőrzése változatlan.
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

# Lint-elnyomás: általános (fájl-/modulszintű) elnyomás külön
# jóváhagyás nélkül tilos, MEGÁLLNI. A legszűkebb, egy helyre szóló
# elnyomás megjegyzéssel megengedett, de figyelmeztetésként jelezve.
# A minták darabokból állnak, hogy a szkript önmagát ne jelezze.
BROAD_LINT_SUPPRESSIONS = [
    ("fájlszintű lint-elnyomás", re.compile("@" + "file:" + "Suppress")),
]
NARROW_LINT_SUPPRESSION = re.compile("@" + "Suppress" + "Lint" + r"\s*\(")

SKIP_DIRS = {".git", "build", ".gradle", "__pycache__", "node_modules"}

# Védett szabályfájlok: csak jóváhagyott szabályváltoztatásnál
# változhatnak, „szabályváltoztatás jóváhagyva” jelöléssel.
PROTECTED_PREFIXES = ("szemes-tars/tools/", ".claude/agents/", ".github/workflows/")
APPROVAL_MARKERS = (
    "szabályváltoztatás jóváhagyva",
    "szabalyvaltoztatas jovahagyva",
)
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


def check_file(path, findings, warnings=None):
    normalized = path.replace(os.sep, "/")
    for label, pattern in FORBIDDEN_FILENAMES:
        if pattern.search(normalized):
            findings.append((path, 0, "tiltott fájl: " + label))
            return
    if normalized.endswith("/lint" + ".xml") or normalized == "lint" + ".xml":
        findings.append(
            (path, 0, "általános lint-elnyomás külön jóváhagyás nélkül: lint.xml kivételfájl")
        )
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
        if path.endswith((".kt", ".kts", ".java")):
            for label, pattern in BROAD_LINT_SUPPRESSIONS:
                if pattern.search(line):
                    findings.append(
                        (path, lineno, "általános lint-elnyomás külön jóváhagyás nélkül: " + label)
                    )
            if NARROW_LINT_SUPPRESSION.search(line) and warnings is not None:
                warnings.append(
                    (path, lineno, "szűk lint-elnyomás egy helyen; az okot megjegyzésnek kell leírnia")
                )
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


def is_protected(path):
    normalized = path.replace(os.sep, "/").strip()
    while normalized.startswith("./"):
        normalized = normalized[2:]
    if normalized in {"CLAUDE.md", ".claude/settings.json"} or normalized.endswith(
        ("/CLAUDE.md", "/.claude/settings.json")
    ):
        return True
    if normalized.startswith(PROTECTED_PREFIXES):
        return True
    return (
        "/szemes-tars/tools/" in normalized
        or "/.claude/agents/" in normalized
        or "/.github/workflows/" in normalized
    )


def check_changed_files(changed_list_path, approval_text, findings):
    """Védett fájl változása csak jóváhagyási jelöléssel mehet át."""
    try:
        with open(changed_list_path, "r", encoding="utf-8") as handle:
            changed = [line.strip() for line in handle if line.strip()]
    except OSError:
        findings.append(
            (changed_list_path, 0, "a változott fájlok listája nem olvasható")
        )
        return
    protected = [path for path in changed if is_protected(path)]
    if not protected:
        return
    approval = (approval_text or "").lower()
    if any(marker in approval for marker in APPROVAL_MARKERS):
        return
    for path in protected:
        findings.append(
            (
                path,
                0,
                "védett szabályfájl változott „szabályváltoztatás "
                "jóváhagyva” jelölés nélkül",
            )
        )


def parse_args(argv):
    paths = []
    changed_list = os.environ.get("POLICY_GUARD_CHANGED_FILES") or None
    approval_text = os.environ.get("POLICY_GUARD_APPROVAL_TEXT") or ""
    index = 0
    while index < len(argv):
        arg = argv[index]
        if arg == "--changed-files" and index + 1 < len(argv):
            changed_list = argv[index + 1]
            index += 2
        elif arg == "--approval-text" and index + 1 < len(argv):
            approval_text = argv[index + 1]
            index += 2
        else:
            paths.append(arg)
            index += 1
    return paths, changed_list, approval_text


def main(argv):
    paths, changed_list, approval_text = parse_args(argv)
    if not paths:
        script_dir = os.path.dirname(os.path.abspath(__file__))
        repo_root = os.path.abspath(os.path.join(script_dir, "..", ".."))
        paths = [repo_root]
    findings = []
    warnings = []
    if changed_list:
        check_changed_files(changed_list, approval_text, findings)
    checked = 0
    for path in iter_files(paths):
        checked += 1
        check_file(path, findings, warnings)
    for path, lineno, reason in warnings:
        place = f"{path}:{lineno}" if lineno else path
        print(f"Figyelmeztetés: {place} – {reason}.")
    if findings:
        print("MEGÁLLNI – az Őr tiltást talált, a build nem mehet tovább.")
        for path, lineno, reason in findings:
            place = f"{path}:{lineno}" if lineno else path
            print(f"  - {place} – {reason} (érték nem kerül kiírásra)")
        print("Visszadobás javításra: a tiltott tartalmat el kell távolítani,")
        print("védett fájlnál a jóváhagyási jelölést kell pótolni,")
        print("utána újra Őr-ellenőrzés. Kiskapu tilos.")
        return 1
    print(f"RENDBEN – Őr-ellenőrzés tiszta ({checked} fájl átnézve).")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
