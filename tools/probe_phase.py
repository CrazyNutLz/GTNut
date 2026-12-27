"""Diagnostic paired probe. Add four early read-only AE checkpoints to fresh runs only."""
from pathlib import Path
from probe_factory import extended


def phased(source, dest):
    files = extended(source, dest)
    for unit, marker, extra in (("Industry15Probe", "        if (tick == 810 && pass == 1) {",
                                "        if (pass == 1 && tick >= 841 && tick <= 844) ae.observeStart(tick);\n"),
                               ("AeProbe", "    String check(boolean create, int round, boolean last)", OBSERVE)):
        file = Path(dest) / (unit + ".java")
        s = file.read_text("utf8")
        if s.count(marker) != 1:
            raise ValueError("review upstream AE probe")
        file.write_text(s.replace(marker, extra + marker), "utf8", newline="\n")
    return files


OBSERVE = """
    void observeStart(int tick) throws Exception {
        require(Bukkit.isPrimaryThread(), "async ME start check");
        int active = 0;
        double lo = Double.POSITIVE_INFINITY, hi = Double.NEGATIVE_INFINITY;
        for (int d = 0; d < worlds; ++d) {
            Object handle = handle(d);
            for (int j = 0; j < lines; ++j) {
                Object power = at(handle, x(j), y(j), z(j), powerBlock, false);
                double eu = (Double) get(power, "getAECurrentPower");
                lo = Math.min(lo, eu);
                hi = Math.max(hi, eu);
                for (int p = 0; p < PORTS; ++p) {
                    Object proxy = get(port(handle, j, p, false), "getProxy");
                    if ((Boolean) get(proxy, "isActive")) ++active;
                }
            }
        }
        System.out.println("GTNutStart tick=" + tick + " active=" + active + " min=" + lo + " max=" + hi);
    }

"""
