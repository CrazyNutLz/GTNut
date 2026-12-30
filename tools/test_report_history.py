"""Synthetic two-boot and rotated log regression. No server access."""
import contextlib
import csv
import io
from pathlib import Path
from tempfile import TemporaryDirectory

from report_history import RUN, TICK, STALL, SAMPLE, collect, report, summarize, category, quiet_tail_ms, stall_paths


def write(path, columns, *rows):
    with path.open("w", encoding="ascii", newline="") as stream:
        out = csv.writer(stream)
        out.writerow(columns)
        out.writerows(rows)


def tick(jvm, i, ordinary=10, delay=2):
    return [jvm+50000+i*60000, 50000+i*60000+delay, i, 1200, 1200-int(i==1), 60000, 20,
            (1199*ordinary+500)/1200, 20, 25, 500, 510, 1, 1, 0, 1, 500, 500,
            1 << 28, 1 << 29, 1 << 30, i, 9*i, 0]


def reject(root):
    try:
        collect(root)
        raise AssertionError("should reject invalid history")
    except (ValueError, csv.Error, UnicodeError):
        pass


def offset_cases():
    with TemporaryDirectory() as tmp:
        root = Path(tmp).resolve()
        core, mod = root / "CrucibleNut", root / "GTNut"
        core.mkdir()
        mod.mkdir()
        a = 1000000
        mark = ["1.3.0-rc.1", a, a+48000, "history", 31, 1200, "true", "true", 10]
        write(mod/"runs-v1.csv", RUN, mark)

        def windows(*offsets):
            return [tick(a, i, delay=x) for i, x in enumerate(offsets, 1)]

        def anonymous(*records):
            write(core/"ticks-0.csv", TICK, *records)
            groups, _, unused = collect(root)
            assert unused >= 1 and all(g["mark"] is None for g in groups.values())

        for delays in ((2012, 2011, 2014), (4960, 4962, 4959), (6000, 6000, 6000),
                       (1999, 2001, 2000), (2030, 2280, 2031)):
            data = windows(*delays)
            write(core/"ticks-0.csv", TICK, *reversed(data))
            result = collect(root, skip=1, through=2)
            groups, missed, unused = result
            assert len(groups) == 1 and not unused and not missed
            group = groups[a+48000]
            assert group["estimated_offset"] == (min(delays), max(delays))
            assert [r["window"] for r in group["ticks"]] == [2]
            stream = io.StringIO()
            with contextlib.redirect_stdout(stream):
                report(result)
            assert "估计关联" in stream.getvalue()
        for values in ((6001, 6001, 6001), (-2100, -2100, -2100), (2100, 2351, 2100), (2050, 2050)):
            anonymous(*windows(*values))
        normal = windows(3000, 3001, 3002, 3001)
        anonymous(normal[0], *normal[2:])
        for col, value in (("droppedWindows", 1), ("spanMs", 58250)):
            rows = windows(3000, 3001, 3002)
            rows[1][TICK.index(col)] = value
            anonymous(*rows)
        for pos, value in ((RUN.index("tickReport"), 1000), (RUN.index("tickHistory"), "false"),
                           (RUN.index("sessionMs"), a + 50001)):
            bad = mark.copy()
            bad[pos] = value
            write(mod/"runs-v1.csv", RUN, bad)
            anonymous(*normal)
        for shift in (15, 6000, 140000):
            second = [mark[0], a+shift, a+48000+shift, *mark[3:]]
            write(mod/"runs-v1.csv", RUN, mark, second)
            anonymous(*normal)
        write(mod/"runs-v1.csv", RUN, mark)
        write(core/"ticks-0.csv", TICK, *windows(2000, 2000, 2000))
        assert "estimated_offset" not in collect(root)[0][a+48000]
        # The larger interval for boot origins must not admit an observer
        # event 2001 ms after its window, even inside an estimated group.
        write(core/"ticks-0.csv", TICK, *normal)
        late = [normal[0][0]+2001, a+50000, 1199, 1199, "worlds", 50000, "RUNNABLE", "-",
                1234, 3, 1, 1, 0, "secret"]
        write(core/"samples-0.csv", SAMPLE, late)
        groups, missed, _ = collect(root)
        assert missed == {"samples": 1} and not groups[a+48000]["samples"]
    row = dict(kind="stack", id=123, frames="li.cil.oc.common.SaveHandler$#load:91")
    assert stall_paths([row, row, dict(row, id=124, frames="li.cil.oc.common.SaveHandler$#loadNBT:70"),
                        dict(row, id=125, frames="li.cil.oc.common.SaveHandler$#save:1")]) == {"OC 状态读回": 2}
    print("PASS one-sided boot offset, consistency, ambiguity, observer bounds and OC stack classification")


