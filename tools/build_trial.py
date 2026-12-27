"""Reconstruct one private crossover experiment from GTNut sources. Never a distribution."""
import shutil
import subprocess
import sys
from pathlib import Path
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))
import build


def change(file, needle, replacement):
    text = file.read_text("utf8")
    if text.count(needle) != 1:
        raise ValueError("test hook requires review")
    file.write_text(text.replace(needle, replacement), "utf8", newline="\n")


def make(args):
    build.dependencies(args)
    build.OUT.mkdir(exist_ok=True)
    if build.OUT.resolve() != build.OUT:
        raise ValueError("unexpected output")
    version = "1.0.0-dev.101"
    with tempfile.TemporaryDirectory(dir=build.OUT) as tmp:
        tmp = Path(tmp)
        shutil.copyfile(ROOT / "build.py", tmp / "build.py")
        shutil.copytree(ROOT / "src/main", tmp / "src/main")
        p = tmp / "src/main/java" / build.PKG
        shutil.copyfile(ROOT / "src/test/experiment/TrialMode.java", p / "TrialMode.java")
        change(p / "GTNutMod.java", build.VERSION, version)
        change(p / "GTNutMod.java", "public final class GTNutMod {", """public final class GTNutMod {
    @Mod.EventHandler public void install(cpw.mods.fml.common.event.FMLInitializationEvent event)
            throws Exception { TrialMode.enable(); }
""")
        change(p / "mixin/CableMixin.java", "if (!node.mHadVoltage) return;",
               "if ((io.github.crazynutlz.gtnut.TrialMode.mask & 1) == 0 || !node.mHadVoltage) return;")
        change(p / "mixin/MachineSlotsMixin.java", "return new SlotBuffer();",
               "return (io.github.crazynutlz.gtnut.TrialMode.mask & 2) == 0 ? new TIntArrayList() : new SlotBuffer();")
        subprocess.run([sys.executable, "-B", tmp / "build.py", "--kit", args.kit.absolute(),
                        "--core", args.core.absolute()], check=True)
        file = tmp / "build" / ("GTNut-" + version + ".jar")
        with zipfile.ZipFile(file) as z:
            if build.PKG + "/TrialMode.class" not in z.namelist():
                raise RuntimeError("missing test hooks")
        target = build.OUT / file.name
        if target.exists():
            if build.sha(target) != build.sha(file):
                raise ValueError("comparison already built differently")
        else:
            with target.open("xb") as out:
                out.write(file.read_bytes())
        print("LAB ONLY", target.name)


if __name__ == "__main__":
    make(build.parser().parse_args())
