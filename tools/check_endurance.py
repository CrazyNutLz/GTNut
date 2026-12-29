"""Audit fresh endurance cases only. Uses the 1.5 synthetic storage and region readers on PYTHONPATH."""
import re
from check_grids import require


def audit_line(index, position):
    x, y, z = position
    source, first, second, oven = (index[x + k, y, z] for k in range(4))
    require(source[b"id"] == b"BaseMetaTileEntity" and source[b"mID"] == 1120 and source[b"mFacing"] == 5
            and source[b"mStoredEnergy"] == 3072 and not source[b"Inventory"]
            and source[b"mFluid"][b"FluidName"] == b"steam" and source[b"mFluid"][b"Amount"] == 3283,
            "turbine state after repeated production")
    for wire in (first, second):
        require(wire[b"id"] == b"BaseMetaPipeEntity" and wire[b"mID"] == 1246 and wire[b"mConnections"] == 48,
                "cable state after repeated production")
    packets = (152 * 512 + 2048 + 29) // 30
    require(oven[b"id"] == b"BaseMetaTileEntity" and oven[b"mID"] == 261
            and (oven[b"mMainFacing"], oven[b"mFacing"]) == (2, 3)
            and oven[b"mStoredEnergy"] == 30 * packets - 152 * 512
            and not oven[b"Inventory"] and not oven[b"mMaxProgresstime"] and not oven[b"mProgresstime"]
            and b"mOutputItem0" not in oven, "LV furnace state")
    for step in (1, -1):
        hopper = index[x + 3, y + step, z]
        require(hopper[b"id"] == b"Hopper" and not hopper[b"Items"], "LV hopper state")
    chest = index[x + 3, y - 2, z]
    require(chest[b"id"] == b"Chest" and sorted((i[b"Slot"], i[b"id"], i[b"Damage"], i[b"Count"])
            for i in chest[b"Items"]) == [(0, 1, 0, 64), (1, 1, 0, 64), (2, 1, 0, 24)],
            "LV output stacks")


class Snapshot:
    def __init__(self):
        self.tiles = {}

    def observe(self, dimension, x, z, chunk):
        for t in chunk[b"TileEntities"]:
            self.tiles[t[b"x"], t[b"y"], t[b"z"]] = t

    def controller(self):
        t = self.tiles[8, 201, 8]
        require(t[b"id"] == b"BaseMetaTileEntity" and t[b"mID"] == 140
                and not t[b"mMaxProgresstime"] and not t[b"mProgresstime"]
                and not any(k.startswith(b"mOutputItem") for k in t), "blast controller not settled")
        # The exact two pending stacks of the short reference recipe, now in output slots.
        require(sorted((i[b"IntSlot"], i[b"id"], i[b"Damage"], i[b"Count"]) for i in t[b"Inventory"])
                == [(3, 7639, 11305, 1), (5, 7639, 2816, 1)], "blast recipe outputs")


def levels_after_install(seed, world, version):
    import check_world
    import level_check
    # The core-only raw comparator expects the same mod set in every file.
    # Validate the one allowed versioned change against the seed, then check
    # all 512 active/previous records against the current authoritative lists.
    prior = None
    if isinstance(version, dict):
        prior = {b"gtnut": b"1.0.0-rc.5"}
    else:
        require(version in (None, "1.0.0-rc.2", "1.0.0-rc.4", "1.0.0-rc.5"), "unknown test candidate")
    check_world.all_levels(seed, seed, world, version, prior)
    worlds = [f"PERSONAL_DIM_{d}" for d in range(1100, 1356)]
    levels = [world / d / name for d in worlds for name in ("level.dat", "level.dat_old")]
    current = world / "level.dat"
    level_check.compare(current, levels, current)
    for name in worlds:
        require((world / name / "uid.dat").read_bytes() == (seed / name / "uid.dat").read_bytes()
                and (world / name / "personalspace_metadata.cfg").is_file(), "changed private dimension")
    return len(levels)


def verify(folder, seed, log, version=None):
    import ae_check
    import candidate_check
    import industry15_check
    import matrix_storage
    import check_ae_budget
    require(folder.resolve() == folder and folder.name.startswith("nut-pack-hPL") and
            (folder / ".isolated").read_text() == "256" and (folder / ".industry15").read_text() == "1",
            "expected an isolated fresh endurance run")
    require("NutMatrix FAILED" not in log and "Stopping server" in log and log.count("NutMatrix COMPLETE") == 1
            and "NutMatrix INITIAL worlds=256 lines=17280 output=552960 mid=172800" in log
            and "GTNutEndurance worlds=256 initial=552960 finished=2626560 blast=168 rounds=15" in log
            and "NutMatrix COMPLETE worlds=256 lines=17280 output=2626560 tick=26400" in log,
            "incomplete endurance case")
    require(re.findall(r"GTNutCycle step=(\d+) planned=(\d+)", log)
            == [(str(n), str(32 + 8 * n)) for n in range(1, 16)], "missing replenishment cycle")
    import level_check
    import check_world
    _, mappings = level_check.parse_items(level_check.unpack(seed / "World/level.dat"))
    times = {check_world.load(seed / "World" / f"PERSONAL_DIM_{1100 + d}", mappings)[b"Data"][b"Time"]
             for d in range(16)}
    require(len(times) == 1, "different seed clocks")
    seed_clock, = times
    first = check_ae_budget.check(log, observe=True, endurance=True, seed_clock=seed_clock)
    world = folder / "World"
    require(not list(world.rglob("level.dat_new")), "unfinished level rotation")
    levels = levels_after_install(seed / "World", world, version)
    chunks = lines = 0
    for d in range(256):
        snapshot = Snapshot()
        chunks += matrix_storage.dimension(world / ("PERSONAL_DIM_" + str(d + 1100)), 152, snapshot, lanes=0)
        if d < 168:
            for i in range(360 if d < 8 else 90):
                audit_line(snapshot.tiles, industry15_check.position(i, True))
                lines += 1
            snapshot.controller()
    require(lines == 17280 and chunks == 2304, "industrial coverage")
    ids = ae_check.registry(world, False)
    final = candidate_check.final_readings(log)
    for d in range(16):
        tag = ae_check.snapshot(world, d)
        values = ae_check.check_chunk(tag, ids, d, 8, 131072, 4)
        require(final[d] == (tag[b"LastUpdate"], values), "AE shutdown mismatch")
        for j, actual in enumerate(values):
            units = 4 * 131072 - 16 * (8 * d + j) - 6
            # Unlike a world-save callback, plugin disable observes the completed
            # server-end AE tick. Account for that final idle debit as well.
            require(actual == 16000000 - 10 * units - (tag[b"LastUpdate"] - seed_clock - 810 + 1) * 87.34375,
                    "AE stop charge")
    return dict(levels=levels, chunks=chunks, lines=lines, blast=168, first=first, made=lines * 152)
