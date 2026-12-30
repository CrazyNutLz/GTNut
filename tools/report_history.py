"""离线读取复制出来的 logs/CrucibleNut 和 logs/GTNut 两个子目录。仅输出分组统计。"""
import argparse
import csv
import math
import re
import statistics
from collections import Counter, defaultdict
from pathlib import Path

RUN = "version jvmStartMs sessionMs mode mask tickReport tickHistory stallWatch hotSampleSeconds".split()
TICK = ("epochMs uptimeMs window ticks intervals spanMs tps meanMs p95Ms p99Ms maxMs maxGapMs "
        "over50 over100 over1000 saveTicks saveMeanMs saveMaxMs heapUsedBytes heapCommittedBytes "
        "heapMaxBytes gcCount gcMs droppedWindows").split()
SAMPLE = "epochMs runMs id tick phase elapsedNs state lock captureNs chances other moving failures frames".split()
PHASES = ("entry lock select channel disconnect outbound transition queue packet report handler flush failure "
          "join exit start scheduler worlds unload players save tally serverEnd tail").split()
STALL = ("epochMs runMs id tick kind elapsedNs phase phaseNs networkPhase networkNs handler packet managers packets "
         "errors state lock dropped writeFailures sampleFailures").split() + [s + "Ns" for s in PHASES] + ["frames"]
# These cover asynchronous CSV writes, *not* arbitrary clock shifts.
SKEW_MS = 2000
# Some VMs consistently count uptime from an earlier origin than the
# published JVM start. Never widen the observer or clock-change tolerance.
EARLY_BOOT_MS = 6000
BOOT_SPREAD_MS = 250
MIB = 1 << 20


def rows(folder, names, header, limit):
    for name in names:
        path = folder / name
        if not path.exists():
            continue
        if path.is_symlink() or not path.is_file() or path.stat().st_size > limit:
            raise ValueError("unexpected file")
        with path.open(encoding="ascii", newline="") as stream:
            reader = csv.DictReader(stream, strict=True)
            if reader.fieldnames != header:
                raise ValueError("unexpected columns in " + name)
            for row in reader:
                if None in row or None in row.values() or "" in row.values():
                    raise ValueError("partial row in " + name)
                yield row


def ticks(row):
    decimal = {"spanMs", "tps", "meanMs", "p95Ms", "p99Ms", "maxMs", "maxGapMs", "saveMeanMs", "saveMaxMs"}
    x = {k: (float(v) if k in decimal else int(v)) for k, v in row.items()}
    if (any(not math.isfinite(v) or v < (-1 if k in ("gcCount", "gcMs") else 0) for k, v in x.items())
            or not (100 <= x["ticks"] <= 12000 and x["window"] > 0 and x["spanMs"] > 0
                    and x["intervals"] == x["ticks"] - int(x["window"] == 1)
                    and x["ticks"] >= x["over50"] >= x["over100"] >= x["over1000"]
                    and x["saveTicks"] <= x["ticks"] and x["p95Ms"] <= x["p99Ms"] <= x["maxMs"]
                    and x["meanMs"] <= x["maxMs"] and x["saveMeanMs"] <= x["saveMaxMs"] <= x["maxMs"])):
        raise ValueError("invalid tick statistics")
    return x


def runs(root):
    names = ["runs-v1" + s + ".csv" for s in (".3", ".2", ".1", "")]
    result = []
    for r in rows(root / "GTNut", names, RUN, 64 * 1024):
        for key in ("jvmStartMs", "sessionMs", "mask", "tickReport", "hotSampleSeconds"):
            r[key] = int(r[key])
        if not (re.fullmatch(r"1\.[0123]\.0-(?:rc|dev)\.[1-9]\d*", r["version"])
                and r["mode"] in ("history", "detail", "compare") and 0 < r["mask"] <= 31
                and r["tickHistory"] in ("true", "false") and r["stallWatch"] in ("true", "false")
                and 0 < r["jvmStartMs"] <= r["sessionMs"]):
            raise ValueError("invalid GTNut session")
        result.append(r)
    if len({r["sessionMs"] for r in result}) != len(result):
        raise ValueError("duplicate GTNut session")
    return result


