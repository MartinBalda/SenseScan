"""Tests of check_source_size.py. Run: python -m unittest discover -s tools/source-size"""
import contextlib
import io
import subprocess
import tempfile
import unittest
from pathlib import Path

import check_source_size

RECORD = "tools/source-size/large-files.txt"


class SourceSizeTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = Path(folder.name)
        subprocess.run(["git", "init", "-q", str(self.root)], check=True)
        self.record("")

    def source(self, path, lines):
        file = self.root / path
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_bytes(b"x\n" * lines)

    def record(self, text):
        file = self.root / RECORD
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_text(text, encoding="utf-8")

    def recorded(self):
        return (self.root / RECORD).read_text(encoding="utf-8")

    def run_check(self, *options):
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            code = check_source_size.main([*options, "--root", str(self.root)])
        return code, out.getvalue()

    def assert_passes(self):
        code, out = self.run_check()
        self.assertEqual((0, True), (code, out.startswith("Source sizes are right")), out)

    def assert_fails(self, *parts):
        code, out = self.run_check()
        self.assertEqual(1, code, out)
        for part in parts:
            self.assertIn(part, out)

    def test_a_file_at_the_limit_passes(self):
        self.source("app/src/main/A.kt", 400)
        self.assert_passes()

    def test_a_new_file_over_the_limit_fails(self):
        for path in ("app/src/main/A.kt", "ios/Sources/A.swift", "proxy/src/a.ts"):
            with self.subTest(path):
                self.source(path, 401)
                self.assert_fails(f"{path}: 401 lines", "400")
                (self.root / path).unlink()

    def test_a_last_line_without_an_end_counts(self):
        self.source("app/src/main/A.kt", 400)
        with (self.root / "app/src/main/A.kt").open("ab") as file:
            file.write(b"}")
        self.assert_fails("app/src/main/A.kt: 401 lines")

    def test_a_path_with_an_accent_is_read(self):
        self.source("app/src/main/Año.kt", 401)
        self.assert_fails("app/src/main/Año.kt: 401 lines")

    def test_tests_other_files_and_ignored_files_do_not_count(self):
        self.source("app/src/test/kotlin/ATest.kt", 900)
        self.source("core/src/commonTest/kotlin/ATest.kt", 900)
        self.source("ios/SenseScan/Tests/ATests.swift", 900)
        self.source("proxy/test/a.test.ts", 900)
        self.source("docs/guide.md", 900)
        self.source("app/build/Generated.kt", 900)
        (self.root / ".gitignore").write_text("build/\n", encoding="utf-8")
        self.assert_passes()

    def test_a_file_only_named_like_a_test_counts(self):
        self.source("app/src/main/Latest.kt", 401)
        self.assert_fails("app/src/main/Latest.kt")

    def test_a_deleted_file_still_known_to_git_is_skipped(self):
        self.source("app/src/main/A.kt", 401)
        subprocess.run(["git", "-C", str(self.root), "add", "."], check=True, capture_output=True)
        (self.root / "app/src/main/A.kt").unlink()
        self.assert_passes()

    def test_a_listed_file_at_its_recorded_size_passes(self):
        self.source("app/src/main/A.kt", 700)
        self.record("# Large files\n\n700 app/src/main/A.kt\n")
        self.assert_passes()

    def test_a_listed_file_that_grows_fails(self):
        self.source("app/src/main/A.kt", 701)
        self.record("700 app/src/main/A.kt\n")
        self.assert_fails("app/src/main/A.kt: 701 lines", "700")

    def test_a_listed_file_that_shrinks_asks_to_lower_its_record(self):
        self.source("app/src/main/A.kt", 650)
        self.record("700 app/src/main/A.kt\n")
        self.assert_fails("app/src/main/A.kt: 650 lines", "--update")

    def test_a_listed_file_that_is_gone_or_small_asks_to_leave_the_list(self):
        self.source("app/src/main/A.kt", 400)
        self.record("700 app/src/main/A.kt\n600 app/src/main/Gone.kt\n")
        self.assert_fails("app/src/main/A.kt", "app/src/main/Gone.kt", "--update")

    def test_a_file_that_may_grow_passes_at_any_size(self):
        self.source("core/src/commonMain/Wording.kt", 2500)
        self.record("any core/src/commonMain/Wording.kt\n")
        self.assert_passes()

    def test_a_line_the_list_does_not_understand_fails(self):
        self.record("many app/src/main/A.kt\n")
        self.assert_fails("many app/src/main/A.kt")

    def test_update_only_lowers_and_removes(self):
        self.source("app/src/main/Shrunk.kt", 650)
        self.source("app/src/main/Small.kt", 10)
        self.source("app/src/main/Grown.kt", 800)
        self.source("app/src/main/New.kt", 401)
        self.source("core/src/commonMain/Wording.kt", 2500)
        self.record(
            "# Large files\n700 app/src/main/Shrunk.kt\n600 app/src/main/Small.kt\n"
            "700 app/src/main/Grown.kt\nany core/src/commonMain/Wording.kt\nany core/src/Gone.kt\n"
        )
        code, out = self.run_check("--update")
        self.assertEqual(
            "# Large files\n650 app/src/main/Shrunk.kt\n700 app/src/main/Grown.kt\n"
            "any core/src/commonMain/Wording.kt\n",
            self.recorded(),
        )
        self.assertEqual(1, code)
        self.assertIn("Grown.kt: 800 lines", out)
        self.assertIn("New.kt: 401 lines", out)
        self.assertNotIn("Shrunk.kt", out)


if __name__ == "__main__":
    unittest.main()
