"""Optional laboratory variant. Keep the older 1.5 plus shared grid probe independently reproducible."""
from pathlib import Path
from probe_sources import ROOT, stage


def extended(source, dest):
    files = stage(source, dest)
    file = Path(dest) / "Industry15Probe.java"
    text = file.read_text("utf8")
    marker = "    private void step() throws Exception {"
    if text.count(marker) != 1:
        raise ValueError("review 1.5 probe")
    text = text.replace(marker, """    private Factory factory;
    private WideInputs wide;

""" + marker + """
        if (tick == 30) Factory.hooks();
        if (tick == 92) factory = new Factory(regular, pass == 1);
        if (factory != null) factory.step(tick);
        if (pass == 1) {
            if (tick == 4577) wide = new WideInputs(regular);
            if (tick >= 4630 && tick < 5142) wide.run(tick - 4630);
        }""")
    file.write_text(text, "utf8", newline="\n")
    update = ROOT / "src/test/expanded/nut/test"
    return [*files, update / "Factory.java", update / "WideInputs.java"]
