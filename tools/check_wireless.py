"""Verify each of the 32 synthetic one-transfer accounts and both hatches after shutdown."""
import re


def require(value, reason):
    if not value:
        raise ValueError(reason)


def check(folder, log, baseline, cold):
    from region_check import chunks
    from wireless_check import expected, validate_map  # Crucible Nut's bounded byte-layout reader

    require(folder.resolve() == folder and folder.name.startswith("nut-pack-h")
            and (folder / ".isolated").read_text() == "256" and "NutMatrix COMPLETE" in log
            and "NutMatrix FAILED" not in log and "Stopping server" in log, "isolated shutdown required")

    def readings(text):
        return [dict(re.findall(r"(\w+)=(\d+)", row))
                for row in re.findall(r"NutMatrix wireless round=[^\r\n]+", text)]

    reference = readings(baseline)
    rows = readings(log)
    require([int(r["round"]) for r in reference] == [0, 1550, 4450, 5550], "reference samples")
    if cold:
        require([int(r["round"]) for r in rows] == [0, 1500], "restart samples")
    else:
        require(rows == reference, "wireless checkpoints changed")
    last = reference[-1]
    count, transfer, accounts = 32, 32 * 128000, sum(range(1, 33))
    previous = 0
    for row in rows:
        pending, delivered, credit = (int(row[k]) for k in ("pending", "delivered", "global"))
        require(row["links"] == "32" and row["dynamo"] == last["dynamo"]
                and row["hatch"] == last["hatch"] and row["hatch"] != row["dynamo"], "changed hardware")
        require(pending + delivered + credit == transfer + accounts
                and previous <= delivered <= transfer and delivered % 128000 == 0, "EU imbalance")
        if cold or row["round"] == "5550":
            require((pending, delivered, credit) == (0, transfer, accounts), "unexpected terminal balances")
        elif row["round"] in ("0", "1550"):
            require(pending == transfer + accounts, "premature transfer")
        previous = delivered

    world = folder / "World"
    size = validate_map(world, count)  # require the exact owner -> residue map, in any order
    for d in range(16):
        region = world / ("PERSONAL_DIM_" + str(1268 + d)) / "region" / "r.0.0.mca"
        require(region.resolve() == region, "invalid region path")
        chunk, = (c for x, z, c in chunks(region) if (x, z) == (0, 0))
        tiles = [t for t in chunk[b"TileEntities"] if t[b"y"] == 165]
        index = {(t[b"x"], t[b"z"]): t for t in tiles}
        require(len(tiles) == len(index) == 4, "duplicate or missing wireless tile")
        for lane in range(4):
            machine, _, owner = expected(d, lane, 4, last)
            stored = 0 if lane % 2 == d % 2 else 128000
            tile = index[1 + 3 * lane, 1]
            require(tile[b"id"] == b"BaseMetaTileEntity" and tile[b"mID"] == machine
                    and tile[b"mOwnerUuid"] == owner and not tile[b"Inventory"]
                    and tile[b"mStoredEnergy"] == stored, "wireless owner, item or EU drift")
    return dict(links=count, buffer=transfer, globalEU=accounts, mapBytes=size)
