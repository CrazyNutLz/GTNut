"""Compare offline inventory exports for the fixed 1.6 to 1.7 joint trial."""
import argparse
from pathlib import Path, PurePosixPath
import re
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))
from check_delta import GT, UNI, read_catalog, require

PREVIOUS = {
    "mods/gtnut-1.1.0-rc.1.jar": "1e663895e51ac4c416717bf28907b4cd021e7079c23489e5f1e8b20eb552b479",
    "mods/aenut-1.0.0-rc.2.jar": "f9847ae9686beeab77bde3538cb9f963b953877e25584405d8c7009774fa5474",
}
GT12 = "mods/gtnut-1.2.0-rc.1.jar"
AE11 = "mods/aenut-1.1.0-rc.1.jar"
TARGETS = {
    "mods/twistspacetechnology-0.8.3.jar": "fe77b83ad87cac816e820908ed9a0b580f70f387a4103ea1cdce0535136aa530",
    "mods/gregtech-5.09.54.265.jar": GT,
    "mods/+unimixins-all-1.7.10-0.3.1.jar": UNI,
    "mods/appliedenergistics2-rv3-beta-1095-gtnh.jar": "f66e1d5db3496a209f48e6264c566264c50b0f00f071e2a29efc93611696dbea",
    "libraries/it/unimi/dsi/fastutil/8.5.18/fastutil-8.5.18.jar": "9094ae67d01d0ad246f886f11ad557fc2e79c72cbf3feed83e1512a8ae90a74a",
}
GT_NEW = "@GT12@"
AE_NEW = "@AE11@"


def validate(files, patches, forbidden):
    for key, value in {**TARGETS, **patches}.items():
        require(files.get(key) == value and list(files.values()).count(value) == 1,
                "missing, duplicate or changed file " + key)
    for path, value in files.items():
        require(value not in forbidden, "old and new patches must not coexist")
        jar = PurePosixPath(path).name.casefold()
        if jar.startswith(("aenut", "gtnut")):
            require(path in patches, "unexpected companion JAR")
        if path.startswith("mods/") and (re.match(r"gregtech-[0-9]", jar) or "unimixins-all-" in jar
                                        or jar.startswith(("appliedenergistics2-", "fastutil-", "twistspacetechnology"))):
            require(path in TARGETS, "possible duplicate dependency")


def compare(previous, current, gt=GT_NEW, ae=AE_NEW):
    hashes = (gt, ae, *PREVIOUS.values())
    require(len(set(hashes)) == len(hashes) and all(re.fullmatch("[a-f0-9]{64}", v) for v in hashes),
            "use the sealed joint checker in the local package")
    new = {GT12: gt, AE11: ae}
    validate(previous, PREVIOUS, set(new.values()))
    validate(current, new, set(PREVIOUS.values()))
    expected = {key: value for key, value in previous.items() if key not in PREVIOUS}
    expected.update(new)
    require(expected == current, "additional JAR changes detected")


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("before", type=Path)
    p.add_argument("after", type=Path)
    p.add_argument("--rollback", action="store_true")
    args = p.parse_args()
    try:
        old, new = (args.after, args.before) if args.rollback else (args.before, args.after)
        compare(read_catalog(old, header="Nut16 catalog v1"), read_catalog(new, header="Nut17 catalog v1"))
    except (ValueError, OSError) as exc:
        print("STOP", str(exc) if type(exc) is ValueError else "cannot read inventory", file=sys.stderr)
        return 1
    print("PASS joint rollback" if args.rollback else "PASS joint upgrade")
    print("Checked JAR inventories only. No approval, configuration change or launch.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
