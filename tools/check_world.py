"""Strict comparison of stopped synthetic 1.5 worlds including the FML mod marker."""
import re
from pathlib import Path


def require(ok, what):
    if not ok:
        raise ValueError(what)


def validate_joint(origin, current, version):
    # Only the two exact version markers may change. The joint seed already
    # contains GTNut 1.0 RC.5. Include all other FML fields and list order.
    ids = {b"gtnut", b"aenut"}

    def markers(data):
        return [row for row in data[b"ModList"] if row[b"ModId"] in ids]

    def without_markers(data):
        return {**data, b"ModList": [row for row in data[b"ModList"] if row[b"ModId"] not in ids]}

    old = {b"ModId": b"gtnut", b"ModVersion": b"1.0.0-rc.5"}
    require(len(origin[b"ModList"]) == 302 and markers(origin) == [old], "unexpected joint seed")
    require(set(version) in ({b"gtnut"}, ids), "unexpected companion IDs")
    for mod, value in version.items():
        pattern = rb"1\.1\.0-" if mod == b"gtnut" else rb"1\.0\.0-"
        require(value == old[b"ModVersion"] and mod == b"gtnut"
                or re.fullmatch(pattern + rb"(?:dev|rc)\.[1-9]\d*", value), "bad companion version")
    expected = [{b"ModId": k, b"ModVersion": version[k]} for k in sorted(version)]
    require(sorted(markers(current), key=lambda row: row[b"ModId"]) == expected, "companion markers changed")
    require(without_markers(current) == without_markers(origin), "unrelated FML change")


def validate_delta(origin, current, version):
    if isinstance(version, dict):
        return validate_joint(origin, current, version)
    original = origin[b"ModList"]
    actual = current[b"ModList"]
    require(len(original) == 301 and not any(x[b"ModId"] == b"gtnut" for x in original),
            "unexpected seed mod list")
    marker = [row for row in actual if row[b"ModId"] == b"gtnut"]
    if version is None:
        require(not marker, "GTNut should be absent")
    else:
        require(re.fullmatch(r"1\.0\.0-(?:dev|rc)\.[1-9]\d*", version)
                and marker == [{b"ModId": b"gtnut", b"ModVersion": version.encode("ascii")}],
                "exactly one matching GTNut expected")
    unchanged = [row for row in actual if row[b"ModId"] != b"gtnut"]
    require({**current, b"ModList": unchanged} == origin, "unrelated change to FML metadata")


def load(world, items):
    import level_check
    return level_check.metadata(level_check.unpack(world / "level.dat"), items)


def all_levels(seed: Path, prior: Path, after: Path, version, previous_version):
    import candidate_check
    import level_check

    for folder in (seed, prior, after):
        require(folder.resolve() == folder and folder.name == "World" and folder.parent.name.startswith("nut-pack-"),
                "not an isolated fixture")
    require((after.parent / ".isolated").read_text() == "256" and (after.parent / ".industry15").is_file(),
            "wrong fixture")
    count, mappings = level_check.parse_items(level_check.unpack(seed / "level.dat"))
    require(count == 15666, "unexpected item count")
    original = load(seed, mappings)
    previous = load(prior, mappings)
    current = load(after, mappings)
    validate_delta(original[b"FML"], previous[b"FML"], previous_version)
    validate_delta(original[b"FML"], current[b"FML"], version)
    liquids = current[b"Forge"][b"DefaultFluidList"]
    require(len(liquids) == 1491 and sorted(liquids) == sorted(original[b"Forge"][b"DefaultFluidList"]),
            "fluid set changed")

    files = stale = rotated = 0
    for name in ("level.dat", "level.dat_old"):
        for file in after.rglob(name):
            require(file.is_file() and file.resolve() == file, "redirected metadata")
            old = prior / file.relative_to(after)
            data = file.read_bytes()
            meta = level_check.metadata(level_check.unpack_bytes(data), mappings)
            require(meta[b"Data"][b"LevelName"] == file.parent.name.encode("ascii"), "level name changed")
            if old.is_file() and data == old.read_bytes():
                stale += 1
                require(meta[b"FML"] == previous[b"FML"], "unexpected preserved registry")
            elif candidate_check.prior_generation(old, data):
                require(name == "level.dat_old" and meta[b"FML"] == previous[b"FML"], "bad level rotation")
                rotated += 1
                require(sorted(meta[b"Forge"][b"DefaultFluidList"]) == sorted(liquids), "rotated fluid changes")
            else:
                require(meta[b"FML"] == current[b"FML"], "fresh registry differs from current shutdown")
                require(meta[b"Forge"][b"DefaultFluidList"] == liquids, "fresh fluid order differs")
            files += 1
    require(files == 626 and stale == 0, "incomplete metadata refresh")
    return dict(levels=files, unchangedLevels=stale, itemData=count, rotatedLevels=rotated,
                modCount=len(current[b"FML"][b"ModList"]))
