#!/usr/bin/env python3
"""Claude Code hook-őr: védett fájlok és lezárás előtti ellenőrzés.

Két üzemmód, a `.claude/settings.json` hookjai hívják:

    python3 szemes-tars/tools/hook_guard.py pre-tool-use
    python3 szemes-tars/tools/hook_guard.py stop

A hook bemenete JSON a szabványos bemeneten (Claude Code hook
formátum). Verdikt és kilépési kód:

- 0 = átmehet (PreToolUse: nincs döntés, a szokásos engedélyezési
  folyamat dönt; Stop: a munka lezárható).
- 2 = blokkolás, az ok a szabványos hibakimeneten. PreToolUse-nál ez
  elutasításnak felel meg, Stopnál a munka nem zárható le.

PreToolUse: az Építő/Író nem írhat a védett fájlokra
(`szemes-tars/tools/`, `CLAUDE.md`, `.claude/agents/`,
`.claude/settings.json`, `.github/workflows/`) jóváhagyás nélkül. Jóváhagyott
szabályváltoztatási munkamenetben Zsolt állítja be a
`SZEMES_TARS_RULE_CHANGE_APPROVED=1` környezeti változót; enélkül a
hook blokkol, okkal. A Bash eszköz írás jellegű parancsait is nézi,
ha védett útvonalat érintenek, de ez csak kiegészítő szűrő: a shell
sokféleképpen tud írni, ezért a CI marad a valódi kapu.

Stop: lezárás előtt lefut a `codecheck.py` a módosított Kotlin
fájlokon és az `outcheck.py` a módosított szövegfájlokon (git
állapot alapján). Hibánál blokkol, okkal és visszadobással; tiszta
ellenőrzés nélkül a munka nem jelenthető késznek. Ha nincs git vagy
nincs módosított fájl, nincs mit ellenőrizni, a hook átenged.

Őszinte korlát: a hook csak Claude Code-ban dolgozva véd. Más
eszközzel vagy kézzel a védett fájl továbbra is módosítható; ezért a
CI-kapu (Őr + tesztek) marad a valódi kapu, a kettő együtt fed le
mindent. Titok értékét ez a szkript sem írja ki soha.
"""

import json
import os
import re
import subprocess
import sys

PROTECTED_FILES = {"CLAUDE.md", ".claude/settings.json"}
PROTECTED_PREFIXES = ("szemes-tars/tools/", ".claude/agents/", ".github/workflows/")
APPROVAL_ENV = "SZEMES_TARS_RULE_CHANGE_APPROVED"

TEXT_EXTENSIONS = {
    ".kt", ".kts", ".java", ".py", ".md", ".json", ".xml", ".yml", ".yaml",
    ".txt", ".properties", ".toml", ".gradle", ".sh",
}

# Bash parancsban írásra utaló minták (kiegészítő szűrő, nem teljes).
BASH_WRITE_PATTERNS = [
    re.compile(r">>?"),
    re.compile(r"\btee\b"),
    re.compile(r"\b(sed|perl)\b[^|;&]*\s-i\b"),
    re.compile(r"\b(cp|mv|rm|touch|install|dd|truncate|chmod|chown)\b"),
    re.compile(r"\bgit\s+(checkout|restore|reset|clean|apply)\b"),
]


def repo_root(payload):
    env_root = os.environ.get("CLAUDE_PROJECT_DIR")
    if env_root:
        return os.path.abspath(env_root)
    script_dir = os.path.dirname(os.path.abspath(__file__))
    return os.path.abspath(os.path.join(script_dir, "..", ".."))


def relative_to_repo(path, root, cwd):
    if not path:
        return None
    if not os.path.isabs(path):
        path = os.path.join(cwd or root, path)
    path = os.path.normpath(path)
    try:
        rel = os.path.relpath(path, root)
    except ValueError:
        return None
    return rel.replace(os.sep, "/")


def is_protected(rel_path):
    if not rel_path or rel_path.startswith("../"):
        return False
    if rel_path in PROTECTED_FILES:
        return True
    return rel_path.startswith(PROTECTED_PREFIXES)


def approval_given():
    return os.environ.get(APPROVAL_ENV, "").strip() in {
        "1",
        "true",
        "igen",
        "szabályváltoztatás jóváhagyva",
        "szabalyvaltoztatas jovahagyva",
    }


def block(reason):
    print(reason, file=sys.stderr)
    return 2


