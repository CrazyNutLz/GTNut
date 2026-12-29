"""Offline inspection of the four LV coils in the disposable joint fixture."""
import re


def require(ok, what):
    if not ok:
        raise ValueError(what)


def verify(folder, log, patched, cold):
    import ae_check
    require(folder.resolve() == folder and folder.name.startswith("nut-pack-hP")
            and (folder / ".isolated").read_text() == "256"
            and (folder / ".industry15").read_text() == ("2" if cold else "1")
            and "NutMatrix COMPLETE" in log and "NutMatrix FAILED" not in log
            and "Stopping server" in log, "not a stopped joint fixture")
    require(not re.search(r"getTeslaDimension|Exception.*Tesla|Tesla.*Exception|GTNutTesla.*FAILED", log),
            "Tesla exception in startup or runtime")
    rows = re.findall(r"GTNutTesla tick=(-?\d+) id=16000 coils=4 nativeEdges=0 eligibleEdges=2 "
                      r"dimensions=2 unbound=(\d+) hook=(true|false)", log)
    require(rows == [(str(tick), "4" if patched and tick > 0 else "0", str(patched).lower())
                     for tick in ([220, -1] if cold else [1250, 5520, -1])], "coil hook or route changed")
    for d in (174, 175):
        tag = ae_check.snapshot(folder / "World", d)
        coils = [t for t in tag[b"TileEntities"] if t.get(b"mID") == 16000]
        require(len(coils) == 2 and {(t[b"x"], t[b"y"], t[b"z"]) for t in coils}
                == {(1, 215, 9), (5, 215, 9)}, "lost or duplicate coil")
        for t in coils:
            require(t[b"id"] == b"BaseMetaTileEntity" and t[b"mFacing"] == 5
                    and t[b"mStoredEnergy"] == t[b"mStoredSteam"] == 0 and t[b"Inventory"] == []
                    and t[b"nbtVersion"] == 509054265, "coil state mismatch")
    return dict(coils=4, checks=len(rows), unbound=sum(int(i) for _, i, _ in rows), patched=patched)
