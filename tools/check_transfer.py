"""Read-only ME cold transfer audit for the independent test worlds of probe_transfer.py."""
import re

from check_grids import require

IDLE = 87.34375
POWER = 16_000_000
TOTAL = 66_978_048


def delivery(grid, moved):
    return sum(min(moved, 131072 - 4 * grid - p) for p in range(4))


def budget(grid, moved, age):
    return POWER - IDLE * age - 10 * delivery(grid, moved)


def order(log, second):
    rows = re.findall(r"GTNutOrder tick=(\d+) energyFirst=(\d+) portsFirst=(\d+) pathFirst=(\d+) "
                      r"idle=([\d.]+) channel=([\d.]+) offset=(\d+)", log)
    expected = [(100, 32), (100, 0)] if second else [(510, 32)]
    expected.extend((t, 16 if second else 0) for t in (840, 842, 844))
    require([(int(t), int(d)) for t, *_, d in rows] == expected, "cache order coverage")
    variants = {tuple(map(int, row[1:4])) for row in rows}
    require(len(variants) == 1, "ME grid orders vary, check per network")
    energy, ports, path = variants.pop()
    require({energy, ports} == {0, 128} and path in (0, 128), "inconsistent cache order")
    require(all(float(idle) * 10 == IDLE and float(channel) * 10 == 2.34375
                for *_, idle, channel, d in rows), "ME idle or channel cost")
    start = 841 if energy else 842
    early = re.findall(r"GTNutStart tick=(\d+) active=(\d+) min=([0-9.E+]+) max=([0-9.E+]+)", log)
    require(len(early) == 4, "missing activation")
    for t, (tick, count, lo, hi) in enumerate(early, 841):
        require(int(tick) == t and int(count) == (0 if t == 841 else 512), "activation changed")
        value = budget(0, max(0, t - start) * 256, t - 810)
        require(float(lo) == float(hi) == value, "first draw does not match cache order")
    return start, (0 if path else 2.34375)


def readings(log, event):
    rows = re.findall(r"NutProbe " + event + r" index=(\d+) clock=(\d+) energy=([0-9.,E+]+)", log)
    grouped = {}
    for d, clock, raw in rows:
        values = list(map(float, raw.split(",")))
        target = grouped.setdefault(int(clock), {})
        require(int(d) not in target and len(values) == 8, "duplicate or incomplete event")
        target[int(d)] = values
    result = {}
    for clock, table in grouped.items():
        require(set(table) == set(range(16)), "missing ME world " + event)
        result[clock] = [v for d in range(16) for v in table[d]]
    return result


def amounts(log, group, when, moved, charge):
    pattern = (r"NutMatrix " + group + r" ae round=\d+ grids=128 delivered=(\d+) finished=(\d+) charge=([0-9.E+]+)"
               r" ports=4 items=([\d,]+) tick=(\d+)")
    rows = re.findall(pattern, log)
    require([int(r[-1]) for r in rows] == when, "missing progress " + group)
    for total, done, energy, ports, tick in rows:
        t = int(tick)
        counts = [min(moved(t), 131072 - k) for k in range(512)]
        require(int(total) == sum(counts) and int(done) == sum(v == 131072 - k for k, v in enumerate(counts))
                and list(map(int, ports.split(","))) == [sum(counts[j::4]) for j in range(4)],
                "transfer or result " + group + " at " + tick)
        require(float(energy) == sum(charge(k, t) for k in range(128)), "budget " + group + " at " + tick)


def partial(tag, ids, d, moved):
    import ae_check as ae
    require(0 < moved < 131072 - 511, "expected an in-flight stop")
    tiles = {(t[b"x"], t[b"y"], t[b"z"]): t for t in tag[b"TileEntities"]}
    require(len(tiles) == len(tag[b"TileEntities"]), "duplicate ME block")
    sections = ae.sections(tag[b"Sections"])
    values = []
    for j in range(8):
        points = ae.network(j, 4)
        for k, pos in enumerate(points):
            kind = min(2, k)
            require(ae.block(sections, *pos)[0] == ids.blocks[kind]
                    and tiles[pos][b"id"] == (ids.power_tile, b"BlockDrive", b"BlockIOPort")[kind], "wrong block")
        values.append(tiles[points[0]][b"internalCurrentPower"])
        drive = tiles[points[1]]
        contents = drive[b"inv"][b"item0"][b"tag"]
        ae.cell(drive, 10, 0, ids.item, contents)
        require(contents[b"it"] == 4 and contents[b"ic"] == moved * 4 and len(contents) == 10, "drive totals")
        require({contents[b"#%d" % n][b"id"] for n in range(4)} == set(ae.KINDS), "drive kinds")
        for i, pos in enumerate(points[2:]):
            port = tiles[pos]
            left = 131072 - 32 * d - 4 * j - i - moved
            def stack(item, amount):
                return {b"Craft": 0, b"Cnt": amount, b"id": item, b"Count": 0, b"Damage": 0, b"Req": 0}
            actual = contents[b"#%d" % i]
            require(actual == stack(actual[b"id"], moved) and contents[b"@%d" % i] == moved, "partial drive")
            stored = {b"ic": left, b"it": 1, b"#0": stack(ae.KINDS[i], left), b"@0": left}
            cell = ae.cell(port, 12, 0, ids.item, stored)
            require(port[b"cells"] == {b"#0": cell} and not any(port[b"moveQueue"])
                    and port[b"OPERATION_MODE"] == port[b"FULLNESS_MODE"] == b"EMPTY", "partial input")
    return values


