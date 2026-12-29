"""Compare two offline Nut 1.5 --inventory transcripts. Never scan or approve a site."""
import argparse
import hashlib
from pathlib import Path, PurePosixPath
import re
import sys

GROUPS = ("mods", "plugins", "libraries")
GT = "b969e11625a0298416a75b6e39703da795233edb71cb66f25fb9bbf654d75528"
UNI = "ad0ea4f92daf7bf7ec5c10e16258425e47929126954aea5d80df69ce26cd7318"
ARCHIVE = "@ARCHIVE@"
EXPECTED = "@SHA256@"
HEADER = "Nut15 catalog v1"
MARKER = "File hashes for review only. Do not copy the following lines into the approval file."


def require(value, reason):
    if not value:
        raise ValueError(reason)


def digest(entries, group):
    h = hashlib.sha256()
    members = sorted(k for k in entries if k.startswith(group + "/"))
    for key in members:
        h.update((key + "\0" + entries[key] + "\n").encode("utf-8"))
    return f"{group} {len(members)} {h.hexdigest()}"


def read_catalog(path, *, header=HEADER):
    require(path.is_file() and path.stat().st_size <= 16 * 1024 * 1024, "invalid input size")
    data = path.read_bytes()
    text = data.decode("utf-16" if data.startswith((b"\xff\xfe", b"\xfe\xff")) else "utf-8-sig")
    lines = text.splitlines()
    require(len(lines) >= 8 and lines[0] == header and lines[4] == MARKER, "expected full inventory output")
    result = {}
    for line in lines[5:]:
        match = re.fullmatch(r"([0-9a-f]{64}) ((?:mods|plugins|libraries)/.+\.jar)", line)
        require(match is not None, "invalid inventory row")
        key = match[2]
        parts = key.split("/")
        require(key.casefold() == key and key not in result and "\\" not in key and ":" not in key
                and not any(x in ("", ".", "..") for x in parts), "ambiguous inventory path")
        require(not parts[-1].startswith(("dimensionmatrixprobe", "candidateprobe", "compatibilityprobe",
                                         "inventoryprobe", "embeddedprobe")), "test plugin present")
        result[key] = match[1]
    for i, group in enumerate(GROUPS, 1):
        require(lines[i] == digest(result, group) and not lines[i].startswith(group + " 0 "), "catalog mismatch")
    return result


def compare(plain, patched, archive, expected):
    require(re.fullmatch(r"GTNut-1\.[01]\.0-rc\.[1-9]\d*\.jar", archive)
            and re.fullmatch(r"[0-9a-f]{64}", expected), "use a sealed RC copy of this checker")
    for name, sha in (("gregtech-5.09.54.265.jar", GT), ("+unimixins-all-1.7.10-0.3.1.jar", UNI)):
        require(plain.get("mods/" + name) == sha and list(plain.values()).count(sha) == 1,
                "unverified target or loader")
    for key, value in plain.items():
        jar = PurePosixPath(key).name
        require(not jar.startswith("gtnut") and value != expected, "GTNut already present")
        if key.startswith("mods/") and (re.match(r"gregtech-[0-9]", jar) or "unimixins-all-" in jar):
            require(value in (GT, UNI), "possible duplicate GT or loader")
    require(patched == {**plain, "mods/" + archive.casefold(): expected}, "expected exactly one verified GTNut delta")


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("before", type=Path)
    p.add_argument("after", type=Path)
    p.add_argument("--remove", action="store_true", help="compare a rollback")
    args = p.parse_args()
    try:
        first, second = map(read_catalog, (args.before, args.after))
        if args.remove:
            first, second = second, first
        compare(first, second, ARCHIVE, EXPECTED)
    except (ValueError, OSError) as exc:
        reason = str(exc) if type(exc) is ValueError else "cannot read inventory"
        print("STOP:", reason, file=sys.stderr)
        return 1
    print("PASS: GT + UniMixins match. The only JAR change is", "removal of" if args.remove else "addition of", ARCHIVE)
    print("This comparison does not approve a baseline, check JVM/configs, launch a server or change files.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
