"""Additional shutdown checks for the isolated Industry15 probe. No server process, no writes."""
from pathlib import Path
import re


def require(test, message):
    if not test:
        raise ValueError(message)


def check(folder: Path, log: str, reference: str):
    import region_check  # from the Crucible Nut synthetic test kit

    require(folder.resolve() == folder and folder.name.startswith("nut-pack-h")
            and (folder / ".isolated").read_text() == "256"
            and (folder / ".matrix").read_text() == "restart"
            and "NutMatrix FAILED" not in log and "NutMatrix COMPLETE" in log
            and "Stopping server" in log, "an isolated, stopped test is required")
    cold = (folder / ".industry15").read_text()
    require(cold in ("1", "2"), "not the expected industry test")
    pattern = r"GTNutGrid tick=(\d+) group=(\d+) ([^\r\n]+)"

    def observations(s):
        rows = re.findall(pattern, s)
        result = {(int(t), int(g)): value for t, g, value in rows}
        require(len(rows) == len(result), "duplicate readings")
        return result

    base = observations(reference)
    trial = observations(log)
    require(len(base) == 21 and reference.count("GTNutGrid ordinary=1V") == 4,
            "incomplete reference")
    if cold == "1":
        require(log.count("GTNutGrid ordinary=1V") == 4, "ordinary cable path")
        require(trial == base, "per-source packets, charge, steam or progress differ from control")
        require("packets=0 " in trial[890, 1], "disconnected power")
        require(all("sinks=%dV,%dC" % (width, width) in trial[1500, group]
                    for group, width in enumerate((1, 2, 2, 3))), "consumer fanout")
    else:
        require(len(trial) == 12, "incomplete cold restart")
        for (tick, group), state in trial.items():
            require(tick in {1050, 1250, 1500}
                    and state.split(" sinks=")[0] == base[5600, group].split(" sinks=")[0],
                    "reload changed energy or output")

    path = folder / "World" / "PERSONAL_DIM_1120" / "region" / "r.0.0.mca"
    require(path.resolve() == path, "unexpected region link")
    tiles = {}
    for cx, cz, chunk in region_check.chunks(path):
        if cz == 0 and cx in (0, 1):
            for tile in chunk[b"TileEntities"]:
                pos = tile[b"x"], tile[b"y"], tile[b"z"]
                require(pos not in tiles, "duplicate tile")
                tiles[pos] = tile
    twin = set()
    for g, n in enumerate((1, 2, 2, 3)):
        y = 221 + 6 * g
        expected = base[5600, g]
        generators = re.findall(r"gen=(\d+)/(\d+)/(\d+)", expected)
        require(len(generators) == 1 + (g >= 2), "wrong source count")
        packets = 0
        for i, (steam, eu, debit) in enumerate(generators):
            gen = tiles[14 + i, y, 5 - i]
            fuel = gen[b"mFluid"]
            require(gen[b"id"] == b"BaseMetaTileEntity" and gen[b"mID"] == 1120
                    and gen[b"mFacing"] == (5 if i == 0 else 3) and not gen[b"Inventory"]
                    and gen[b"mStoredEnergy"] == int(eu) == 3072
                    and fuel[b"FluidName"] == b"steam" and fuel[b"Amount"] == int(steam)
                    and (21000 - int(steam)) * 3 == 7 * (int(eu) + int(debit) * 33),
                    "saved generator state")
            packets += int(debit)
        require(packets == n * 86, "packet count")
        for i, mask in enumerate((48 + 4 * (g >= 2), 48 + 8 * (n >= 2) + 4 * (n == 3))):
            wire = tiles[15 + i, y, 5]
            require(wire[b"id"] == b"BaseMetaPipeEntity" and wire[b"mConnections"] == mask,
                    "wire connection")
            if g >= 2:
                twin.add(wire[b"mID"])
            else:
                require(wire[b"mID"] == 1246, "unexpected single wire")
        for x, z in ((17, 5), (16, 6), (16, 4))[:n]:
            load = tiles[x, y, z]
            require(load[b"id"] == b"BaseMetaTileEntity" and load[b"mID"] == 261
                    and (load[b"mMainFacing"], load[b"mFacing"]) == ((2, 3) if x == 17 else (4, 5))
                    and load[b"mStoredEnergy"] == 2068 and not load[b"Inventory"]
                    and not load[b"mMaxProgresstime"] and not load[b"mProgresstime"]
                    and b"mOutputItem0" not in load, "saved receiver state")
            require(2068 + 512 == 86 * (32 - 2), "EU conservation")
            for direction in (1, -1):
                hopper = tiles[x, y + direction, z]
                require(hopper[b"id"] == b"Hopper" and not hopper[b"Items"], "leftover input/output")
            chest = tiles[x, y - 2, z]
            stone, = chest[b"Items"]
            require(chest[b"id"] == b"Chest" and stone[b"id"] == 1 and stone[b"Count"] == 1
                    and stone[b"Slot"] == 0 and stone[b"Damage"] == 0, "unexpected product")
    require(twin == {1247}, "twin cable mismatch")
    return {"generators": 6, "loads": 8, "totalPackets": 688, "doubleCable": twin.pop(), "readings": len(trial)}
