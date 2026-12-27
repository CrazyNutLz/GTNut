"""Stage copies of the known 1.5 synthetic probe, never edit the source tree."""
import hashlib
from pathlib import Path

SOURCES = {
    "Industry15": "445be94042617b9900c9e3d6bb1ff3ec13b33ec7c0c38f454477ac682ce1716d",
    "Industrial": "29dd79ccd359ac80c6a3b30cacea2b6d70e4d7aec0fbf9965dd0b51ee9fd01d6",
    "Ae": "701d45a8d5ab059e502d21b565c1bbb06515f94babe6261f8892c579a94324ec",
    "Move": "245f32e32fbc3422b51f6040d94288ad83b6b635595834961db80716ba3a3aa5",
}
ROOT = Path(__file__).resolve().parents[1]


def stage(source, dest):
    dest = Path(dest).absolute()
    if dest.resolve() != dest or dest.relative_to(ROOT).parts[0] not in {"build", "lab"}:
        raise ValueError("use a fresh private build directory")
    dest.mkdir(parents=True)
    files = []
    for name, digest in SOURCES.items():
        f = Path(source) / (name + "Probe.java")
        raw = f.read_bytes()
        if hashlib.sha256(raw).hexdigest() != digest:
            raise ValueError("review upstream probe changes in " + name)
        s = raw.decode("utf-8").replace("\r\n", "\n")
        if name == "Industrial":
            s = s.replace("private ", "")  # make test observations package visible
        if name == "Industry15":
            marker = "    private void step() throws Exception {"
            if s.count(marker) != 1:
                raise ValueError("unknown probe")
            s = s.replace(marker, "    private GridTrial extra;\n    private LiveTail[] tails;\n\n" + marker + """
        if (tick == 10) GridTrial.checkWeaving();
        if (tick == 714) extra = new GridTrial(regular, world(20), pass == 1);
        if (extra != null) extra.step(tick);
        if (tick == (pass == 1 ? 5620 : 100)) {
            tails = new LiveTail[8];
            for (int k = 0; k < tails.length; k++) tails[k] = new LiveTail(regular, world(40 + k), pass == 1);
        }
        if (tails != null) for (LiveTail tail : tails) tail.step(tick);""")
            stop = '            need(Bukkit.isPrimaryThread() && Bukkit.getOnlinePlayers().isEmpty(), "shutdown guard");'
            if s.count(stop) != 1:
                raise ValueError("unknown shutdown hook")
            s = s.replace(stop, stop + '\n            for (LiveTail tail : tails) tail.audit(-1);')
        out = dest / f.name
        out.write_text(s, "utf-8", newline="\n")
        files.append(out)
    extra = ROOT / "src/test/lab/nut/test"
    return [*files, extra / "GridTrial.java", extra / "LiveTail.java"]
