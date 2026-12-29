"""Compare offline inventory exports for the fixed 1.7 to 1.8 joint trial."""
import argparse
from pathlib import Path, PurePosixPath
import re
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))
from check_delta import GT, UNI, read_catalog, require

PREVIOUS = {
    "mods/gtnut-1.2.0-rc.1.jar": "d8c141ee5c8d0a8f1e28fbc20f48421a5a9ae0da0182deb8e97118ff8f92fd82",
    "mods/aenut-1.1.0-rc.1.jar": "a8da29be092ff8628e9737dccb8a612f878474d18bcf1535b076c0918cc4a1d2",
}
GT13 = "mods/gtnut-1.3.0-rc.1.jar"
AE12 = "mods/aenut-1.2.0-rc.1.jar"
TARGETS = {
    "libraries/com/google/guava/guava/20.0/guava-20.0.jar": "36a666e3b71ae7f0f0dca23654b67e086e6c93d192f60ba5dfd5519db6c288c8",
    "libraries/com/gtnewhorizons/retrofuturabootstrap/retrofuturabootstrap/1.1.0/retrofuturabootstrap-1.1.0.jar": "717c3c2cb6a80ba28bb8e1b067c89855d8bfcb337fbb0da643c9fddabe9f9c77",
    "libraries/org/ow2/asm/asm-commons/9.9.1/asm-commons-9.9.1.jar": "c2319e014ce7199f2b7f7d56d6bb991863168c3f4b6cd6c9f542a4937ef7ef88",
    "libraries/org/ow2/asm/asm/9.9.1/asm-9.9.1.jar": "6f3828a215c920059a5efa2fb55c233d6c54ec5cadca99ce1b1bdd10077c7ddd",
    "libraries/org/scala-lang/scala-library/2.11.7/scala-library-2.11.7.jar": "b401e1dc0ab03370f4e6078dbc8b8eb478c7cdf97022c13bab61baad21e98158",
    "mods/opencomputers-1.12.68-gtnh.jar": "06ebdccfb5801748a455adfd53b2197d848b48b1711e1f2c22dc4dd5645f7d56",
    "mods/wr-cbe-1.7.12.jar": "71f52cd25d993bb5523d779461ad0168c7f89ed44181846e368f8a1eaa7ce192",
    "mods/twistspacetechnology-0.8.3.jar": "fe77b83ad87cac816e820908ed9a0b580f70f387a4103ea1cdce0535136aa530",
    "mods/gregtech-5.09.54.265.jar": GT,
    "mods/+unimixins-all-1.7.10-0.3.1.jar": UNI,
    "mods/appliedenergistics2-rv3-beta-1095-gtnh.jar": "f66e1d5db3496a209f48e6264c566264c50b0f00f071e2a29efc93611696dbea",
    "libraries/it/unimi/dsi/fastutil/8.5.18/fastutil-8.5.18.jar": "9094ae67d01d0ad246f886f11ad557fc2e79c72cbf3feed83e1512a8ae90a74a",
}
GT_NEW = "fc0e32a08da94ea9b054bb00aac8d0ee7b99ee9c5cd724bcdbb9eae3f40ae16d"
AE_NEW = "82698de438c6c8fd41571040ba79eab6068086e6689a7528ea7992c1d6216d3a"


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
                                        or jar.startswith(("appliedenergistics2-", "fastutil-", "twistspacetechnology",
                                                           "opencomputers-", "wr-cbe-"))):
            require(path in TARGETS, "possible duplicate dependency")
        if path.startswith("libraries/") and re.match(r"(?:fastutil|retrofuturabootstrap)-[0-9]", jar):
            require(path in TARGETS, "possible duplicate dependency runtime")
        require(not jar.startswith(("dimensionmatrixprobe", "candidateprobe", "compatibilityprobe",
                                    "inventoryprobe", "embeddedprobe")), "isolation probe present")


def compare(previous, current, gt=GT_NEW, ae=AE_NEW):
    hashes = (gt, ae, *PREVIOUS.values())
    require(len(set(hashes)) == len(hashes) and all(re.fullmatch("[a-f0-9]{64}", v) for v in hashes),
            "invalid or overlapping joint build identities")
    new = {GT13: gt, AE12: ae}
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
        compare(read_catalog(old, header="Nut17 catalog v1"), read_catalog(new, header="Nut18 catalog v1"))
    except (ValueError, OSError) as exc:
        print("STOP", str(exc) if type(exc) is ValueError else "cannot read inventory", file=sys.stderr)
        return 1
    print("PASS joint rollback" if args.rollback else "PASS joint upgrade")
    print("Checked JAR inventories only. No approval, configuration change or launch.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
