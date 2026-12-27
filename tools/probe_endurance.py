"""Extend a new synthetic trial. Do not change the shorter comparison or any installed MOD."""
from pathlib import Path
from probe_phase import phased
from probe_sources import ROOT


def replace(s, old, new):
    if s.count(old) != 1:
        raise ValueError("review source before using extended case")
    return s.replace(old, new)


def endurance(source, dest):
    dest = Path(dest)
    files = phased(source, dest)
    tail, = (p for p in files if p.name == "LiveTail.java")
    code = tail.read_text("utf8")
    for offset in (5760, 5950, 6000):
        code = replace(code, "tick == " + str(offset), "tick == " + str(offset + 20400))
    copy = dest / tail.name
    copy.write_text(code, "utf8", newline="\n")
    main = dest / "Industry15Probe.java"
    s = main.read_text("utf8")
    marker = "    private void step() throws Exception {"
    s = replace(s, marker, "    private final Endurance longRun = new Endurance();\n\n" + marker + """
        need(pass == 1, "endurance requires a fresh synthetic world");
        if (tick > 6000) {
            if (tick == 26020) {
                tails = new LiveTail[8];
                for (int i = 0; i < tails.length; ++i) tails[i] = new LiveTail(regular, world(40 + i), true);
            }
            if (tails != null) for (LiveTail tail : tails) tail.step(tick);
            longRun.step(tick, factory, sites, saves);
            if (tick == Endurance.STOP) {
                done = true;
                log("COMPLETE worlds=" + N + " lines=" + lines + " output=" + (lines * 152));
            }
            return;
        }""")
    s = replace(s, "if (tick == (pass == 1 ? 5620 : 100))", "if (pass == 2 && tick == 100)")
    s = replace(s, '            done = true;\n            log("COMPLETE worlds="',
                '            log("INITIAL worlds="')
    main.write_text(s, "utf8", newline="\n")
    return [*(copy if p == tail else p for p in files), ROOT / "src/test/expanded/nut/test/Endurance.java"]