def snapshot(folder, offset, event, log, moved=None):
    import ae_check as ae
    world = folder / "World"
    require(folder.resolve() == folder and folder.name.startswith("nut-pack-hPM")
            and (folder / ".isolated").read_text() == "256", "not a transfer fixture")
    ids = ae.registry(world, False)
    rows = readings(log, event)
    require(len(rows) == 1, "missing final readings")
    clock, saved = next(iter(rows.items()))
    for d in range(16):
        chunk = ae.snapshot(world, d + offset)
        actual = (partial(chunk, ids, d, moved) if moved is not None
                  else ae.check_chunk(chunk, ids, d, 8, 131072, 4))
        require(clock == chunk[b"LastUpdate"] and actual == saved[d * 8:d * 8 + 8], "stale ME state")
    return clock, saved


def check(folder, log, parent=None):
    second = parent is not None
    first, correction = order(log, second)
    phase = "2" if second else "1"
    require((folder / ".industry15").read_text() == phase and "NutMatrix FAILED" not in log
            and log.count("NutMatrix COMPLETE inFlight=" + ("false" if second else "true") + " pass=" + phase) == 1
            and "Stopping server" in log, "not a clean transfer test")
    origin = parent["clock"] if second else 3289
    prefix = "aeFresh" if second else "ae"
    when = [850, 1100, 1200] + ([1550] if second else [])

    def moved(t):
        return (t - first) * 256

    def charge(k, t):
        return budget(k, moved(t), t - 810)

    def confirm(event, times, price, before_world=False):
        readings_by_time = readings(log, event)
        # Scheduler callbacks observe the preceding world clock. WorldSaveEvent
        # is after that world's tick, but still ahead of the ME server-end update.
        timestamp = origin - int(before_world)
        require(sorted(readings_by_time) == [timestamp + t for t in times], event + " time")
        for t in times:
            require(readings_by_time[timestamp + t] == [price(k, t) for k in range(128)], event + " balance " + str(t))

    amounts(log, "fresh", when, moved, charge)
    confirm(prefix + "Stored", [1200] + ([1600] if second else []), charge)
    rows = readings(log, prefix + "Stopping")
    require(len(rows) == 1, "missing shutdown event")
    clock, final = next(iter(rows.items()))
    elapsed = clock - origin
    require(0 <= elapsed - (1600 if second else 1200) < 100, "unexpected stop latency")
    confirm(prefix + "Stopping", [elapsed], lambda k, t: charge(k, t + 1))
    done = moved(elapsed + 1)
    snapshot(folder, 16 if second else 0, prefix + "Stopping", log, None if second else done)
    require(sum(delivery(k, 131072) for k in range(128)) == TOTAL, "fixture budget")

    def finished(t):
        return 131072

    if not second:
        def settled(k, t):
            return budget(k, (t - first + 350) * 256, t - 460)

        amounts(log, "idle", [1100], finished, settled)
        confirm("aeIdleStored", [800, 1200], settled)
        confirm("aeIdleStopping", [elapsed], lambda k, t: settled(k, t + 1))
        _, idle = snapshot(folder, 32, "aeIdleStopping", log)
        return dict(clock=clock, first=first, moved=done, total=512 * done, left=TOTAL - 512 * done,
                    final=final, idle=idle, pathBeforeEnergy=correction == 0)

    # Recovery starts with the exact charge in the last committed chunks.
    # Channel costs apply from the first energy update that follows path construction.
    require(readings(log, "aeLoaded") == {origin: parent["final"]}
            and readings(log, "aeIdleLoaded") == {origin: parent["idle"]}, "ME charge changed at load")
    already = parent["moved"]

    # A new EnergyGridCache has hasPower=true, publicHasPower=false and
    # ticksSinceHasPowerChange=900. The cold cohort has energy from its
    # first update. It never crosses from empty to powered at tick 810.
    # This particular cold observation ran the port manager before energy,
    # with path cost established before the first idle debit. Fail closed
    # for any unobserved cold ordering. Sample t precedes update t.
    require(first == 842 and correction == 0, "unverified cold cache ordering")

    def resume(t):
        return already + max(0, t - 2) * 256

    def rest(k, t):
        return parent["idle"][k] - IDLE * (t - 1)

    def restored(k, t):
        return (parent["final"][k] - IDLE * (t - 1)
                - 10 * (delivery(k, resume(t)) - 4 * already))

    for age in (1, 2, 3, 4, 5, 30, 32, 35, 40):
        confirm("aeBoot" + str(age), [age], restored, True)
        confirm("aeIdleBoot" + str(age), [age], rest, True)
    amounts(log, "restored", [100, 360, 700, 1550], resume, restored)
    amounts(log, "idle", [100], finished, rest)
    for group, price, offset in (("ae", restored, 0), ("aeIdle", rest, 32)):
        confirm(group + "Stored", [400, 800, 1200, 1600], price)
        confirm(group + "Stopping", [elapsed], lambda k, t: price(k, t + 1))
        snapshot(folder, offset, group + "Stopping", log)
    return dict(clock=clock, first=first, loaded=parent["total"], after=parent["left"],
                total=TOTAL, startupCredit=correction, fresh=TOTAL, fromDiskCells=256)
