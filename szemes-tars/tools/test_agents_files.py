#!/usr/bin/env python3
"""Az ügynökfájlok és a CLAUDE.md egyezésének őre.

Ellenőrzi: pontosan a várt nyolc ügynökfájl létezik (az Őr gépi
CI-kapu, ügynökfájl nélkül), minden ügynökfájl tartalmazza a kötelező
szakaszokat és a kapu-napló kötelezettségét, az ellenőrzők csak
olvasó eszközöket kapnak, a hivatkozott szkriptek léteznek, a
CLAUDE.md szereplistája egyezik a fájlokkal, és a CLAUDE.md rögzíti a
visszadobási limitet, a szabályváltoztatás eljárását és a védett
szabályfájlokat és a kockázatcsökkentési szabályokat
(titokkereső hangolási sorrend, Kódellenőr-függetlenség,
védettfájl-jelölés).

Használat:
    python3 szemes-tars/tools/test_agents_files.py [repó-gyökér]

Repó-gyökér nélkül a szkript helyéből számolja. Kilépési kód:
0 = RENDBEN (minden teszt zöld), 1 = MEGÁLLNI.
"""

import json
import os
import sys
import unittest

EXPECTED_AGENTS = {
    "tervezo.md": "Tervező",
    "epito.md": "Író/Építő",
    "tesztiro.md": "Tesztíró",
    "kodellenor.md": "Kódellenőr",
    "kimeno-ellenor.md": "Kimenő-ellenőr",
    "kiadasi-ellenor.md": "Kiadási ellenőr",
    "allapot-osszefoglalo.md": "Állapot-összefoglaló",
    "dokumentalo.md": "Dokumentáló",
}

READ_ONLY_AGENTS = {
    "kodellenor.md",
    "kimeno-ellenor.md",
    "kiadasi-ellenor.md",
    "allapot-osszefoglalo.md",
}

REQUIRED_SECTIONS = [
    "## Szerep és feladat",
    "## Mit olvashat",
    "## Mit írhat",
    "## Tilos",
    "## Kimenet és verdikt formátum",
    "## Elutasítás esetén",
]

EXPECTED_SCRIPTS = [
    "policy_guard.py",
    "outcheck.py",
    "release_check.py",
    "codecheck.py",
    "test_agents_files.py",
    "hook_guard.py",
    "test_policy_guard_negative.py",
]

WRITE_TOOLS = {"Write", "Edit", "NotebookEdit"}


def repo_root_from_argv(argv):
    if argv:
        return os.path.abspath(argv[0])
    script_dir = os.path.dirname(os.path.abspath(__file__))
    return os.path.abspath(os.path.join(script_dir, "..", ".."))


ROOT = repo_root_from_argv(sys.argv[1:])
AGENTS_DIR = os.path.join(ROOT, ".claude", "agents")
TOOLS_DIR = os.path.join(ROOT, "szemes-tars", "tools")
CLAUDE_MD = os.path.join(ROOT, "CLAUDE.md")


def read(path):
    with open(path, "r", encoding="utf-8") as handle:
        return handle.read()


def frontmatter_tools(text):
    if not text.startswith("---"):
        return None
    end = text.find("\n---", 3)
    if end == -1:
        return None
    for line in text[3:end].splitlines():
        if line.strip().startswith("tools:"):
            return {t.strip() for t in line.split(":", 1)[1].split(",") if t.strip()}
    return set()


