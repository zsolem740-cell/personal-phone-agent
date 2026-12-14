#!/usr/bin/env python3
"""Ismétlődő negatív teszt az Őrre (policy_guard.py).

Azt bizonyítja minden futáskor, hogy az Őr még mindig zár:
szintetikus hibás mintára MEGÁLLNI verdiktet ad, tiszta mintára
RENDBEN-t, védett fájl jóváhagyás nélküli változására MEGÁLLNI-t,
jóváhagyási jelöléssel RENDBEN-t.

A hibás minta csak szintetikus, kulcsra hasonlító minta, darabokból
összerakva, ideiglenes mappában; valódi kulcs soha nem szerepel
benne, és a teszt azt is ellenőrzi, hogy az Őr kimenete nem
tartalmazza a minta értékét.

Használat:
    python3 szemes-tars/tools/test_policy_guard_negative.py

Kilépési kód: 0 = RENDBEN (az Őr zár), 1 = MEGÁLLNI.
CI-ban a „Run policy guard” lépés mellett vagy részeként fut.
"""

import os
import subprocess
import sys
import tempfile
import unittest

TOOLS_DIR = os.path.dirname(os.path.abspath(__file__))
POLICY_GUARD = os.path.join(TOOLS_DIR, "policy_guard.py")
CODECHECK = os.path.join(TOOLS_DIR, "codecheck.py")

# Szintetikus, kulcsra hasonlító minta darabokból, hogy ez a fájl
# saját magát ne jelezze találatként. Nem valódi kulcs.
SYNTHETIC_SECRET = "s" + "k-" + "A" * 24


def run_guard(args, env_extra=None):
    env = dict(os.environ)
    env.pop("POLICY_GUARD_CHANGED_FILES", None)
    env.pop("POLICY_GUARD_APPROVAL_TEXT", None)
    if env_extra:
        env.update(env_extra)
    return subprocess.run(
        [sys.executable, POLICY_GUARD] + args,
        capture_output=True,
        text=True,
        timeout=30,
        env=env,
    )


