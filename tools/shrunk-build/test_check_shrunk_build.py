"""Tests of check_shrunk_build.py. Run: python -m unittest discover -s tools/shrunk-build"""
import contextlib
import io
import tempfile
import unittest
import zipfile
from pathlib import Path

import check_shrunk_build

READER = "com.example.internal.ReaderRegistrar"
TEXT = "com.example.internal.TextRegistrar"


class ShrunkBuildTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = Path(folder.name)
        self.manifest(READER, TEXT)
        self.kept(f"{READER}: ReaderRegistrar()", f"{TEXT}: TextRegistrar()")
        self.package(check_shrunk_build.DOMAIN_LIST)
        self.settings(GS1AR_USER="", GS1AR_PROXY_KEY="")

    def write(self, path, text):
        file = self.root / path
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_text(text, encoding="utf-8")

    def manifest(self, *names):
        entries = "".join(f'<meta-data android:name="com.google.firebase.components:{name}" />' for name in names)
        self.write(check_shrunk_build.MANIFEST, f"<manifest>{entries}</manifest>")

    def kept(self, *lines):
        self.write(check_shrunk_build.KEPT, "\n".join([READER, TEXT, *lines]))

    def package(self, *entries):
        file = self.root / check_shrunk_build.PACKAGE
        file.parent.mkdir(parents=True, exist_ok=True)
        with zipfile.ZipFile(file, "w") as package:
            for entry in entries:
                package.writestr(entry, "x")

    def settings(self, **values):
        fields = "".join(f'  public static final String {name} = "{value}";\n' for name, value in values.items())
        self.write(check_shrunk_build.SETTINGS, f"public final class BuildConfig {{\n{fields}}}\n")

    def run_check(self):
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            code = check_shrunk_build.main(["--root", str(self.root)])
        return code, out.getvalue()

    def test_a_build_with_everything_passes(self):
        code, out = self.run_check()
        self.assertEqual(0, code, out)

    def test_a_part_kept_without_its_constructor_fails_by_name(self):
        self.kept(f"{TEXT}: TextRegistrar()")
        code, out = self.run_check()
        self.assertEqual(1, code)
        self.assertIn(READER, out)
        self.assertNotIn(TEXT, out)

    def test_a_missing_domain_list_fails(self):
        self.package("classes.dex")
        code, out = self.run_check()
        self.assertEqual(1, code)
        self.assertIn(check_shrunk_build.DOMAIN_LIST, out)

    def test_a_manifest_that_names_no_part_fails(self):
        self.manifest()
        self.assertEqual(1, self.run_check()[0])

    def test_a_gs1_setting_fails_by_name_without_its_value(self):
        self.settings(GS1AR_USER="", GS1AR_PROXY_KEY="not-for-testers")
        code, out = self.run_check()
        self.assertEqual(1, code)
        self.assertIn("GS1AR_PROXY_KEY", out)
        self.assertNotIn("GS1AR_USER", out)
        self.assertNotIn("not-for-testers", out)

    def test_settings_that_name_no_gs1_field_fail(self):
        self.settings(OTHER="")
        self.assertEqual(1, self.run_check()[0])

    def test_without_a_build_it_says_what_to_run(self):
        (self.root / check_shrunk_build.KEPT).unlink()
        code, out = self.run_check()
        self.assertEqual(1, code)
        self.assertIn(":app:assemblePreview", out)


if __name__ == "__main__":
    unittest.main()
