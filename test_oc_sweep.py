"""Real OC cleanup and SaveDataEntry on generated test folders, never a server directory."""
import tempfile
import zipfile
from pathlib import Path
from build import OUT, build, dependencies, parser, sha, compile_java
from test_extensions import SRC, run, weave

p = parser()
p.add_argument("--bench", action="store_true")
args = p.parse_args()
oc = args.kit / "mods" / "OpenComputers-1.12.68-GTNH.jar"
scala, = (args.kit / "libraries").rglob("scala-library-2.11.7.jar")
if (sha(oc) != "06ebdccfb5801748a455adfd53b2197d848b48b1711e1f2c22dc4dd5645f7d56"
        or sha(scala) != "b401e1dc0ab03370f4e6078dbc8b8eb478c7cdf97022c13bab61baad21e98158"):
    raise ValueError("OC/Scala changed, re-audit the handler and pool before testing")
deps = dict(dependencies(args), oc=oc.resolve())
jar = build(args)
target = "li.cil.oc.common.SaveHandler$$anonfun$onWorldSave$1"
with tempfile.TemporaryDirectory(dir=OUT) as folder:
    tmp = Path(folder).resolve()
    cp = weave(tmp, jar, deps, args.kit, "oc", {target: "OcSweepMixin"}, extra=[scala.resolve()])
    cp.insert(2, deps["core"])
    compile_java(tmp, [SRC / "OcProjection.java"], cp, release=17)
    run(tmp, cp, "OcProjection", deps["oc"], tmp)
    compile_java(tmp, [SRC / "OcSweepChecks.java"], cp, release=17)
    with zipfile.ZipFile(deps["core"]) as z:
        api = b"submitOcSweep" in z.read("net/minecraftforge/cauldron/configuration/WorldSaveBatch.class")
    run(tmp, cp, "OcSweepChecks", tmp, str(api).lower(), str(args.bench).lower(), "woven")
    # Run the same file checks with OC's original submission bytecode.
    (tmp / (target.replace(".", "/") + ".class")).unlink()
    original = tmp / "untouched"
    original.mkdir()
    run(original, cp, "OcSweepChecks", original, "false", "false", "original")
