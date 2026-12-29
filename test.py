"""Offline differential tests. All projections and class stubs stay in a temporary folder."""
import json
import os
import subprocess
import tempfile
import zipfile
from pathlib import Path

from build import ROOT, OUT, PKG, parser, build, compile_java, dependencies, sha

TEST = ROOT / "src/test"
JAVA = TEST / "java" / PKG / "test"
PREFIX = "io.github.crazynutlz.gtnut.test."


def run(cwd, cp, cls, *params, options=()):
    subprocess.run(["java", "-XX:ActiveProcessorCount=2", "-Xmx512m", "-ea", *options, "-cp",
                    os.pathsep.join(map(str, cp)), (PREFIX + cls if cls not in ("CompatibilityTest", "StatisticsTest", "HistoryTest") else PREFIX.replace(".test.", ".") + cls),
                    *map(str, params)], cwd=cwd, check=True)


def remote_gate(args, jar):
    deps = dependencies(args)
    libs = args.kit.resolve() / "libraries"
    with tempfile.TemporaryDirectory(dir=OUT) as folder:
        tmp = Path(folder)
        cp = [tmp, jar, deps["core"], *[next(libs.rglob(name + ".jar")) for name in
              ("guava-17.0", "launchwrapper-1.12", "gson-2.14.0", "asm-9.9.1",
               "commons-lang3-3.12.0", "jopt-simple-4.5")], deps["mc"]]
        compile_java(tmp, [JAVA / "RemoteVersion.java"], cp, release=17)
        run(tmp, cp, "RemoteVersion")
        compile_java(tmp, [JAVA / "../HistoryTest.java"], cp, release=17)
        run(tmp, cp, "HistoryTest", options=("-Dnut.tickHistory=true", "-Dnut.tickReport=1200",
                                             "-Dnut.stallWatch=true", "-Dnut.hotSampleSeconds=10"))


def plain_gate(jar, reference):
    # A silent check in a hot method can change inlining even on a non-sampled tick.
    # Compare every byte, not just method signatures or decompiled expressions.
    prefix = PKG + "/"
    cold = {prefix + name + ".class" for name in ("Compatibility", "GTNut", "GTNutMod")}
    if sha(reference) != "a228d59e4e102991774199287a68416183c08f1ada8d6f9c020694d214112c67":
        raise ValueError("wrong RC.2 artifact")
    with zipfile.ZipFile(reference) as old, zipfile.ZipFile(jar) as new:
        names = {s for s in old.namelist() if s.endswith(".class")} - cold
        if len(names) != 19:
            raise ValueError("unexpected RC.2 hot class list")
        for name in sorted(names | {"mixins.gtnut.json"}):
            if new.read(name) != old.read(name):
                raise ValueError("ordinary implementation changed: " + name)
    print("PASS all 19 default hot classes and Mixin configuration match pinned RC.2 byte for byte")


def fixture(tmp, name, trace):
    src = JAVA / (name + ".java")
    if not trace or name not in ("MachineChecks", "OrderChecks"):
        return src
    text = src.read_text("utf-8")
    if name == "OrderChecks":
        text = text.replace("IngredientOrder", "TraceIngredientOrder")
    else:
        pkg = PREFIX.removesuffix("test.")
        text = text.replace("EnergyTargets.wants(node)", pkg + "TraceEnergyTargets.wants(node, "
                            + pkg + "Meter.current(" + pkg + "Meter.DEMAND))")
    target = tmp / src.name
    target.write_text(text, "utf-8")
    return target


