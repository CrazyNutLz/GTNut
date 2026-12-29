"""Run the GT inventory pass against its transformed copy, on all three layers."""
from test_extensions import build, compile_java, dependencies, parser, run, weave, OUT, ROOT
import tempfile
from pathlib import Path

SRC = ROOT / "src/test/compact"

if __name__ == "__main__":
    options = parser()
    options.add_argument("--bench", action="store_true")
    args = options.parse_args()
    jar = build(args)
    deps = dependencies(args)
    targets = {"gregtech.api.util.GTUtility": "CompactMixin"}
    for layer in ("base", "17", "21"):
        print("Layer", layer, flush=True)
        with tempfile.TemporaryDirectory(dir=OUT) as folder:
            tmp = Path(folder)
            cp = weave(tmp, jar, deps, args.kit, "gt", targets, layer)
            cp.insert(1, next((args.kit / 'libraries').rglob("commons-lang3-3.12.0.jar")))
            compile_java(tmp, [SRC / "ItemStack.java", SRC / "CompactProjection.java"], cp, release=17)
            run(tmp, cp, "CompactProjection", deps["gt"], layer)
            compile_java(tmp, [SRC / "CompactChecks.java"], cp, release=17)
            run(tmp, cp, "CompactChecks", *(["bench"] if layer == "21" and args.bench else []))