def module_frames(frames):
    # One inclusive appearance per module and sample. Handler names can be
    # decorated by Mixin. Consumers called from dispatch can appear as well.
    tests = {
        "power": ("energytargets#", "sampledpower#", "gtnut$select"),
        "demand": ("gtnut$needsenergy", "gtnut$measured"),
        "slots": ("slotbuffer#", "gtnut$temporaryslots"),
        "recipes": ("gtnut$first", "gtnut$cache", "gtnut$accept", "gtnut$find"),
        "order": ("ingredientorder#", "ingredientorder$", "gtnut$order", "gtnut$locate",
                  "gtnut$begin", "gtnut$seek", "gtnut$next"),
    }
    relevant = "|".join(f for f in frames.lower().split("|")
                        if f.startswith(("io.github.crazynutlz.gtnut.", "gregtech.")))
    return [key for key, names in tests.items() if any(s in relevant for s in names)]


def category(frames):
    # Pick the first relevant subsystem, skipping library frames. This is
    # inclusive stack evidence, never a count of optimization hits.
    for frame in frames.lower().split("|"):
        if "tst_bigbroarray#loadnbtdata" in frame or "gtnut$hasmachine" in frame:
            return "TST/机器读档"
        if frame.startswith(("gregtech.", "io.github.crazynutlz.gtnut.", "gtplusplus.", "gtnewhorizons.")):
            if any(s in frame for s in ("gtutility#compactinventory", "gtnut$scope", "gtnut$seek", ".compactrange#")):
                return "GT/大仓整理"
            if "mtehatchcraftinginputme#postmepatternchange" in frame:
                return "GT/样板通知"
            if "mtebasictank#onpretick" in frame:
                return "GT/储罐预更新"
            if "basemetatileentity#updateavgeuio" in frame:
                return "GT/平均能量统计"
            if any(s in frame for s in ("gtnut$needsenergy", "gtnut$measured", "#needsenergy", "#canacceptenergy")):
                return "GT/需求"
            if any(s in frame for s in ("energytargets", "sampledpower", "transferelectricity",
                                        "mtecable", ".graphs.", "#injectenergy", "#emitenergy")):
                return "GT/输电"
            if any(s in frame for s in ("slotbuffer", "getaccessibleslots", "gtnut$slots")):
                return "GT/槽位"
            if "ingredientorder" in frame or ".recipe.lookup." in frame:
                return "GT/配方索引"
            if "recipe" in frame or "gtnut$first" in frame:
                return "GT/配方"
            return "GT/其他"
        if frame.startswith(("appeng.", "ae2.", "extracells.", "io.github.crazynutlz.aenut.")):
            if any(s in frame for s in ("craftinggridcache#updatepatterns", "craftinggridcache#setpatternsfromcraftingmethods",
                                        ".patterngroup#", "aenut$group", "aenut$orderedcopy")):
                return "AE/样板重建"
            if any(s in frame for s in (".networkitemlist#", ".flatnetwork#", "aenut$items")):
                return "AE/库存枚举"
            return "AE"
        if ".lighting." in frame:
            return "照明"
        if frame.startswith(("net.minecraft.entity.", "net.minecraft.entitytracker")):
            return "实体"
        if frame.startswith(("net.minecraft.world.chunk.", "net.minecraft.world.gen.")):
            return "区块"
        if frame.startswith(("cpw.mods.fml.common.eventhandler.", "net.minecraftforge.")):
            return "Forge"
        if frame.startswith("net.minecraft.world."):
            return "世界"
    return "其他"