def prepare(args, tmp, jar, overlay, layout, mode="both", trace=False):
    deps = dependencies(args)
    libs = args.kit.resolve() / "libraries"

    def library(name):
        result, = libs.rglob(name + ".jar")
        return result

    files = [library("asm" + sub + "-9.9.1") for sub in ("", "-tree", "-util", "-analysis", "-commons")]
    cp = [tmp, jar, deps["gt"], deps["uni"], *files, library("launchwrapper-1.12"),
          library("jopt-simple-4.5"), library("guava-17.0"), library("gson-2.14.0"),
          library("commons-io-2.18.0"), deps["mc"]]
    compile_java(tmp, [*(TEST / "stubs").rglob("*.java"), *(TEST / "recipes").rglob("*.java"),
                       JAVA / "RecipeProjection.java", JAVA / "Projection.java", JAVA / "MachineProjection.java", JAVA / "Weave.java"],
                 cp, release=17)
    run(tmp, cp, "Projection", deps["gt"], tmp, overlay, layout)
    spec = json.loads((ROOT / "src/main/resources/mixins.gtnut.json").read_text("utf8"))
    spec["mixins"] = [name for key, name in (("power", "CableMixin"), ("power", "DemandMixin"),
                                ("slots", "MachineSlotsMixin"))
                      if mode in (key, "both")]
    if mode in ("recipes", "full"):
        spec["mixins"] = (["CableMixin", "DemandMixin", "MachineSlotsMixin"] if mode == "full" else []) + [
            "RecipeBackendMixin", "RecipeQueryMixin"]
    if mode in ("order", "full"):
        spec["mixins"] += ["IngredientMixin", "LookupBranchMixin", "LookupFrameMixin", "LookupIteratorMixin"]
    if trace:
        spec["mixins"] = [s if s == "RecipeBackendMixin" else "Trace" + s for s in spec["mixins"]]
    if mode in ("recipes", "full"):
        spec["mixins"].append("RecipeStreamMixin")
    if mode in ("power", "both", "full"):
        spec["mixins"].append("EmptyHistoryMixin")
    (tmp / "mixins.gtnut.test.json").write_text(json.dumps(spec), "utf8")
    # Stand in for the two early FML integrations absent from this no-world fixture.
    # Only the actual GTNut mixins run in this JVM. Full FML discovery is a separate test.
    for i, resource in enumerate(("mixins.gtnhmixins.json", "mixingasm.mixin.json")):
        (tmp / resource).write_text(json.dumps({"package": "fixture.early" + str(i),
                                                "minVersion": "0.8", "mixins": []}), "utf8")
    run(tmp, cp, "Weave", tmp, jar, deps["gt"], deps["mc"], options=("-Dtrial.mode=" + mode,))
    return cp


if __name__ == "__main__":
    p = parser()
    p.add_argument("--layer", choices=["base", "17", "both"], default="both")
    p.add_argument("--layout", choices=["plain", "sorted", "both"], default="both")
    p.add_argument("--mode", choices=["power", "slots", "both", "off", "recipes", "order", "full"], default="full")
    p.add_argument("--history-bench", action="store_true", help="optional GT EU ring method timings")
    p.add_argument("--bench", type=int, default=0)
    p.add_argument("--path", choices=["history", "detail", "both"], default="both")
    p.add_argument("--reference", type=Path, help="Verify original hot bytecode against the pinned RC.2 JAR")
    args = p.parse_args()
    jar = build(args)
    if args.reference:
        plain_gate(jar, args.reference)
    remote_gate(args, jar)
    for variant in (["history", "detail"] if args.path == "both" else [args.path]):
        print("Testing " + variant, flush=True)
        trace = variant == "detail"
        for overlay in (["base", "17"] if args.layer == "both" else [args.layer]):
            for layout in (["plain", "sorted"] if args.layout == "both" else [args.layout]):
                with tempfile.TemporaryDirectory(dir=OUT) as folder:
                    tmp = Path(folder)
                    cp = prepare(args, tmp, jar, overlay, layout, args.mode, trace)
                    if args.mode in ("order", "full"):
                        compile_java(tmp, [fixture(tmp, "OrderChecks", trace)], cp, release=17)
                        run(tmp, cp, "OrderChecks", args.bench)
                    if args.mode == "order":
                        continue
                    compile_java(tmp, [JAVA / "FurnaceBackend.java", JAVA / "RecipeChecks.java"], cp, release=17)
                    run(tmp, cp, "RecipeChecks", str(args.mode in ("recipes", "full")).lower(), args.bench)
                    if args.mode == "recipes":
                        continue
                    compile_java(tmp, [fixture(tmp, name, trace) for name in
                                       ["Grid", "LiveWires", "Differential", "MachineChecks", "HistoryChecks", "Trial", "../CompatibilityTest"]], cp, release=17)
                    run(tmp, cp, "CompatibilityTest", dependencies(args)["gt"])
                    run(tmp, cp, "Differential")
                    power = str(args.mode in ("power", "both", "full")).lower()
                    run(tmp, cp, "MachineChecks", power)
                    run(tmp, cp, "HistoryChecks", power, *(["bench"] if args.history_bench else []))
                    if args.mode == "full" and overlay == "17" and layout == "sorted":
                        compile_java(tmp, [JAVA / "../StatisticsTest.java"], cp, release=17)
                        if trace:
                            run(tmp, cp, "StatisticsTest")
                            for feature in (-1, 0, 1, 2, 3, 4, 5):
                                run(tmp, cp, "StatisticsTest", feature)
                        else:
                            run(tmp, cp, "StatisticsTest", -2)
                    for i in range(args.bench):
                        run(tmp, cp, "Trial", i, options=("-Xms256m",))
