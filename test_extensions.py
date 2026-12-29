"""Run without FML, without a world and without replacing any input archive."""
import json
import os
import subprocess
import tempfile
import zipfile
from pathlib import Path

from build import ROOT, OUT, PKG, parser, build, compile_java, dependencies

SRC = ROOT / "src/test/extensions"


def run(tmp, cp, name, *args):
    subprocess.run(["java", "-ea", "-Xmx512m", "-XX:ActiveProcessorCount=2", "-cp",
                    os.pathsep.join(map(str, cp)), name, *map(str, args)], cwd=tmp, check=True)


def weave(tmp, jar, deps, kit, mod, targets, layer="base"):
    libs = kit.resolve() / "libraries"

    def library(name):
        item, = libs.rglob(name + ".jar")
        return item

    cp = [tmp, jar, deps[mod], deps["uni"], *[library("asm" + k + "-9.9.1")
          for k in ("", "-tree", "-util", "-analysis", "-commons")],
          *[library(k) for k in ("launchwrapper-1.12", "jopt-simple-4.5", "guava-17.0",
          "gson-2.14.0", "commons-io-2.18.0", "fastutil-8.5.18")], deps["mc"]]
    compile_java(tmp, [SRC / "WeaveExtensions.java", SRC / "Projection.java"], cp, release=17)
    with zipfile.ZipFile(deps[mod]) as z:
        for cls in targets:
            path = cls.replace(".", "/") + ".class"
            entry = path if layer == "base" else "META-INF/versions/" + layer + "/" + path
            dst = tmp / path
            dst.parent.mkdir(parents=True, exist_ok=True)
            dst.write_bytes(z.read(entry))
    (tmp / "targets").write_text("\n".join(targets) + "\n", "utf-8")
    with zipfile.ZipFile(jar) as z:
        spec = json.loads(z.read("mixins." + PKG.split("/")[-1] + ".json"))
    spec["mixins"] = list(targets.values())
    (tmp / "mixins.extensions.json").write_text(json.dumps(spec), "utf-8")
    for i, resource in enumerate(("mixins.gtnhmixins.json", "mixingasm.mixin.json")):
        (tmp / resource).write_text(json.dumps({"package": "fixture.early" + str(i),
                                                "minVersion": "0.8", "mixins": []}), "utf-8")
    run(tmp, cp, "WeaveExtensions", tmp, jar, deps[mod], deps["mc"])
    return cp

if __name__ == "__main__":
    args = parser().parse_args()
    jar = build(args)
    deps = dependencies(args)
    targets = {"tectech.mechanics.tesla.ITeslaConnectable$TeslaUtil": "TeslaRegistrationMixin",
               "gregtech.api.metatileentity.BaseMetaTileEntity": "MachineDispatchMixin"}
    for layer in ("base", "17"):
        print("Layer", layer, flush=True)
        with tempfile.TemporaryDirectory(dir=OUT) as folder:
            tmp = Path(folder)
            cp = weave(tmp, jar, deps, args.kit, "gt", targets, layer)
            compile_java(tmp, (SRC / "stubs").glob("*.java"), cp, release=17)
            run(tmp, cp, "Projection", deps["gt"], layer)
            compile_java(tmp, [SRC / "Checks.java"], cp, release=17)
            run(tmp, cp, "Checks", "patched")
            path = next(iter(targets)).replace(".", "/") + ".class"
            with zipfile.ZipFile(deps["gt"]) as z:
                (tmp / path).write_bytes(z.read(path if layer == "base" else "META-INF/versions/17/" + path))
            run(tmp, cp, "Checks", "control")