def stable_offsets(records, marks):
    """Conservative fallback for a stable, one-sided uptime offset.

    Only an isolated marker with a coherent run of complete windows can
    qualify. Never choose between two markers or infer a missing version.
    Use all retained windows, even when the report will display a subset.
    """
    eligible = {}
    for m in marks:
        boot = m["jvmStartMs"]
        session = m["sessionMs"]
        if m["tickHistory"] != "true":
            continue
        if any(other is not m and abs(other["jvmStartMs"] - boot) <= EARLY_BOOT_MS + SKEW_MS
               for other in marks):
            continue
        rows = [(boot - (r["epochMs"] - r["uptimeMs"]), r) for r in records
                if -SKEW_MS <= boot - (r["epochMs"] - r["uptimeMs"]) <= EARLY_BOOT_MS]
        if len(rows) < 3:
            continue
        offsets = [d for d, r in rows]
        lo, hi = min(offsets), max(offsets)
        if hi <= SKEW_MS or hi - lo > BOOT_SPREAD_MS:
            continue
        seq = sorted((r for d, r in rows), key=lambda r: r["window"])
        if any(r["ticks"] != m["tickReport"] or r["epochMs"] - r["spanMs"] < session
               or r["droppedWindows"] for r in seq):
            continue
        if any(b["window"] != a["window"] + 1 or b["uptimeMs"] <= a["uptimeMs"]
               or b["epochMs"] <= a["epochMs"]
               or abs(b["epochMs"] - a["epochMs"] - b["spanMs"]) > BOOT_SPREAD_MS
               for a, b in zip(seq, seq[1:])):
            continue
        if any(boot < other["jvmStartMs"] <= seq[-1]["epochMs"] for other in marks):
            continue
        eligible[session] = (lo, hi)
    return eligible


def collect(root, skip=0, through=None):
    """Never assign a window to a GTNut version by file order, nearest wall time or latest start."""
    if any(p.is_symlink() or p.resolve() != p.absolute() for p in (root / "GTNut", root / "CrucibleNut")):
        raise ValueError("use a local copy without redirects")
    core = root / "CrucibleNut"
    marks = runs(root)
    groups = defaultdict(dict)
    anonymous = []
    # The core reads epoch on the main thread, uptime on the history writer.
    # Positive queue delays give a slightly early estimate of JVM start.
    records = [ticks(r) for r in rows(core, [f"ticks-{i}.csv" for i in range(8)], TICK, 2 * MIB)]
    if not records:
        raise ValueError("no tick windows")
    offsets = stable_offsets(records, marks)
    for r in sorted(records, key=lambda row: row["epochMs"]):
        boot = r["epochMs"] - r["uptimeMs"]
        candidates = [m["sessionMs"] for m in marks
                      if (abs(m["jvmStartMs"] - boot) <= SKEW_MS
                          or (m["sessionMs"] in offsets and SKEW_MS < m["jvmStartMs"] - boot <= EARLY_BOOT_MS))
                      and m["sessionMs"] <= r["epochMs"] and m["tickReport"] == r["ticks"]
                      and m["tickHistory"] == "true"]
        if len(candidates) == 1:
            key = candidates[0]
        else:
            # Historical core-only logs remain useful, with no inferred GTNut version.
            if not anonymous or abs(anonymous[-1] - boot) > SKEW_MS:
                anonymous.append(boot)
            key = -anonymous[-1]
        bucket = groups[key]
        if r["window"] in bucket:
            raise ValueError("duplicate tick window")
        bucket[r["window"]] = r

    marker = {r["sessionMs"]: r for r in marks}
    selected = {}
    by_window = defaultdict(list)
    for key, windows in groups.items():
        seq = sorted(windows.values(), key=lambda r: r["window"])
        if len({r["ticks"] for r in seq}) != 1 or any(a["epochMs"] >= b["epochMs"] for a, b in zip(seq, seq[1:])):
            raise ValueError("inconsistent windows")
        usable = [r for r in seq if r["window"] > skip and (through is None or r["window"] <= through)]
        if not usable:
            continue
        selected[key] = {"mark": marker.get(key), "ticks": usable, "samples": [], "stalls": [], "tail": []}
        if key in offsets:
            selected[key]["estimated_offset"] = offsets[key]
        for w in usable:
            by_window[w["window"]].append((key, w))
    if not selected:
        raise ValueError("no windows in range")
    # StallWatch.runMs belongs to first tick, not JVM start. Match both
    # observer id range and wall clock. Reject mixed observers, don't guess.
    seen, watches = set(), {}
    sizes = {g["ticks"][0]["ticks"] for g in selected.values()}
    unmatched = Counter()
    pending = []
    for name, header, volumes, limit in [("samples", SAMPLE, 8, 2 * MIB), ("stalls", STALL, 4, MIB)]:
        for raw in rows(core, [f"{name}-{i}.csv" for i in range(volumes)], header, limit):
            if raw.get("kind") == "ready":
                continue
            # StallWatch.capture clears both fields when the phase changes while reading the stack.
            # This stack is valid evidence of a stall but cannot be assigned to a phase.
            moving = raw.get("kind") == "stack" and raw["phase"] == "-" and raw["phaseNs"] == "-1"
            if (raw["phase"] not in PHASES and not moving) or raw.get("kind", "end") not in ("end", "stack"):
                raise ValueError("invalid observer phase or kind")
            run, epoch, serial, elapsed = (int(raw[s]) for s in ("runMs", "epochMs", "id", "elapsedNs"))
            if not (0 < run <= epoch and serial > 0 and elapsed >= 0):
                raise ValueError("invalid observer counter")
            event = (name, run, serial, raw.get("kind"), elapsed if raw.get("kind") == "stack" else 0)
            if event in seen:
                raise ValueError("duplicate event")
            seen.add(event)
            match = []
            for n in sizes:
                number = (serial - 1) // n + 1
                for k, w in by_window.get(number, []):
                    if w["ticks"] != n or run + SKEW_MS < abs(k):
                        continue
                    start = w["epochMs"] - w["spanMs"]
                    # The first interval omits tick 1, including its startup spike.
                    if number == 1:
                        start = run
                    if start - SKEW_MS <= epoch <= w["epochMs"] + SKEW_MS:
                        match.append(k)
            if len(match) != 1:
                unmatched[name] += 1
                if not match and skip == 0 and through is None:
                    pending.append((name, run, serial, epoch, raw))
                continue
            key = match[0]
            if watches.setdefault(key, run) != run or watches.setdefault(("run", run), key) != key:
                raise ValueError("observer spans multiple boots")
            selected[key][name].append(raw)
    # The final partial window is not published by TickMetrics. Retain
    # observer events (including a last save-all) only when this exact
    # observer was already associated with a complete window of this boot.
    for name, run, serial, epoch, raw in pending:
        key = watches.get(("run", run))
        if key is None:
            continue
        last = selected[key]["ticks"][-1]
        end = last["window"] * last["ticks"]
        if end < serial < end + last["ticks"] and epoch >= last["epochMs"] - SKEW_MS:
            selected[key]["tail"].append(raw)
            unmatched[name] -= 1
    return selected, +unmatched, len(set(marker) - groups.keys())