class TestPolicyGuardNegative(unittest.TestCase):
    def test_clean_file_passes(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = os.path.join(tmp, "tiszta.md")
            with open(path, "w", encoding="utf-8") as handle:
                handle.write("# Tiszta fájl\n\nNincs benne titok.\n")
            result = run_guard([path])
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            self.assertIn("RENDBEN", result.stdout)

    def test_synthetic_secret_is_blocked_without_value(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = os.path.join(tmp, "hibas.md")
            with open(path, "w", encoding="utf-8") as handle:
                handle.write("szintetikus minta: " + SYNTHETIC_SECRET + "\n")
            result = run_guard([path])
            output = result.stdout + result.stderr
            self.assertEqual(result.returncode, 1, output)
            self.assertIn("MEGÁLLNI", output)
            self.assertNotIn(
                SYNTHETIC_SECRET,
                output,
                "az Őr kimenete nem tartalmazhatja a minta értékét",
            )

    def test_protected_change_without_marker_is_blocked(self):
        with tempfile.TemporaryDirectory() as tmp:
            changed = os.path.join(tmp, "changed.txt")
            with open(changed, "w", encoding="utf-8") as handle:
                handle.write("CLAUDE.md\nszemes-tars/tools/policy_guard.py\n")
            clean = os.path.join(tmp, "tiszta.md")
            with open(clean, "w", encoding="utf-8") as handle:
                handle.write("tiszta\n")
            result = run_guard(["--changed-files", changed, clean])
            output = result.stdout + result.stderr
            self.assertEqual(result.returncode, 1, output)
            self.assertIn("MEGÁLLNI", output)
            self.assertIn("védett szabályfájl", output)

    def test_protected_change_with_marker_passes(self):
        with tempfile.TemporaryDirectory() as tmp:
            changed = os.path.join(tmp, "changed.txt")
            with open(changed, "w", encoding="utf-8") as handle:
                handle.write("CLAUDE.md\n.claude/agents/kodellenor.md\n")
            clean = os.path.join(tmp, "tiszta.md")
            with open(clean, "w", encoding="utf-8") as handle:
                handle.write("tiszta\n")
            result = run_guard(
                [
                    "--changed-files",
                    changed,
                    "--approval-text",
                    "szabályváltoztatás jóváhagyva Zsolt által",
                    clean,
                ]
            )
            output = result.stdout + result.stderr
            self.assertEqual(result.returncode, 0, output)
            self.assertIn("RENDBEN", output)

    def test_unprotected_change_passes(self):
        with tempfile.TemporaryDirectory() as tmp:
            changed = os.path.join(tmp, "changed.txt")
            with open(changed, "w", encoding="utf-8") as handle:
                handle.write("szemes-tars/app/src/main/java/hu/szemes/tars/MainActivity.kt\n")
            clean = os.path.join(tmp, "tiszta.md")
            with open(clean, "w", encoding="utf-8") as handle:
                handle.write("tiszta\n")
            result = run_guard(["--changed-files", changed, clean])
            output = result.stdout + result.stderr
            self.assertEqual(result.returncode, 0, output)
            self.assertIn("RENDBEN", output)

    def test_workflow_change_without_marker_is_blocked(self):
        with tempfile.TemporaryDirectory() as tmp:
            changed = os.path.join(tmp, "changed.txt")
            with open(changed, "w", encoding="utf-8") as handle:
                handle.write(".github/workflows/szemes-tars-build.yml\n")
                handle.write(".github/workflows/szemes-tars-checks.yml\n")
            clean = os.path.join(tmp, "tiszta.md")
            with open(clean, "w", encoding="utf-8") as handle:
                handle.write("tiszta\n")
            result = run_guard(["--changed-files", changed, clean])
            output = result.stdout + result.stderr
            self.assertEqual(result.returncode, 1, output)
            self.assertIn("MEGÁLLNI", output)
            self.assertIn(".github/workflows/", output)

    def test_broad_lint_suppression_is_blocked(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = os.path.join(tmp, "Minta.kt")
            with open(path, "w", encoding="utf-8") as handle:
                handle.write("@" + "file:" + "Suppress" + "Lint(\"Minta\")\n")
                handle.write("package minta\n")
            result = run_guard([path])
            output = result.stdout + result.stderr
            self.assertEqual(result.returncode, 1, output)
            self.assertIn("MEGÁLLNI", output)
            self.assertIn("általános lint-elnyomás", output)

    def test_lint_xml_is_blocked(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = os.path.join(tmp, "lint" + ".xml")
            with open(path, "w", encoding="utf-8") as handle:
                handle.write("<lint></lint>\n")
            result = run_guard([path])
            output = result.stdout + result.stderr
            self.assertEqual(result.returncode, 1, output)
            self.assertIn("általános lint-elnyomás", output)

    def test_narrow_lint_suppression_warns_but_passes(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = os.path.join(tmp, "Minta.kt")
            with open(path, "w", encoding="utf-8") as handle:
                handle.write("// ok: a lint nem ismeri fel a jelölést a lambdában\n")
                handle.write("@" + "Suppress" + "Lint" + "(\"Minta\")\n")
                handle.write("fun minta() {}\n")
            result = run_guard([path])
            output = result.stdout + result.stderr
            self.assertEqual(result.returncode, 0, output)
            self.assertIn("RENDBEN", output)
            self.assertIn("Figyelmeztetés", output)
            self.assertIn("szűk lint-elnyomás", output)


class TestCodecheckStrings(unittest.TestCase):
    """A kódellenőr: URL idézőjelen belül tiszta, valódi törött string hiba."""

    def run_codecheck(self, body):
        with tempfile.TemporaryDirectory() as tmp:
            path = os.path.join(tmp, "Minta.kt")
            with open(path, "w", encoding="utf-8") as handle:
                handle.write(body)
            return subprocess.run(
                [sys.executable, CODECHECK, path],
                capture_output=True, text=True,
            )

    def test_url_in_string_is_clean(self):
        result = self.run_codecheck(
            'fun a() {\n    val u = "https://pelda.hu/api"\n}\n'
        )
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
        self.assertIn("RENDBEN", result.stdout)

    def test_url_then_trailing_comment_is_clean(self):
        result = self.run_codecheck(
            'fun a() {\n    val u = "https://pelda.hu" // megjegyzés\n}\n'
        )
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)

    def test_broken_string_still_fails(self):
        result = self.run_codecheck(
            'fun a() {\n    val u = "https://pelda.hu\n}\n'
        )
        self.assertEqual(result.returncode, 1, result.stdout + result.stderr)
        self.assertIn("sortörés gyanúja", result.stdout + result.stderr)

    def test_quote_inside_comment_is_ignored(self):
        result = self.run_codecheck('fun a() {} // idézőjel " a kommentben\n')
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)


if __name__ == "__main__":
    suite = unittest.defaultTestLoader.loadTestsFromTestCase(
        TestPolicyGuardNegative
    )
    suite.addTests(
        unittest.defaultTestLoader.loadTestsFromTestCase(TestCodecheckStrings)
    )
    result = unittest.TextTestRunner(verbosity=2).run(suite)
    if result.wasSuccessful():
        print("RENDBEN – az Őr negatív tesztje zöld, a kapu zár.")
        sys.exit(0)
    print("MEGÁLLNI – az Őr negatív tesztje bukott, a kapu nem zár megbízhatóan.")
    print("Visszadobás javításra, utána újra ellenőrzés. Kiskapu tilos.")
    sys.exit(1)
