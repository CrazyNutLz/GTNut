"""Reconcile every source, 80 shared receivers per world and their stopped NBT."""
from pathlib import Path
import re

from check_grids import require

LINE = re.compile(r"GTNutBus d=(\d+) round=(\d+) packets=(\d+) bill=(\d+) active=(\d+) made=(\d+)"
                  r" working=(\d+) snapshot=([0-9/;]+)")


def batches(world, k):
    return 32 if world % 3 == 2 or world % 3 == 1 and k % 10 == 0 else 0


def read(log, cold):
    matches = LINE.findall(log)
    records = {}
    for d, stage, sent, cost, alive, produced, working, snapshot in matches:
        d, stage, sent, cost, alive, produced, working = map(int, (d, stage, sent, cost, alive, produced, working))
        raw = [tuple(map(int, s.split("/"))) for s in snapshot.rstrip(";").split(";")]
        require(len(raw) == 120 and 0 <= d < 72 and 1 <= stage <= 3, "bus shape")
        for steam, eu in raw[:40]:
            require(0 <= steam <= 21000 and eu >= 0, "invalid generator")
        bill = total = busy = 0
        for k, (queued, made, progress, cap, eu) in enumerate(raw[40:]):
            require(queued + made + (cap > 0) == batches(d, k) and 0 <= eu < 2080 and cap in (0, 128)
                    and 0 <= progress <= cap, "invalid load")
            total += made
            busy += cap > 0
            bill += made * 512 + progress * 4 + eu
            if cold or stage == 3:
                require(made == batches(d, k) and eu == 2048, "unsettled final load")
        require(bill == cost and busy == working and total == produced and alive == 40, "ledger difference")
        if not cold:
            require(32 * sent == cost, "packet balance")
            if stage < 3 and d % 3:
                require(0 < total < (256 if d % 3 == 1 else 2560), "not in production")
        records[d, stage] = (raw, total, working, cost, alive)
    require(len(matches) == len(records) == 216, "missing/duplicate sample")
    return records


def check(folder: Path, log: str, reference: str):
    from region_check import chunks
    require(folder.name.startswith("nut-pack-h") and folder.resolve() == folder
            and (folder / ".isolated").read_text() == "256"
            and (folder / ".matrix").read_text() == "restart"
            and "NutMatrix COMPLETE" in log and "NutMatrix FAILED" not in log
            and "Stopping server" in log, "only a stopped lab world is allowed")
    phase = (folder / ".industry15").read_text()
    require(phase in ("1", "2"), "unknown pass")
    cold = phase == "2"
    declaration = r"GTNutBus wire=(\d+) sinks=(\S+) sources=(\S+) fuel=(\d+)/(\d+)"
    (wire, sink, source, ratio, gained), = re.findall(declaration, log)
    require(re.findall(declaration, log) == re.findall(declaration, reference)
            and sink.endswith(".MTEBasicMachineWithRecipe") and source.endswith(".MTESteamTurbine")
            and int(ratio) * 3 == int(gained) * 7, "unknown machines or fuel rate")
    sample, base = read(log, cold), read(reference, False)
    for (d, stage), v in sample.items():
        require(v == base[d, 3 if cold else stage], f"bus inventory, energy or progress divergence {d}/{stage}")
    made = cost = 0
    for d in range(72):
        path = folder / "World" / ("PERSONAL_DIM_" + str(1284 + d)) / "region"
        tiles = {}
        for rx in (-1, 0):
            f = path / ("r.%d.0.mca" % rx)
            require(f.resolve() == f, "redirected region")
            for cx, cz, c in chunks(f):
                if cz == 0 and -1 <= cx <= 1:
                    for t in c[b"TileEntities"]:
                        pos = t[b"x"], t[b"y"], t[b"z"]
                        require(pos not in tiles, "duplicate tile")
                        tiles[pos] = t
        history, out, _, amount, _ = sample[d, 3]
        made += out
        cost += amount
        for j in range(40):
            x = j - 12
            g, cable = tiles[x, 188, 9], tiles[x, 188, 8]
            require(g[b"id"] == b"BaseMetaTileEntity" and g[b"mID"] == 1120 and g[b"mFacing"] == 2
                    and g[b"mFluid"][b"FluidName"] == b"steam" and not g[b"Inventory"]
                    and (g[b"mFluid"][b"Amount"], g[b"mStoredEnergy"]) == history[j], "stale shared generator")
            faces = 2 | 4 | 8 | (16 if j else 0) | (32 if j < 39 else 0)
            require(cable[b"id"] == b"BaseMetaPipeEntity" and cable[b"mID"] == int(wire)
                    and cable[b"mConnections"] == faces, "changed bus link")
            for k in range(2):
                t = tiles[x, 188 + k, 7 + k]
                count = batches(d, 2 * j + k)
                require(t[b"id"] == b"BaseMetaTileEntity" and t[b"mID"] == 261
                        and t[b"mFacing"] == 5 and t[b"mMainFacing"] == 4 and t[b"mStoredEnergy"] == 2048
                        and not t[b"mMaxProgresstime"] and not t[b"mProgresstime"]
                        and b"mOutputItem0" not in t, "stale shared receiver")
                inv = t[b"Inventory"]
                if count:
                    item, = inv
                    require(item[b"id"] == 1 and item[b"Count"] == count and item[b"IntSlot"] == 6
                            and item[b"Damage"] == 0, "wrong bus product")
                else:
                    require(not inv, "material appeared in idle machine")
    require(made == 67584 and cost == 5760 * 2048 + made * 512, "incorrect aggregate")
    return dict(buses=72, receivers=5760, generators=2880, made=made, deliveredEU=cost, packets=cost // 32)