def stall_paths(stacks):
    # Count each id once per known path, even for stalls with multiple stack captures.
    # Never include an arbitrary class, handler or frame in the output.
    paths = defaultdict(set)
    for row in stacks:
        if row["kind"] != "stack":
            continue
        frames = row["frames"]
        for name, keys in (
            ("GT 区块附加数据", ("gregtech.api.util.GTChunkAssociatedData#",)),
            ("注册表", ("net.minecraft.util.NutRegistryLayout#", "io.github.crucible.nut.RegistryBatch")),
            ("Multipart 调度保存", ("codechicken.multipart.TickScheduler$WorldTickScheduler#save:",)),
            ("OC 状态读回", ("li.cil.oc.common.SaveHandler$#load:", "li.cil.oc.common.SaveHandler$#loadNBT:",
                             "li.cil.oc.common.SaveHandler$$anonfun$load$1#apply:")),
            ("文件访问", ("java.io.FileInputStream#", "java.io.FileOutputStream#", "java.io.WinNTFileSystem#")),
            ("压缩", ("java.util.zip.Deflater#", "java.util.zip.DeflaterOutputStream#")),
            ("等候异步结果", ("java.util.concurrent.CompletableFuture#get:", "java.util.concurrent.FutureTask#get:")),
            ("GT 机器", ("BaseMetaTileEntity#updateEntity:",)),
            ("GT 输电", ("MTECable#transferElectricity:",)),
            ("AE", ("appeng.", "io.github.crazynutlz.aenut."))
        ):
            if any(k in frames for k in keys):
                paths[name].add(int(row["id"]))
    return Counter({k: len(v) for k, v in paths.items()})