class TestAgentsFiles(unittest.TestCase):
    def test_expected_agent_files_exist(self):
        self.assertTrue(os.path.isdir(AGENTS_DIR), f"hiányzó mappa: {AGENTS_DIR}")
        actual = {name for name in os.listdir(AGENTS_DIR) if name.endswith(".md")}
        self.assertEqual(
            set(EXPECTED_AGENTS),
            actual,
            "az ügynökfájlok listája nem egyezik a várttal",
        )

    def test_agent_files_have_required_sections(self):
        for filename in EXPECTED_AGENTS:
            text = read(os.path.join(AGENTS_DIR, filename))
            for section in REQUIRED_SECTIONS:
                self.assertIn(section, text, f"{filename}: hiányzó szakasz: {section}")
            self.assertIn("visszadob", text.lower(), f"{filename}: nincs visszadobási út")
            self.assertIn("kiskapu", text.lower(), f"{filename}: nincs kiskapu-tilalom")
            self.assertIn(
                "KAPU-NAPLO", text, f"{filename}: nincs kapu-napló kötelezettség"
            )

    def test_checkers_are_read_only(self):
        for filename in READ_ONLY_AGENTS:
            text = read(os.path.join(AGENTS_DIR, filename))
            tools = frontmatter_tools(text)
            self.assertIsNotNone(tools, f"{filename}: nincs eszközlista")
            self.assertFalse(
                tools & WRITE_TOOLS,
                f"{filename}: ellenőrző író eszközt kapott: {tools & WRITE_TOOLS}",
            )

    def test_referenced_scripts_exist(self):
        for script in EXPECTED_SCRIPTS:
            self.assertTrue(
                os.path.isfile(os.path.join(TOOLS_DIR, script)),
                f"hiányzó szkript: szemes-tars/tools/{script}",
            )
        for filename in EXPECTED_AGENTS:
            text = read(os.path.join(AGENTS_DIR, filename))
            for script in EXPECTED_SCRIPTS:
                if script in text:
                    self.assertTrue(
                        os.path.isfile(os.path.join(TOOLS_DIR, script)),
                        f"{filename} nem létező szkriptre hivatkozik: {script}",
                    )

    def test_claude_md_matches_agents(self):
        self.assertTrue(os.path.isfile(CLAUDE_MD), "hiányzó CLAUDE.md a repó gyökerében")
        text = read(CLAUDE_MD)
        for filename, role in EXPECTED_AGENTS.items():
            self.assertIn(role, text, f"CLAUDE.md: hiányzó szerep: {role}")
            self.assertIn(filename, text, f"CLAUDE.md: hiányzó ügynökfájl-hivatkozás: {filename}")
        self.assertIn("Őr", text, "CLAUDE.md: hiányzó Őr szerep")
        for keyword in ["MEGÁLLNI", "Kiskapu tilos", "API-kulcs csak a telefonon"]:
            self.assertIn(keyword, text, f"CLAUDE.md: hiányzó szabály: {keyword}")

    def test_role_count_and_gate_rules(self):
        text = read(CLAUDE_MD)
        self.assertIn(
            "Nyolc ügynök plusz az Őr", text, "CLAUDE.md: szerepszám nem egységes"
        )
        self.assertNotIn(
            "Kilenc szerep", text, "CLAUDE.md: régi szerepszám maradt benne"
        )
        for keyword in [
            "KAPU-NAPLO.md",
            "Visszadobási limit",
            "háromszor megbukik",
            "Szabályváltoztatás eljárása",
            "szemes-tars/tools/",
            ".claude/agents/",
            "kötelezően a 7. kapu",
            "nem helyettesíti a kötelezőt",
            "szintetikus",
        ]:
            self.assertIn(keyword, text, f"CLAUDE.md: hiányzó szabály: {keyword}")

    def test_limit_and_protected_files_in_agents(self):
        for filename in [
            "kodellenor.md",
            "kimeno-ellenor.md",
            "kiadasi-ellenor.md",
            "epito.md",
        ]:
            text = read(os.path.join(AGENTS_DIR, filename))
            self.assertIn(
                "Visszadobási limit",
                text,
                f"{filename}: nincs visszadobási limit",
            )
            self.assertIn(
                "háromszor", text, f"{filename}: limit nincs pontosítva"
            )
        epito = read(os.path.join(AGENTS_DIR, "epito.md"))
        for path in ["szemes-tars/tools/", "CLAUDE.md", ".claude/agents/"]:
            self.assertIn(
                path, epito, f"epito.md: hiányzó védett fájl tilalom: {path}"
            )
        kiadasi = read(os.path.join(AGENTS_DIR, "kiadasi-ellenor.md"))
        self.assertIn(
            "védett szabályfájl", kiadasi, "kiadasi-ellenor.md: nincs védett fájl ellenőrzés"
        )
        self.assertIn(
            "telefonos", kiadasi, "kiadasi-ellenor.md: kapusorrend nincs rögzítve"
        )

    def test_risk_mitigation_rules(self):
        claude = read(CLAUDE_MD)
        for keyword in [
            "Titokkereső hangolási sorrendje",
            "szigorú minták",
            "hamis riasztások szűkítése",
            "elsődleges védvonal",
            "másodlagos szűrő",
            "szabályváltoztatás jóváhagyva",
        ]:
            self.assertIn(keyword, claude, f"CLAUDE.md: hiányzó kockázatcsökkentési szabály: {keyword}")
        kimeno = read(os.path.join(AGENTS_DIR, "kimeno-ellenor.md"))
        self.assertIn("hangolási sorrend", kimeno, "kimeno-ellenor.md: nincs hangolási sorrend")
        self.assertIn("szigorú minták", kimeno, "kimeno-ellenor.md: nincs szigorú minta szabály")
        kod = read(os.path.join(AGENTS_DIR, "kodellenor.md"))
        for keyword in ["elsődleges védvonal", "másodlagos szűrő", "codecheck.py"]:
            self.assertIn(keyword, kod, f"kodellenor.md: hiányzó függetlenségi szabály: {keyword}")
        guard = read(os.path.join(TOOLS_DIR, "policy_guard.py"))
        for keyword in ["is_protected", "szabályváltoztatás jóváhagyva", "POLICY_GUARD_CHANGED_FILES"]:
            self.assertIn(keyword, guard, f"policy_guard.py: hiányzó védettfájl-ellenőrzés: {keyword}")

    def test_work_division_and_turbo_rules(self):
        claude = read(CLAUDE_MD)
        for keyword in [
            "Munkamegosztás alapelve",
            "Te vagy az építő, én adom az irányt",
            "én hagyom jóvá",
            "Őszinte negatív kritika",
            "Külső ötletek csak ötletek",
            "nem kell mindent beépíteni",
            "igény szerint",
            "hook_guard.py",
            "test_policy_guard_negative.py",
            ".claude/settings.json",
            "a CI marad a valódi kapu",
            "Munkaszabály: csak ami működik",
            "Ami nem működik, azzal nem szórakozunk",
            "Csak ami működik, azt építjük",
            "Ciklusban haladunk",
            "félretesszük kísérletezés nélkül",
        ]:
            self.assertIn(keyword, claude, f"CLAUDE.md: hiányzó szabály: {keyword}")
        for filename in ["dokumentalo.md", "allapot-osszefoglalo.md"]:
            text = read(os.path.join(AGENTS_DIR, filename))
            self.assertIn(
                "igény szerint", text, f"{filename}: nincs igény szerinti jelölés"
            )
            self.assertIn(
                "nem minden munkánál fut",
                text,
                f"{filename}: nincs futási korlát",
            )

    def test_hooks_settings(self):
        settings_path = os.path.join(ROOT, ".claude", "settings.json")
        self.assertTrue(os.path.isfile(settings_path), "hiányzó .claude/settings.json")
        settings = json.loads(read(settings_path))
        hooks = settings.get("hooks", {})
        self.assertIn("PreToolUse", hooks, "settings.json: nincs PreToolUse hook")
        self.assertIn("Stop", hooks, "settings.json: nincs Stop hook")
        text = read(settings_path)
        for keyword in ["hook_guard.py", "pre-tool-use", "stop", "onFailure"]:
            self.assertIn(keyword, text, f"settings.json: hiányzó hook elem: {keyword}")
        guard = read(os.path.join(TOOLS_DIR, "hook_guard.py"))
        for keyword in [
            "SZEMES_TARS_RULE_CHANGE_APPROVED",
            ".claude/settings.json",
            "codecheck.py",
            "outcheck.py",
            "a CI marad a valódi kapu",
        ]:
            self.assertIn(keyword, guard, f"hook_guard.py: hiányzó elem: {keyword}")
        negative = read(os.path.join(TOOLS_DIR, "test_policy_guard_negative.py"))
        for keyword in ["MEGÁLLNI", "RENDBEN", "szintetikus"]:
            self.assertIn(
                keyword, negative, f"test_policy_guard_negative.py: hiányzó elem: {keyword}"
            )

    def test_gate_strengthening_rules(self):
        claude = read(CLAUDE_MD)
        for keyword in [
            ".github/workflows/",
            "git diff --name-only",
            "összes commitjának üzenete",
            "szemes-tars-checks.yml",
            "ellenőrzés és a publikálás",
            "Lint-elnyomás szabályai",
            "Általános elnyomás",
            "lehető legszűkebb",
        ]:
            self.assertIn(keyword, claude, f"CLAUDE.md: hiányzó kapuerősítési szabály: {keyword}")
        guard = read(os.path.join(TOOLS_DIR, "policy_guard.py"))
        for keyword in [".github/workflows/", "általános lint-elnyomás", "szűk lint-elnyomás"]:
            self.assertIn(keyword, guard, f"policy_guard.py: hiányzó elem: {keyword}")
        release = read(os.path.join(TOOLS_DIR, "release_check.py"))
        self.assertIn(".github/workflows/", release, "release_check.py: workflow mappa nem védett")
        hook = read(os.path.join(TOOLS_DIR, "hook_guard.py"))
        self.assertIn(".github/workflows/", hook, "hook_guard.py: workflow mappa nem védett")
        checks = os.path.join(ROOT, ".github", "workflows", "szemes-tars-checks.yml")
        self.assertTrue(os.path.isfile(checks), "hiányzó ellenőrző workflow")
        text = read(checks)
        for keyword in [
            "pull_request",
            "contents: read",
            "testReleaseUnitTest",
            "policy_guard.py",
            "--changed-files",
            "--approval-text",
            "test_policy_guard_negative.py",
            "lintRelease",
        ]:
            self.assertIn(keyword, text, f"szemes-tars-checks.yml: hiányzó elem: {keyword}")
        for forbidden in ["assembleRelease", "action-gh-release", "contents: write"]:
            self.assertNotIn(
                forbidden, text, f"szemes-tars-checks.yml: publikáló elem tilos: {forbidden}"
            )
        negative = read(os.path.join(TOOLS_DIR, "test_policy_guard_negative.py"))
        for keyword in ["workflow", "általános lint-elnyomás", "szűk lint-elnyomás"]:
            self.assertIn(keyword, negative, f"negatív teszt: hiányzó elem: {keyword}")


if __name__ == "__main__":
    suite = unittest.defaultTestLoader.loadTestsFromTestCase(TestAgentsFiles)
    result = unittest.TextTestRunner(verbosity=2).run(suite)
    if result.wasSuccessful():
        print("RENDBEN – ügynökfájlok és CLAUDE.md egyezése rendben.")
        sys.exit(0)
    print("MEGÁLLNI – az ügynökfájlok őre hibát talált, lásd fent az okot.")
    print("Visszadobás javításra, utána újra ellenőrzés. Kiskapu tilos.")
    sys.exit(1)
