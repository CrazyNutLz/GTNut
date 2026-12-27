"""Match every instrumented hot furnace to its stopped chunk. Synthetic data only."""
import re
from check_world import require


def tail(folder, log, cold, endurance=False):
    import level_check
    from region_check import chunks
    require((folder / ".isolated").read_text() == "256" and folder.name.startswith("nut-pack-h")
            and folder.resolve() == folder and "NutMatrix COMPLETE" in log and "Stopping server" in log,
            "not a stopped trial")
    world = folder / "World"
    _, items = level_check.parse_items(level_check.unpack(world / "level.dat"))
    pattern = (r"GTNutTail tick=(-?\d+) id=(\d+) clock=(\d+) steam=(\d+) gen=(\d+) "
               r"eu=(\d+) step=(\d+) max=(\d+) pending=(\d+) made=(\d+)")
    raw = re.findall(pattern, log)
    data = {(int(t), int(n)): tuple(map(int, state)) for t, n, *state in raw}
    hot_tick = 26400 if endurance else 6000
    times = (100, 300, 1500, -1) if cold else (hot_tick, -1)
    require(len(data) == len(raw) and set(data) == {(t, i) for t in times for i in range(1140, 1148)},
            "missing or duplicate live furnace readings")
    checked = {}
    for n in range(1140, 1148):
        site = world / ("PERSONAL_DIM_" + str(n))
        end = data[-1, n]
        clock, steam, stored, eu, step, maximum, pending, made = end
        # Bukkit getFullTime() reports DayTime. Region LastUpdate uses total Time.
        # The previous-generation deltas are checked separately for both clocks.
        level = level_check.metadata(level_check.unpack(site / "level.dat"), items)[b"Data"]
        require(clock == level[b"DayTime"], "stale dimension clock")
        if cold:
            require(end[1:] == (7210, 3072, 2068, 0, 0, 0, 1), "incomplete hot recipe after restart")
            require(data[300, n][1:] == end[1:] == data[1500, n][1:], "continued output or consumption")
        else:
            t0, _, _, _, initial, cap, _, _ = data[hot_tick, n]
            require(cap == maximum == 128 and 0 < initial <= step < 128 and step - initial == clock - t0,
                    "tick drift before shutdown")
            require(made == pending == 0, "premature output")
        produced, remainder = divmod(3 * (21000 - steam), 7)
        packets, extra = divmod(produced - stored, 33)
        require(not remainder and not extra and packets > 0 and packets * 30 == eu + 4 * step + 512 * made,
                "unaccounted energy at shutdown")
        tiles = {}
        for cx, cz, c in chunks(site / "region" / "r.0.0.mca"):
            if cz == 0 and cx in (0, 1):
                require(c[b"LastUpdate"] == level[b"Time"], "stale stopped chunks")
                for tile in c[b"TileEntities"]:
                    pos = tile[b"x"], tile[b"y"], tile[b"z"]
                    require(pos not in tiles, "duplicate tile")
                    tiles[pos] = tile
        gen, a, b, load = [tiles[x, 247, 5] for x in range(14, 18)]
        require(gen[b"mID"] == 1120 and gen[b"mFacing"] == 5 and not gen[b"Inventory"]
                and gen[b"mStoredEnergy"] == stored and gen[b"mFluid"][b"Amount"] == steam
                and gen[b"mFluid"][b"FluidName"] == b"steam", "hot generator not saved")
        require(all(x[b"mID"] == 1246 and x[b"mConnections"] == 48 for x in (a, b)), "hot cable changed")
        require(load[b"mID"] == 261 and (load[b"mMainFacing"], load[b"mFacing"]) == (2, 3)
                and not load[b"Inventory"] and load[b"mStoredEnergy"] == eu
                and load[b"mProgresstime"] == step and load[b"mMaxProgresstime"] == maximum,
                "hot machine state not saved")
        for side in (1, -1):
            hopper = tiles[17, 247 + side, 5]
            require(hopper[b"id"] == b"Hopper" and not hopper[b"Items"], "extra hopper items")
        chest = tiles[17, 245, 5]
        require(chest[b"id"] == b"Chest" and len(chest[b"Items"]) == made, "wrong hot output")
        if cold:
            require(b"mOutputItem0" not in load, "duplicate item after restart")
            item, = chest[b"Items"]
        else:
            item = load[b"mOutputItem0"]
        require(item[b"id"] == 1 and item[b"Count"] == 1 and item[b"Damage"] == 0, "wrong stone")
        checked[n] = end
    return checked