def summarize(group):
    ticks = group["ticks"]
    n = sum(r["ticks"] for r in ticks)
    save = sum(r["saveTicks"] for r in ticks)
    elapsed = sum(r["ticks"] * r["meanMs"] for r in ticks)
    saved = sum(r["saveTicks"] * r["saveMeanMs"] for r in ticks)
    gaps = ticks[-1]["window"] - ticks[0]["window"] + 1 - len(ticks)
    ordinary = (elapsed - saved) / (n - save) if n > save else None
    stalls = [r for r in group["stalls"] if r["kind"] == "end"]
    samples = group["samples"]
    return dict(n=n, save=save, mean=elapsed/n, ordinary=ordinary, save_mean=saved/save if save else None,
                tps=1000 * sum(r["intervals"] for r in ticks) / sum(r["spanMs"] for r in ticks),
                gaps=gaps, stalls=Counter(r["phase"] for r in stalls),
                stall_paths=stall_paths(group["stalls"]),
                moving=sum(r["kind"] == "stack" and r["phase"] == "-" for r in group["stalls"]),
                stacks=Counter(category(r["frames"]) for r in samples),
                modules=Counter(k for r in samples for k in module_frames(r["frames"])),
                gt_paths=Counter(k for r in samples for k, text in (
                    ("储罐预更新", "MTEBasicTank#onPreTick"),
                    ("平均能量统计", "BaseMetaTileEntity#updateAvgEUIO"),
                    ("输电", "MTECable#transferElectricity"),
                    ("机器更新", "BaseMetaTileEntity#updateEntity")) if text in r["frames"]),
                capture_ms=[int(r["captureNs"])/1e6 for r in samples],
                stall_write_errors=max((int(r["writeFailures"]) for r in group["stalls"]), default=0),
                stall_sample_errors=max((int(r["sampleFailures"]) for r in group["stalls"]), default=0),
                sample_failures=max((int(r["failures"]) for r in samples), default=0),
                stall_drops=max((int(r["dropped"]) for r in group["stalls"]), default=0))


def quiet_tail_ms(group):
    """Count complete consecutive windows without a matched periodic sample.

    Successful captures are written only in selected phases. Missing rows can
    also mean coverage gaps, rotation, idle time or expensive captures. Never
    infer suspension, a hot path, or actual sampling cost from their absence.
    """
    mark = group["mark"]
    if not mark or mark["mode"] != "history" or mark["stallWatch"] != "true":
        return 0
    seconds = mark["hotSampleSeconds"]
    if not 5 <= seconds <= 300:
        return 0
    last = max((int(row["id"]) for row in group["samples"]), default=0)
    rows = group["ticks"]
    expected = rows[-1]["window"]
    duration = 0
    windows = 0
    for row in reversed(rows):
        if row["window"] != expected or last > (expected - 1) * row["ticks"]:
            break
        duration += row["spanMs"]
        windows += 1
        expected -= 1
    if windows < 2 or duration < max(300000, 30000 * seconds):
        return 0
    return duration


