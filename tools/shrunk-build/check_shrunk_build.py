"""Fails when R8 took out of the shrunk app something that is only opened by its name.

Run after a build: ./gradlew :app:assemblePreview && python tools/shrunk-build/check_shrunk_build.py

ML Kit starts its parts from names in the manifest, and the domain list is opened by its path. R8
cannot see either use, no unit test runs the shrunk app, and without them the app opens but reads
no code or gives no warning about a link.
"""
import argparse
import re
import sys
import zipfile
from pathlib import Path

MANIFEST = "app/build/intermediates/merged_manifest/preview/processPreviewMainManifest/AndroidManifest.xml"
KEPT = "app/build/outputs/mapping/preview/seeds.txt"
PACKAGE = "app/build/outputs/apk/preview/app-preview.apk"
DOMAIN_LIST = "com/sensescan/guidance/content/public_suffix_list.dat"
PART = re.compile(r'"com\.google\.firebase\.components:([\w.$]+)"')


def problems(root):
    missing = [path for path in (MANIFEST, KEPT, PACKAGE) if not (root / path).is_file()]
    if missing:
        return [f"{path} is missing: run ./gradlew :app:assemblePreview first" for path in missing]
    parts = sorted(set(PART.findall((root / MANIFEST).read_text(encoding="utf-8"))))
    if not parts:
        return [f"{MANIFEST} names no part of ML Kit: the check no longer knows what to look for"]
    kept = set((root / KEPT).read_text(encoding="utf-8").splitlines())
    found = [
        f"R8 removed the constructor of {part}, so the app cannot start it: see scanner-android/consumer-rules.pro"
        for part in parts
        if f"{part}: {part.rpartition('.')[2]}()" not in kept
    ]
    with zipfile.ZipFile(root / PACKAGE) as package:
        if DOMAIN_LIST not in package.namelist():
            found.append(f"{DOMAIN_LIST} is not in the app")
    return found


def main(arguments=None):
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parents[2])
    found = problems(parser.parse_args(arguments).root)
    for problem in found:
        print(problem)
    if not found:
        print("The shrunk app keeps what it opens by name.")
    return 1 if found else 0


if __name__ == "__main__":
    sys.exit(main())
