"""Read copied GTNut v1 windows offline. Never scan the instance or pool separate boots."""
import argparse
import csv
import math
import re
from pathlib import Path
from collections import defaultdict

COLUMNS = ("version sessionMs endMs endTick ticks sampledTicks paired feature enabled "
           "calls hits work timed ns capped pairs originalNs normalNs wins sumSquaresMs dropped").split()
NAMES = ("power", "demand", "slots", "recipes", "order", "all")
UNITS = ("省去候选数组", "直算需求", "省去临时数组", "捷径找到配方", "跳过无关位置")
NUMERIC = set(COLUMNS) - {"version", "feature", "enabled", "paired", "sumSquaresMs"}


def read_files(folder):
    windows = defaultdict(dict)
    for suffix in (".3", ".2", ".1", ""):
        path = folder / ("stats-v1" + suffix + ".csv")
        if not path.exists():
            continue
        if not path.is_file() or path.is_symlink() or path.stat().st_size > 4 * 1024 * 1024:
            raise ValueError("unexpected input")
        with path.open(encoding="ascii", newline="") as stream:
            reader = csv.DictReader(stream)
            if reader.fieldnames != COLUMNS:
                raise ValueError("unknown columns")
            for row in reader:
                if None in row or None in row.values() or row["feature"] not in NAMES:
                    raise ValueError("incomplete row")
                if not re.fullmatch(r"1\.[0123]\.0-(?:dev|rc)\.[1-9]\d*", row["version"]):
                    raise ValueError("invalid version")
                limit = 128 if row["version"] in {"1.0.0-rc.3", "1.0.0-rc.4"} else 64
                for key in NUMERIC:
                    row[key] = int(row[key])
                    if row[key] < 0:
                        raise ValueError("negative counter")
                row["sumSquaresMs"] = float(row["sumSquaresMs"])
                if not (0 <= row["sumSquaresMs"] < math.inf and
                        row["timed"] + row["capped"] <= row["hits"] <= row["calls"] and
                        row["timed"] <= row["sampledTicks"] * limit and row["wins"] <= row["pairs"] and
                        row["paired"] in ("true", "false") and row["enabled"] in ("true", "false")):
                    raise ValueError("invalid counters")
                bucket = windows[row["version"], row["sessionMs"], row["endTick"]]
                if row["feature"] in bucket:
                    raise ValueError("duplicate feature")
                bucket[row["feature"]] = row
    if not windows:
        raise ValueError("no GTNut windows")
    return windows


def report(windows, include_edges=False):
    groups = defaultdict(list)
    skipped = 0
    for (version, session, end), bucket in sorted(windows.items()):
        if set(bucket) != set(NAMES):
            raise ValueError("incomplete window")
        common = {(r["ticks"], r["sampledTicks"], r["paired"], r["endMs"], r["dropped"])
                  for r in bucket.values()}
        if len(common) != 1:
            raise ValueError("inconsistent rows")
        ticks, samples, mode, _, _ = common.pop()
        if not (0 < ticks <= 1200 and ticks <= end and samples + 2 * sum(r["pairs"] for r in bucket.values()) <= ticks):
            raise ValueError("invalid tick counts")
        if not include_edges and (end <= 1200 or ticks < 1200):
            skipped += 1
            continue
        groups[version, session, mode].append(bucket)
    print(f"忽略首窗或尾窗共 {skipped} 个。时间为 FML 刻内观测，差值含噪声，不能相加。")
    for (version, session, mode), buckets in groups.items():
        rows = [b["all"] for b in buckets]
        holes = sum(a["endTick"] + b["ticks"] != b["endTick"] for a, b in zip(rows, rows[1:]))
        print(f"\n{version} 会话 {session} 对照 {mode} 窗口 {len(rows)} "
              f"采样刻 {sum(r['sampledTicks'] for r in rows)} "
              f"已报告丢窗 {max(r['dropped'] for r in rows)} 内部断点 {holes}")
        if version not in {"1.0.0-rc.3", "1.0.0-rc.4"}:
            print("采样刻内另抽输电 1/16（含对应需求）、槽位 1/4。各计数均为实抽数量，未外推。")
        for i, name in enumerate(NAMES):
            selected = [b[name] for b in buckets if b[name]["enabled"] == "true"]
            if not selected:
                print(name, "停用")
                continue

            def total(field):
                return sum(r[field] for r in selected)

            if name != "all":
                hits, calls, timed = map(total, ["hits", "calls", "timed"])
                rate = f"{100 * hits / calls:.2f}%" if calls else "无调用样本"
                avg = f"{total('ns') / timed:.1f} ns" if timed else "无计时"
                print(f"{name} 命中 {hits}/{calls} {rate} 计时均值 {avg} n={timed} "
                      f"封顶后未计时 {total('capped')} {UNITS[i]} {total('work')}")
            if mode != "true":
                continue
            n = total("pairs")
            if n < 100:
                print(f"  {name} 对照 {n} 对，样本不足")
                continue
            orig, normal = total("originalNs"), total("normalNs")
            mean = (orig - normal) / n / 1e6
            stderr = math.sqrt(max(0, total("sumSquaresMs") - n * mean**2) / (n - 1) / n)
            sign = "方向未定" if abs(mean) <= 2 * stderr else "仅作线索"
            print(f"  {name} {n} 对 原路径 {orig/n/1e6:.3f} ms 常规 {normal/n/1e6:.3f} ms "
                  f"差值 {mean:+.3f} ms 粗略标准误 {stderr:.3f} ms "
                  f"常规较快 {total('wins')/n:.1%} {sign}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path)
    parser.add_argument("--include-edges", action="store_true")
    args = parser.parse_args()
    report(read_files(args.folder), args.include_edges)
