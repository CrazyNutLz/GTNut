"""Read a completed lab-only crossover log using Crucible Nut 1.5's nut/tests on PYTHONPATH."""
import json
from pathlib import Path
import re
import statistics as st
import sys


def require(value, reason):
    if not value:
        raise ValueError(reason)


def compare(log, names=("original", "power", "slots", "both")):
    from report_series import frames, validate_tick
    require("GTNutPairs verified=1600" in log and "GTNutPairs verified=4400" in log
            and "NutMatrix COMPLETE" in log and "NutMatrix FAILED" not in log, "incomplete experiment")
    rows = [dict(re.findall(r"(\w+)=([\d.]+)", line))
            for line in re.findall(r"\[NutTick\] ticks=400[^\n]+", log)]
    times = [v / 1e6 for a, b in zip(frames(log, 400, len(rows), "NutSeries"), rows)
             for v in validate_tick(a, b)]
    raw = re.findall(r"GTNutPairs tick=(\d+) mode=(\d+) bytes=([\d,]+)", log)
    require(len(times) >= 4400 and len(raw) == 112, "missing readings")
    pairs = [{} for _ in range(28)]
    for j, (tick, name, data) in enumerate(raw):
        start, mode = int(tick) - 1, int(name)
        mem = list(map(int, data.rstrip(",").split(",")))
        require(start == 1600 + j * 25 and len(mem) == 25 and min(mem) > 0, "clock or allocation drift")
        # Verify the actual 4 x 4 matrix every window, including reversal of alternate windows.
        w = start // 400
        i = (j // 4 + w + (j % 4 if w % 2 == 0 else 3 - j % 4)) % 4
        require(mode == i ^ (i >> 1), "treatment order")
        # Remove the last tick of every block, including the seven autosaves.
        pairs[j // 4][mode] = (times[start:start + 24], mem[:24])
    require(all(set(block) == set(range(4)) for block in pairs), "missing treatment")
    result = {}
    for mode, name in enumerate(names):
        def diffs(k):
            return [st.mean(block[0][k]) - st.mean(block[mode][k]) for block in pairs]

        normal = sorted(x for row in pairs for x in row[mode][0])
        mem = [x for row in pairs for x in row[mode][1]]
        require(len(normal) == len(mem) == 672, "unbalanced observations")
        d, a = diffs(0), diffs(1)
        result[name] = dict(mean=st.mean(normal), p95=normal[(672*95-1)//100],
                            p99=normal[(672*99-1)//100], maximum=max(normal),
                            over50=sum(x > 50 for x in normal), bytes=st.mean(mem),
                            median=st.median(normal), paired=st.mean(d), paired_median=st.median(d),
                            wins=sum(x > 0 for x in d), byte_delta=st.mean(a),
                            windows_ms=[st.mean(d[k:k+4]) for k in range(0, 28, 4)],
                            windows_bytes=[st.mean(a[k:k+4]) for k in range(0, 28, 4)])
    slices = re.findall(r"GTNutSlice tick=(\d+) group=(\d+) ns=([\d,]+)", log)
    if slices:
        groups = ("dense", "industrial", "wireless", "idle_bus", "partial_bus", "busy_bus")
        require(len(slices) == len(groups) * len(raw), "missing world timings")
        samples = {key: [[] for _ in names] for key in groups}
        for j, (tick, group, data) in enumerate(slices):
            slot, k = divmod(j, len(groups))
            require(tick == raw[slot][0] and int(group) == k, "misaligned slice")
            mode = int(raw[slot][1])
            ns = [int(n) for n in data.rstrip(",").split(",")]
            require(len(ns) == 25 and min(ns) > 0, "bad slice")
            samples[groups[k]][mode].append(st.mean(ns[:24]) / 1e6)
        for group in groups:
            for mode, name in enumerate(names):
                values = samples[group][mode]
                require(len(values) == len(pairs), "unbalanced slices")
                changes = [x - y for x, y in zip(samples[group][0], values)]
                result[name].setdefault("world_ms", {})[group] = dict(mean=st.mean(values), median=st.median(values),
                        paired=st.mean(changes), paired_median=st.median(changes), wins=sum(x > 0 for x in changes))
    return result


if __name__ == "__main__":
    print(json.dumps(compare(Path(sys.argv[1]).read_text("utf8", errors="replace")), indent=2))
