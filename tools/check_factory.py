"""Verify the synthetic IV compressor batches, external feed and per-machine cold snapshots."""
from pathlib import Path
import re
import statistics as stat
from check_grids import require

SETUP = re.compile(r"GTNutFactory id=(\d+) recipe=(\d+)\.(\d+)x4-(\d+)\.(\d+)x3 slots=(\d+)/(\d+) backend=(\S+)")
STAGE = re.compile(r"GTNutIV d=(\d+) round=(\d+) ticks=(\d+) eut=(\d+) snapshot=([0-9/;]+)")
STEADY = re.compile(STAGE.pattern.replace('GTNutIV', 'GTNutSteady'))


def batches(log, cold, endurance=False):
    samples = {}
    rows = (STEADY if endurance else STAGE).findall(log)
    last = 16 if endurance else 3
    require(len(rows) == last * 16, "missing IV batches")
    billing = set()
    for d, r, duration, rate, payload in rows:
        d, r, duration, rate = map(int, (d, r, duration, rate))
        group = tuple(tuple(map(int, parts.split("/"))) for parts in payload.rstrip(";").split(";"))
        require(0 <= d < 16 and 1 <= r <= last and len(group) == 128 and (d, r) not in samples, "bad IV segment")
        billing.add((duration, rate))
        for fed, removed, queued, held, limit, at, eut, paid, left in group:
            require(0 <= left <= 524288 and (removed + held) % 3 == 0 and 0 <= held <= 64, "IV item/energy range")
            if cold:
                require(fed == removed == paid == 0, "unexpected supply during cold read")
            else:
                done = (removed + held) // 3
                require(done > 0 and fed == queued + 4 * (done + (limit > 0)), "IV material")
                require(duration > 0 and rate > 0 and (not limit or limit == duration and rate == eut and at < limit),
                        "IV timing")
                require((duration * done + at) * rate == paid - left, "IV consumption")
            if cold or r == last:
                require(queued == limit == at == 0 and held > 0, "IV not settled")
        samples[d, r] = group
    require(len(billing) == 1, "different IV processing rates")
    return samples, next(iter(billing))


def wide(log, reference):
    for regex in [r"GTNutWide pool=\d+ keys=[^\r\n]+", r"GTNutWide width=\d+ results=\d+ order=[^\r\n]*"]:
        rows = re.findall(regex, log)
        require(rows and rows == re.findall(regex, reference), "wide inputs or returned recipe order changed")
    widths = {}
    for n, trace in re.findall(r"GTNutWide width=(\d+) ns=\[([0-9, ]+)\]", log):
        a = [int(t) for t in trace.split(",")]
        require(len(a) == 96 and min(a) > 0 and n not in widths, "bad assembly timing")
        widths[n] = [round(k / 1000, 3) for k in (stat.median(a), stat.mean(a), sorted(a)[91], max(a))]
    require(set(widths) == {"16", "64", "128", "256"}, "incomplete assembly timing")
    return widths


def check(folder: Path, log: str, reference: str, hooks, endurance=False):
    from region_check import chunks
    require(folder.name.startswith("nut-pack-hP") and folder.resolve() == folder
            and (folder / ".isolated").read_text() == "256"
            and (folder / ".matrix").read_text() == "restart"
            and "NutMatrix COMPLETE" in log and "NutMatrix FAILED" not in log
            and "Stopping server" in log, "need a clean stopped factory trial")
    phase = (folder / ".industry15").read_text()
    require(phase in ("1", "2"), "unknown pass")
    cold = phase == "2"
    setup, = SETUP.findall(log)
    require(SETUP.findall(reference) == [setup] and setup[-1] == "gregtech.api.recipe.RecipeMapBackend",
            "wrong IV machine, recipe or backend")
    require(re.findall(r"GTNutFactory hooks=(\d+)", log) == [hooks], "unexpected recipe hook selection")
    machine, _, _, item, damage, _, slot = map(int, setup[:-1])
    sample, cost = batches(log, cold)
    original, orig_cost = batches(reference, False)
    if not cold:
        require(sample == original and cost == orig_cost, "IV per-machine timing, work, inputs or energy changed")
    if endurance:
        require(not cold and cost == (6, 512), "unexpected endurance recipe")
        steady, extra_cost = batches(log, False, True)
        other, ref_cost = batches(reference, False, True)
        require(extra_cost == ref_cost == cost and steady == other, "IV sustained production mismatch")
        for d in range(16):
            previous = original[d, 3]
            for r in range(1, 17):
                for before, after in zip(previous, steady[d, r]):
                    require(after[0] > before[0] and after[1] > before[1] and after[7] > before[7],
                            "no IV refill, extraction or charge")
                previous = steady[d, r]
        original = other
    made = spent = supplied = 0
    for d in range(16):
        path = folder / "World" / ("PERSONAL_DIM_" + str(1268 + d)) / "region" / "r.0.0.mca"
        require(path.is_file() and path.resolve() == path, "invalid IV region")
        chunk, = (c for x, z, c in chunks(path) if x == z == 0)
        tiles = {(t[b"x"], t[b"z"]): t for t in chunk[b"TileEntities"] if t[b"y"] == 182}
        for k, expected in enumerate(original[d, 16 if endurance else 3]):
            fed, removed, queued, held, limit, at, eut, paid, left = expected
            if cold:
                for r in (1, 2, 3):
                    s = sample[d, r][k]
                    require(s[3] == held and s[-1] == left, "cold IV inventory/energy mismatch")
            made += held + removed
            spent += paid - left
            supplied += fed
            t = tiles[k & 15, k >> 4]
            require(t[b"id"] == b"BaseMetaTileEntity" and t[b"mID"] == machine
                    and t[b"mFacing"] == 5 and t[b"mMainFacing"] == 4 and t[b"mStoredEnergy"] == left
                    and not t[b"mMaxProgresstime"] and not t[b"mProgresstime"]
                    and b"mOutputItem0" not in t, "stale IV NBT")
            product, = t[b"Inventory"]
            require((product[b"id"], product[b"Damage"], product[b"Count"], product[b"IntSlot"]) ==
                    (item, damage, held, slot), "IV product NBT")
    return dict(machines=2048, duration=orig_cost[0], rate=orig_cost[1], supplied=supplied,
                made=made, consumedEU=spent, wide_us={} if cold else wide(log, reference))