def pre_tool_use(payload):
    if approval_given():
        return 0
    root = repo_root(payload)
    cwd = payload.get("cwd") or root
    tool_name = payload.get("tool_name") or ""
    tool_input = payload.get("tool_input") or {}

    if tool_name in {"Write", "Edit", "NotebookEdit"}:
        target = tool_input.get("file_path") or tool_input.get("notebook_path")
        rel = relative_to_repo(target, root, cwd)
        if is_protected(rel):
            return block(
                "MEGÁLLNI – védett szabályfájl írása jóváhagyás nélkül: "
                f"{rel}. Ok: a szemes-tars/tools/, a CLAUDE.md, a "
                ".claude/agents/, a .claude/settings.json és a .github/workflows/ csak "
                "jóváhagyott szabályváltoztatási körben módosítható "
                f"({APPROVAL_ENV}=1, Zsolt döntésével). "
                "Visszadobás: kérj jóváhagyást, kiskapu tilos."
            )
        return 0

    if tool_name == "Bash":
        command = tool_input.get("command") or ""
        normalized = command.replace("\\", "/")
        mentions_protected = (
            "szemes-tars/tools/" in normalized
            or ".claude/agents/" in normalized
            or ".claude/settings.json" in normalized
            or ".github/workflows/" in normalized
            or re.search(r"(^|[\s'\"/])CLAUDE\.md\b", normalized) is not None
        )
        if mentions_protected and any(
            pattern.search(command) for pattern in BASH_WRITE_PATTERNS
        ):
            return block(
                "MEGÁLLNI – írás jellegű Bash parancs védett szabályfájlra "
                "jóváhagyás nélkül. Ok: a szemes-tars/tools/, a CLAUDE.md, "
                "a .claude/agents/, a .claude/settings.json és a .github/workflows/ csak "
                "jóváhagyott szabályváltoztatási körben módosítható "
                f"({APPROVAL_ENV}=1, Zsolt döntésével). "
                "Visszadobás: kérj jóváhagyást, kiskapu tilos."
            )
        return 0

    return 0


def changed_files(root):
    try:
        result = subprocess.run(
            ["git", "-C", root, "status", "--porcelain"],
            capture_output=True,
            text=True,
            timeout=20,
        )
    except (OSError, subprocess.TimeoutExpired):
        return []
    if result.returncode != 0:
        return []
    files = []
    for line in result.stdout.splitlines():
        if len(line) < 4:
            continue
        path = line[3:].strip().strip('"')
        if " -> " in path:
            path = path.split(" -> ", 1)[1]
        full = os.path.join(root, path)
        if os.path.isfile(full):
            files.append(full)
    return files


def run_check(script, files):
    if not files:
        return None
    if not os.path.isfile(script):
        return f"hiányzó ellenőrző szkript: {script}"
    try:
        result = subprocess.run(
            [sys.executable, script] + files,
            capture_output=True,
            text=True,
            timeout=50,
        )
    except (OSError, subprocess.TimeoutExpired) as error:
        return f"az ellenőrzés nem futott le ({error.__class__.__name__}): {script}"
    if result.returncode != 0:
        output = (result.stdout + result.stderr).strip()
        return output or f"az ellenőrzés hibát jelzett: {script}"
    return None


def stop(payload):
    root = repo_root(payload)
    files = changed_files(root)
    if not files:
        return 0
    tools_dir = os.path.join(root, "szemes-tars", "tools")
    kotlin_files = [f for f in files if f.endswith((".kt", ".kts"))]
    text_files = [
        f for f in files if os.path.splitext(f)[1].lower() in TEXT_EXTENSIONS
    ]
    problems = []
    problem = run_check(os.path.join(tools_dir, "codecheck.py"), kotlin_files)
    if problem:
        problems.append(problem)
    problem = run_check(os.path.join(tools_dir, "outcheck.py"), text_files)
    if problem:
        problems.append(problem)
    if problems:
        return block(
            "MEGÁLLNI – lezárás előtti ellenőrzés nem tiszta, a munka "
            "nem jelenthető késznek.\n"
            + "\n".join(problems)
            + "\nVisszadobás javításra, utána újra ellenőrzés. Kiskapu tilos."
        )
    return 0


def main(argv):
    if len(argv) != 1 or argv[0] not in {"pre-tool-use", "stop"}:
        print(
            "Használat: hook_guard.py pre-tool-use|stop "
            "(a hook JSON bemenete a szabványos bemeneten érkezik)",
            file=sys.stderr,
        )
        return 2
    raw = sys.stdin.read()
    try:
        payload = json.loads(raw) if raw.strip() else {}
    except json.JSONDecodeError:
        return block(
            "MEGÁLLNI – a hook bemenete nem érvényes JSON, az ellenőrzés "
            "nem tudott lefutni. Visszadobás: javítsd a hívást, kiskapu tilos."
        )
    if not isinstance(payload, dict):
        payload = {}
    if argv[0] == "pre-tool-use":
        return pre_tool_use(payload)
    return stop(payload)


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