def test():
    with TemporaryDirectory() as folder:
        root = Path(folder).resolve()
        core, mod = root / "CrucibleNut", root / "GTNut"
        core.mkdir()
        mod.mkdir()
        a, b = 1000000, 2000000
        boot = ["1.0.0-rc.5", a, a+48000, "history", 31, 1200, "true", "true", 10]
        write(mod/"runs-v1.2.csv", RUN, boot)
        write(mod/"runs-v1.csv", RUN, ["1.1.0-rc.1", b, b+49000, "detail", 31, 1200, "true", "true", 10])
        write(core/"ticks-7.csv", TICK, tick(a, 1), tick(a, 2, 20, delay=380))
        write(core/"ticks-0.csv", TICK, tick(a, 4, 15), tick(b, 1, 12))
        raw = [a+65000, a+50000, 300, 300, "worlds", 50000, "RUNNABLE", "-",
               1234, 3, 1, 1, 0, "io.github.crazynutlz.gtnut.EnergyTargets#send:44|secret"]
        write(core/"samples-2.csv", SAMPLE, raw,
              [b+66000, b+50000, *raw[2:-1], "appeng.me.Grid#tick:21|secret"],
              [b+66000, b+50000, 1800, 1800, *raw[4:]])
        def event(kind):
            d = dict(epochMs=a+110000, runMs=a+50000, id=1200, tick=1200, kind=kind,
                     elapsedNs=500000000, phase="save", frames="secret")
            return [d.get(k, 0) for k in STALL]
        tail = event("end")
        tail[:4] = [a+291000, a+50000, 4801, 4801]
        moving = event("stack")
        moving[5:8] = [423067500, "-", -1]
        moving[-1] = "gregtech.api.util.GTChunkAssociatedData#save:5|java.util.concurrent.CompletableFuture#get:12"
        fixed = event("stack")
        fixed[-1] = moving[-1]
        write(core/"stalls-0.csv", STALL, event("ready"), fixed, moving, event("end"), tail)
        write(mod/"runs-v1.2.csv", RUN, ["1.2.0-rc.1", *boot[1:]])
        assert collect(root)[0][a+48000]["mark"]["version"] == "1.2.0-rc.1"
        write(mod/"runs-v1.2.csv", RUN, ["1.3.0-rc.1", *boot[1:]])
        assert collect(root)[0][a+48000]["mark"]["version"] == "1.3.0-rc.1"
        write(mod/"runs-v1.2.csv", RUN, ["1.4.0-rc.1", *boot[1:]])
        reject(root)
        write(mod/"runs-v1.2.csv", RUN, boot)
        result = collect(root)
        groups, unmatched, missing = result
        assert len(groups) == 2 and unmatched == {"samples": 1} and missing == 0
        first = summarize(groups[a+48000])
        assert abs(first["ordinary"] - 15) < 1e-6 and first["save_mean"] == 500
        assert first["gaps"] == 1 and first["stacks"] == {"GT/输电": 1} and first["stalls"] == {"save": 1}
        assert first["modules"] == {"power": 1} and first["moving"] == 1
        assert [r["id"] for r in groups[a+48000]["tail"]] == ["4801"]
        assert summarize(groups[b+49000])["stacks"] == {"AE": 1}
        stream = io.StringIO()
        with contextlib.redirect_stdout(stream):
            report(result)
        text = stream.getvalue()
        assert "secret" not in text and "history" in text and "detail" in text and "15.000" in text
        assert "slowCaptures" not in text
        # A single long silence is not an assertion about the cause.
        write(core/"ticks-0.csv", TICK, *(tick(a, n) for n in range(3, 7)), tick(b, 1, 12))
        quiet = collect(root)
        active = quiet[0][a+48000]
        assert quiet_tail_ms(active) == 300000
        assert quiet_tail_ms({**active, "mark": None}) == 0
        for key, value in [("mode", "detail"), ("stallWatch", "false"),
                           ("hotSampleSeconds", 0), ("hotSampleSeconds", 20)]:
            assert not quiet_tail_ms({**active, "mark": {**active["mark"], key: value}})
        assert not quiet_tail_ms({**active, "ticks": active["ticks"][2:]})
        assert not quiet_tail_ms({**active, "ticks": active["ticks"][:1] + active["ticks"][2:]})
        assert not quiet_tail_ms({**active, "ticks": [{**active["ticks"][-1], "spanMs": 600000}]})
        assert not quiet_tail_ms({**active, "samples": [{"id": 1201}]})
        assert quiet_tail_ms({**active, "samples": [{"id": 1200}]}) == 300000
        assert quiet_tail_ms({**active, "samples": []}) == 360000
        assert not quiet_tail_ms({**active, "samples": [{"id": 5700}, {"id": 300}]})
        stream = io.StringIO()
        with contextlib.redirect_stdout(stream):
            report(quiet)
        assert stream.getvalue().count("slowCaptures") == 1 and "secret" not in stream.getvalue()
        assert "300 秒" in stream.getvalue() and "先累计更长时间" not in stream.getvalue()
        write(core/"ticks-0.csv", TICK, tick(a, 4, 15), tick(b, 1, 12))
        subset, _, _ = collect(root, 1, 2)
        assert len(subset) == 1 and not subset[a+48000]["samples"]
        assert not subset[a+48000]["tail"]
        assert abs(summarize(subset[a+48000])["ordinary"] - 20) < 1e-6
        assert "跨阶段 1 条" in text and "累计机会 3" in text and "GTChunkAssociatedData" not in text
        assert first["stall_paths"] == {"GT 区块附加数据": 1, "等候异步结果": 1}
        write(mod/"runs-v1.csv", RUN, boot)
        reject(root)
        write(mod/"runs-v1.csv", RUN, ["1.0.0-rc.5", b, b+48000, "history", 31, 1200, "true", "true", 10])
        for bad in (["end", 423067500, "-", -1], ["stack", 423067500, "-", 0],
                    ["stack", 423067500, "unknown", -1]):
            write(core/"stalls-0.csv", STALL, moving[:4] + bad + moving[8:])
            reject(root)
        write(core/"stalls-0.csv", STALL, event("ready"), event("stack"), moving, event("end"), tail)
        write(mod/"runs-v1.csv", RUN)
        assert any(g["mark"] is None for g in collect(root)[0].values())
        write(mod/"runs-v1.csv", RUN, [boot[0], a+100, a+48100, *boot[3:]])
        assert all(g["mark"] is None for g in collect(root)[0].values())
        write(core/"ticks-1.csv", TICK, tick(a, 2))
        reject(root)
        write(core/"ticks-1.csv", TICK, tick(a, 3)[:-1])
        reject(root)
        write(core/"ticks-1.csv", TICK, tick(a, 3, float("nan")))
        reject(root)
        write(core/"ticks-1.csv", TICK, tick(a, 3))
        write(core/"samples-2.csv", SAMPLE, raw, raw)
        reject(root)
    assert category("io.github.crazynutlz.aenut.FlatPort#ascending:52") == "AE"
    assert category("gregtech.api.metatileentity.implementations.MTEBasicTank#onPreTick:41") == "GT/储罐预更新"
    assert category("gregtech.api.metatileentity.BaseMetaTileEntity#updateAvgEUIO:1") == "GT/平均能量统计"
    assert category("gregtech.api.recipe.lookup.GTRecipeLookup#next:91") == "GT/配方索引"
    assert category("java.util.Random#next:41|gregtech.test.MTECable#transferElectricity:100") == "GT/输电"
    assert category("gregtech.api.metatileentity.BaseMetaTileEntity#gtnut$needsEnergy:12") == "GT/需求"
    assert category("appeng.me.cache.CraftingGridCache#setPatternsFromCraftingMethods:7") == "AE/样板重建"
    assert category("appeng.util.item.NetworkItemList#buildFinalItemList:6") == "AE/库存枚举"
    assert category("gregtech.api.util.GTUtility#compactInventory:1") == "GT/大仓整理"
    assert category("gregtech.common.MTEHatchCraftingInputME#postMEPatternChange:8") == "GT/样板通知"
    assert category("com.Nxer.TwistSpaceTechnology.common.machine.TST_BigBroArray#loadNBTData:8") == "TST/机器读档"
    print("PASS rotated core and GTNut history, time ranges, weighted ordinary MSPT, "
          "mixed sessions, missing markers, quiet tail, ambiguity, privacy, malformed/duplicate windows")


if __name__ == "__main__":
    offset_cases()
    test()
