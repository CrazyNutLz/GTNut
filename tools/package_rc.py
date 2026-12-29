"""Create a new, local, source-pinned trial archive. Never update an existing result."""
import argparse
import hashlib
import io
import json
from pathlib import Path
import re
import subprocess
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "tools"))
sys.path.insert(0, str(ROOT))
from build import VERSION, OUT, PKG, sha
from check_delta import GT, UNI
from build import DEPS


def require(ok, what):
    if not ok:
        raise ValueError(what)


def git(*args):
    return subprocess.check_output(["git", *args], cwd=ROOT)


def checksums(files):
    return "".join(hashlib.sha256(data).hexdigest() + "  " + name + "\n"
                   for name, data in sorted(files.items())).encode("utf-8")


def package(out, digest):
    require(re.fullmatch(r"1\.2\.0-rc\.[1-9]\d*", VERSION), "expected a 1.2 RC")
    require(not git("status", "--porcelain=v1"), "uncommitted work")
    require(GT == DEPS["gt"][1] and UNI == DEPS["uni"][1], "release dependency mismatch")
    revision = git("rev-parse", "HEAD").decode().strip()
    source = git("archive", "--format=zip", "HEAD")
    with zipfile.ZipFile(io.BytesIO(source)) as z:
        for name in z.namelist():
            require(name.endswith(("/", ".py", ".md", ".json", ".java")) or name in (".gitignore", ".gitattributes"),
                    "unexpected tracked file")
    f = OUT / ("GTNut-" + VERSION + ".jar")
    require(f.resolve(strict=True) == f and sha(f) == digest, "not the tested archive")
    allowed = {"META-INF/MANIFEST.MF", "mcmod.info", "mixins.gtnut.json"}
    # Java 8 emits the synthetic access marker for View's private constructor.
    accepted = {"Compatibility", "EnergyTargets", "GTNut", "GTNutMod", "IngredientOrder",
                "IngredientOrder$1", "IngredientOrder$Branch", "IngredientOrder$Frame",
                "IngredientOrder$View", "LiveDemand", "RecipeStep", "RecipeStep$Request", "SlotBuffer",
                "Meter", "Meter$Window", "Statistics", "StatsLog", "SampledPower", "SampledPower$Demand"}
    accepted.update("Trace" + x for x in tuple(accepted)
                    if x.startswith("IngredientOrder") or x in {"EnergyTargets", "SlotBuffer"})
    accepted.update("mixin/" + x + "Mixin" for x in (
        "Cable", "Demand", "Ingredient", "LookupBranch", "LookupFrame", "LookupIterator",
        "MachineSlots", "RecipeBackend", "RecipeQuery"))
    accepted.update(name.replace("mixin/", "mixin/Trace") for name in tuple(accepted)
                    if name.startswith("mixin/") and name != "mixin/RecipeBackendMixin")
    accepted.update(("mixin/TeslaRegistrationMixin", "mixin/EmptyArraySlotMixin",
                     "mixin/CompactMixin", "CompactRange"))
    allowed.update(PKG + "/" + name + ".class" for name in accepted)
    with zipfile.ZipFile(f) as z:
        require(z.testzip() is None and set(z.namelist()) == allowed and len(z.namelist()) == len(allowed),
                "unexpected distribution contents")
        require(json.loads(z.read("mcmod.info"))[0]["version"] == VERSION, "wrong mod version")
        for entry in allowed:
            require(all(token not in z.read(entry) for token in
                        (b"TrialMode", b"nut.lab.", b"gtnut.experimental", b"nut-pack-", b"nut/test/")),
                    "found experiment in distribution")
    base = "GTNut-" + VERSION + "-" + revision[:7]
    pkg = {"安装文件/" + f.name: f.read_bytes()}
    require(hashlib.sha256(pkg["安装文件/" + f.name]).hexdigest() == digest, "archive changed")
    # Keep the shared inventory parser unsealed. Nut15 approval is not a 1.7 deployment check.
    for name in ("check_delta.py", "review_update.py", "report_stats.py", "report_history.py"):
        pkg["检查工具/" + name] = (ROOT / "tools" / name).read_bytes()
    for name in ("1.2试运行", "1.2研发", "性能统计"):
        pkg[name + ".md"] = (ROOT / "docs" / (name + ".md")).read_bytes()
    pkg["BUILD.txt"] = (f.name + "\nGit " + revision + "\nSHA-256 " + digest + "\n").encode()
    pkg["SHA256SUMS.txt"] = checksums(pkg)
    stream = io.BytesIO()
    with zipfile.ZipFile(stream, "w") as zipout:
        for name, data in sorted(pkg.items()):
            zipout.writestr(zipfile.ZipInfo(name), data, compress_type=zipfile.ZIP_DEFLATED)
    with zipfile.ZipFile(stream) as z:
        require(z.testzip() is None and {k: z.read(k) for k in z.namelist()} == pkg, "payload differs")
    files = {base + ".zip": stream.getvalue(), "source-" + revision[:7] + ".zip": source,
             **{"试运行包/" + k: v for k, v in pkg.items()}}
    files["SHA256SUMS.txt"] = checksums(files)
    out = out.absolute()
    require(out.resolve(strict=True) == out and out.is_dir(), "supply a plain archive directory")
    dest = out / base
    dest.mkdir()
    for name, data in files.items():
        path = dest / name
        path.parent.mkdir(exist_ok=True, parents=True)
        require(path.resolve() == path, "redirected output")
        with path.open("xb") as stream:
            stream.write(data)
        require(path.read_bytes() == data, "copy check failed")
    print(dest)
    print(f.name, digest, revision)


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--out", type=Path, required=True)
    p.add_argument("--tested-digest", required=True)
    args = p.parse_args()
    package(args.out, args.tested_digest.lower())
