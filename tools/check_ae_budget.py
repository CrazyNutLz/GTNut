"""Independent conservation checks for a fresh Industry15 probe. Keep strict trace comparison separate."""
from decimal import Decimal
import re
from check_grids import require

GRIDS = 128
PORTS = 4
POWER = 16_000_000
IDLE = Decimal("87.34375")
SUPPLY = 810


def check(log: str, observe=False, endurance=False, *, seed_clock=3289):
    # Supply the stopped seed's Time, never infer it by fitting the output.
    require(type(seed_clock) is int and seed_clock >= 0, "bad seed reference")

    def quantity(lane, tick, start):
        return min(131072 - lane, (tick - start) * 256)

    def balance(items, tick):
        return POWER - IDLE * (tick - SUPPLY) - 10 * items

    checks = re.findall(r"NutMatrix ae round=(\d+) grids=128 delivered=(\d+) finished=(\d+) charge=([0-9.E+]+)"
                        r" ports=4 items=([\d,]+)(?: mid=\d+)? tick=(\d+)", log)
    require([int(c[5]) for c in checks] == [*range(1100, 6000, 800), 6000], "AE tick coverage")
    count, extra = divmod(int(checks[0][1]), GRIDS * PORTS * 256)
    start = 1100 - count
    require(extra == 0 and start in (841, 842), "AE startup outside observed one-batch range")
    for row, total, done, power, lanes, tick in checks:
        tick = int(tick)
        items = [quantity(i, tick, start) for i in range(GRIDS * PORTS)]
        require(sum(items) == int(total) and sum(n == 131072 - i for i, n in enumerate(items)) == int(done)
                and [sum(items[j::PORTS]) for j in range(PORTS)] == list(map(int, lanes.split(","))),
                "AE transfer discrepancy at " + str(tick))
        require(GRIDS * balance(0, tick) - 10 * sum(items) == Decimal(power), "AE charge at " + str(tick))

    cells = re.findall(r"NutProbe aeStored index=(\d+) clock=(\d+) energy=([0-9,.E+]+)", log)
    end = 26400 if endurance else 6000
    expected = {(world, tick) for world in range(16) for tick in range(1200, end + 1, 400)}
    for world, clock, charges in cells:
        world, tick = int(world), int(clock) - seed_clock
        require((world, tick) in expected, "unexpected AE checkpoint")
        expected.remove((world, tick))
        readings = list(map(Decimal, charges.split(",")))
        require(len(readings) == 8, "missing AE cell")
        for n, actual in enumerate(readings):
            lane = (world * 8 + n) * PORTS
            moved = sum(quantity(lane + j, tick, start) for j in range(PORTS))
            require(actual == balance(moved, tick), "AE balance at " + str((world, n, tick)))
    require(not expected, "missing AE checkpoint")
    if observe:
        phases = re.findall(r"GTNutStart tick=(\d+) active=(\d+) min=([0-9.E+]+) max=([0-9.E+]+)", log)
        require([int(t) for t, *_ in phases] == list(range(841, 845)), "missing AE startup measurements")
        for tick, active, lo, hi in phases:
            tick = int(tick)
            moved = max(0, tick - start) * PORTS * 256
            require(Decimal(lo) == Decimal(hi) == balance(moved, tick), "early AE transfer at " + str(tick))
            require(int(active) == (0 if tick == 841 else GRIDS * PORTS), "early AE activation at " + str(tick))
    return start
