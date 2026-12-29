"""Probe the exact BigBroArray save and load methods on a small isolated host."""
from pathlib import Path
import tempfile
from build import OUT, build, dependencies, parser, sha, compile_java
from test_extensions import SRC, run, weave

p = parser()
p.add_argument("--tst", type=Path, required=True)
args = p.parse_args()
target = "com.Nxer.TwistSpaceTechnology.common.machine.TST_BigBroArray"
if sha(args.tst) != "fe77b83ad87cac816e820908ed9a0b580f70f387a4103ea1cdce0535136aa530":
    raise ValueError("unexpected TST, review the writer and reader before testing")
deps = dict(dependencies(args), tst=args.tst.resolve())
jar = build(args)
with tempfile.TemporaryDirectory(dir=OUT) as folder:
    tmp = Path(folder)
    cp = weave(tmp, jar, deps, args.kit, "tst", {target: "EmptyArraySlotMixin"})
    test = SRC / "array"
    cls = tmp / (target.replace(".", "/") + ".class")
    cls.rename(tmp / "woven.bin")
    compile_java(tmp, test.glob("*.java"), cp, release=17)
    cls.rename(tmp / "shell.bin")
    for mode in ("control", "patched"):
        run(tmp, cp, "ArrayProjection", deps["tst"], mode)
        run(tmp, cp, "ArrayChecks", mode)