def report(result):
    selected, unmatched, unused = result
    print(f"未匹配到窗口的启动标记 {unused}，范围外或无法关联的采样 {unmatched['samples']} 条、卡顿记录 {unmatched['stalls']} 条。")
    for key, group in selected.items():
        mark, w = group["mark"], group["ticks"]
        title = (f"{mark['version']} {mark['mode']} mask={mark['mask']} 会话 {key}" if mark
                 else f"仅核心数据，未确认 GTNut 版本，估计 JVM 起点 {-key}")
        print(f"\n{title} 窗口 {w[0]['window']}–{w[-1]['window']}")
        if "estimated_offset" in group:
            lo, hi = group["estimated_offset"]
            print(f"按连续窗口估计关联，运行时起点比 JVM 标记早 {lo}–{hi} ms。请结合启动日志核对版本。")
        s = summarize(group)
        def ms(v):
            return f"{v:.3f}" if v is not None else "无数据"
        print(f"共 {s['n']} 刻，TPS {s['tps']:.3f}，全刻均值 {s['mean']:.3f} ms，"
              f"普通刻约 {ms(s['ordinary'])} ms，保存刻 {s['save']} 次，均值 {ms(s['save_mean'])} ms")
        print(f"各窗 P95、P99 的中位数 {statistics.median(r['p95Ms'] for r in w):.3f} / "
              f"{statistics.median(r['p99Ms'] for r in w):.3f} ms，最大 {max(r['maxMs'] for r in w):.3f} ms，"
              f"超过 50/100/1000 ms 各 {sum(r['over50'] for r in w)}/{sum(r['over100'] for r in w)}/{sum(r['over1000'] for r in w)} 次")
        print(f"堆使用采样最大 {max(r['heapUsedBytes'] for r in w)/MIB:.0f} MiB，内部缺窗 {s['gaps']}，"
              f"累计丢窗 {max(r['droppedWindows'] for r in w)}")
        if len(w) > 1 and all(0 <= w[0][k] <= w[-1][k] for k in ("gcCount", "gcMs")):
            print(f"首尾窗口写出时的 GC 累计量之差 {w[-1]['gcCount']-w[0]['gcCount']} 次，"
                  f"{w[-1]['gcMs']-w[0]['gcMs']} ms")
        def counts(items):
            return "、".join(f"{k} {v}" for k, v in items.most_common()) or "无数据"
        print(f"完成的慢刻按最慢阶段分组 {counts(s['stalls'])}，上报丢失 {s['stall_drops']}，"
              f"写出/采样失败 {s['stall_write_errors']}/{s['stall_sample_errors']}")
        if s["stall_paths"]:
            print(f"慢刻栈含指定路径的刻数（可重叠）{counts(s['stall_paths'])}")
        if s["moving"]:
            print(f"慢刻抓栈时跨阶段 {s['moving']} 条，保留记录，不指定阶段")
        print(f"普通世界和 Forge END 栈样本 {sum(s['stacks'].values())} 条，{counts(s['stacks'])}，上报失败 {s['sample_failures']}")
        print(f"含 GT 关键调用的样本（可重叠）{counts(s['gt_paths'])}")
        print(f"含 GTNut 方法的样本（可重叠）{counts(s['modules'])}")
        if s["capture_ms"]:
            last = max(group["samples"], key=lambda r: int(r["id"]))
            print(f"截至末个普通样本，观察器本次启动累计机会 {int(last['chances'])}，"
                  f"未命中阶段 {int(last['other'])}，采集中移出 {int(last['moving'])}，"
                  f"此后还有 {w[-1]['window'] * w[-1]['ticks'] - int(last['id'])} 刻未见普通样本")
            print(f"观察线程成功抓栈耗时中位数 {statistics.median(s['capture_ms']):.3f} ms，"
                  f"最大 {max(s['capture_ms']):.3f} ms，主线程停顿需另查")
        if group["tail"]:
            tail = group["tail"]
            ends = Counter(r["phase"] for r in tail if r.get("kind") == "end")
            longest = max((int(r["elapsedNs"]) for r in tail if "kind" in r), default=0)
            print(f"末窗后另有 {len(tail)} 条观察记录，含已结束慢刻 {counts(ends)}，"
                  f"最长已观测慢刻 {longest/1e6:.3f} ms，未计入上述完整窗口")
        if mark and mark["mode"] == "history":
            if mark["stallWatch"] != "true" or not 5 <= mark["hotSampleSeconds"] <= 300:
                print("启动参数未开启普通栈采样。")
            elif quiet_ms := quiet_tail_ms(group):
                print(f"所选完整窗口末段约 {quiet_ms/1000:.0f} 秒未匹配到普通栈，期间热点未知。"
                      "请核对时间范围、轮转文件、阶段覆盖和对应启动日志中的 "
                      "[NutStall] unavailable=periodic reason=slowCaptures。"
                      "仅凭缺样不能判定保护触发，不能把这段计作零开销。")
            elif len(group["samples"]) < 100:
                print("本段普通栈样本不足 100 条，先累计更长时间。")
    print("普通刻从舍入后的总耗时中扣除完整保存刻。窗口分位数不能合成全程分位数。栈样本只能提示热点，不能换算命中率或节省时间。")


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("logs", type=Path)
    p.add_argument("--skip-windows", type=int, default=0)
    p.add_argument("--through-window", type=int)
    args = p.parse_args()
    try:
        report(collect(args.logs.resolve(), args.skip_windows, args.through_window))
    except (ValueError, OverflowError, OSError, csv.Error) as bad:
        # Don't print arbitrary file contents, exception arguments or user paths.
        reason = str(bad) if type(bad) is ValueError and str(bad).startswith(
            ("duplicate", "no ", "invalid observer", "unexpected ", "partial row", "invalid GTNut",
             "inconsistent windows", "invalid tick statistics", "observer spans", "use a local")) else type(bad).__name__
        raise SystemExit("无法完整读取统计副本，请检查文件、格式和时间范围。 " + reason) from None
