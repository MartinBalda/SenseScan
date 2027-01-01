"""Fails when a source file is too large, or when one that already was keeps growing.

Run: python tools/source-size/check_source_size.py [--update]

A file over LIMIT lines must be in large-files.txt with its size. That size only goes down:
--update lowers it, or takes the file off the list, after lines were moved out. It never raises a
size or adds a file; doing that by hand is a decision to explain in the pull request.
"""
import argparse
import re
import subprocess
import sys
from pathlib import Path

LIMIT = 400
SUFFIXES = {".kt", ".swift", ".ts"}
RECORD = "tools/source-size/large-files.txt"
# test, Tests, commonTest, CoreCheckTests, testPreview.
TEST_FOLDER = re.compile(r"[Tt]ests?|test[A-Z]\w*|\w+Tests?")
ENTRY = re.compile(r"(any|\d+) (\S.*)")


def source_sizes(root):
    """The lines of each source file, tests aside, that Git knows or would add."""
    listed = subprocess.run(
        ["git", "-C", str(root), "ls-files", "-z", "--cached", "--others", "--exclude-standard"],
        check=True, stdout=subprocess.PIPE,
    ).stdout.decode("utf-8")
    sizes = {}
    for path in sorted(set(filter(None, listed.split("\0")))):
        file = root / path
        in_tests = any(TEST_FOLDER.fullmatch(folder) for folder in path.split("/")[:-1])
        if file.suffix in SUFFIXES and not in_tests and file.is_file():
            sizes[path] = len(file.read_bytes().splitlines())
    return sizes


def updated(line, sizes):
    """The line of the list as --update leaves it; None when its file no longer belongs there."""
    entry = ENTRY.fullmatch(line)
    if not entry:
        return line
    lines = sizes.get(entry[2], 0)
    if entry[1] == "any" and lines:
        return line
    if lines <= LIMIT:
        return None
    return f"{min(lines, int(entry[1]))} {entry[2]}"


def problems(record, sizes):
    found = []
    recorded = {}
    for line in record:
        if not line.strip() or line.startswith("#"):
            continue
        entry = ENTRY.fullmatch(line)
        if entry:
            recorded[entry[2]] = entry[1]
        else:
            found.append(f"{RECORD}: cannot read the line «{line}»")
    for path, lines in sizes.items():
        size = recorded.get(path)
        if size == "any":
            continue
        if size is None:
            if lines > LIMIT:
                found.append(f"{path}: {lines} lines; the limit is {LIMIT}. Divide it by what each part does.")
        elif lines > int(size):
            found.append(f"{path}: {lines} lines; it had {size} and may not grow. Put the new code in another file.")
        elif lines < int(size):
            found.append(f"{path}: {lines} lines; it had {size}. Run this check with --update to keep it so.")
    for path in recorded:
        if path not in sizes:
            found.append(f"{path}: listed in {RECORD} but gone. Run this check with --update.")
    return found


def main(arguments=None):
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--update", action="store_true", help="lower the sizes in the list, never raise them")
    parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parents[2], help=argparse.SUPPRESS)
    options = parser.parse_args(arguments)
    sizes = source_sizes(options.root)
    file = options.root / RECORD
    record = file.read_text(encoding="utf-8").splitlines()
    if options.update:
        record = [line for line in (updated(line, sizes) for line in record) if line is not None]
        file.write_bytes("".join(f"{line}\n" for line in record).encode("utf-8"))
    found = problems(record, sizes)
    if found:
        print("\n".join(found))
        return 1
    print(f"Source sizes are right: {len(sizes)} files.")
    return 0


if __name__ == "__main__":
    # A Windows console or pipe may not write every character of a path.
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    sys.exit(main())
