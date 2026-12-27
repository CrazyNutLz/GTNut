"""Offline build with local, pinned dependencies. Run using Python 3.11+ and JDK 21."""
import argparse
import hashlib
import os
from pathlib import Path
import subprocess
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parent
OUT = ROOT / "build"
VERSION = "1.0.0-dev.4"
PKG = "io/github/crazynutlz/gtnut"
DEPS = {
    "gt": ("mods/gregtech-5.09.54.265.jar", "b969e11625a0298416a75b6e39703da795233edb71cb66f25fb9bbf654d75528"),
    "uni": ("mods/+unimixins-all-1.7.10-0.3.1.jar", "ad0ea4f92daf7bf7ec5c10e16258425e47929126954aea5d80df69ce26cd7318"),
    "core": ("", "5e6da464c344927e734679ca9af9a343c694f1c5544a5b6fc7c44409d67ebe39"),
    "mc": ("libraries/net/minecraft/server/1.7.10/server-1.7.10.jar",
           "c70870f00c4024d829e154f7e5f4e885b02dd87991726a3308d81f513972f3fc"),
}


def sha(file):
    with file.open("rb") as f:
        return hashlib.file_digest(f, "sha256").hexdigest()


def parser():
    p = argparse.ArgumentParser()
    p.add_argument("--kit", type=Path, required=True, help="development copy with mods and libraries")
    p.add_argument("--core", type=Path, required=True, help="Crucible Nut 1.5.0 RC.1 JAR")
    return p


def dependencies(args):
    paths = {}
    for name, (rel, digest) in DEPS.items():
        f = (args.kit / rel if rel else args.core).resolve(strict=True)
        if not f.is_file() or sha(f) != digest:
            raise ValueError("unexpected dependency: " + name)
        paths[name] = f
    return paths


def compile_java(dest, sources, cp, release=8):
    subprocess.run(["javac", "-J-XX:ActiveProcessorCount=2", "-J-Xmx512m", "-encoding", "UTF-8",
                    "-proc:none", "-Xlint:-options", "-g", "--release", str(release), "-classpath", os.pathsep.join(map(str, cp)),
                    "-d", str(dest), *map(str, sorted(sources))], check=True)


def build(args):
    paths = dependencies(args)
    main = ROOT / "src/main"
    guard = (main / "java" / PKG / "Compatibility.java").read_text("utf-8")
    if any(DEPS[name][1] not in guard for name in ("gt", "uni")):
        raise ValueError("runtime and build identifiers differ")
    OUT.mkdir(exist_ok=True)
    if OUT.resolve() != OUT:
        raise ValueError("redirected output")
    target = OUT / ("GTNut-" + VERSION + ".jar")
    with tempfile.TemporaryDirectory(dir=OUT) as tmp:
        classes = Path(tmp) / "classes"
        compile_java(classes, (main / "java").rglob("*.java"), paths.values())
        content = {"META-INF/MANIFEST.MF": (
            "Manifest-Version: 1.0\r\nImplementation-Title: GTNut\r\nImplementation-Version: " +
            VERSION + "\r\n\r\n").encode("ascii")}
        for path in sorted(classes.rglob("*.class")):
            rel = path.relative_to(classes).as_posix()
            if not rel.startswith(PKG + "/"):
                raise ValueError("not a GTNut class: " + rel)
            content[rel] = path.read_bytes()
        for rel in ("mixins.gtnut.json",):
            content[rel] = (main / "resources" / rel).read_bytes()
        content["gtnut.version"] = (VERSION + "\n").encode("ascii")
        jar = Path(tmp) / "dist.jar"
        with zipfile.ZipFile(jar, "x") as z:
            for name, data in content.items():
                z.writestr(zipfile.ZipInfo(name), data)
        with zipfile.ZipFile(jar) as z:
            if z.testzip() is not None or set(z.namelist()) != set(content):
                raise ValueError("unexpected distribution")
        if target.is_symlink() or target.resolve() != target:
            raise ValueError("invalid destination")
        if target.exists() and sha(jar) != sha(target) and "-dev." not in VERSION:
            raise ValueError("release name already in use")
        if not target.exists() or sha(jar) != sha(target):
            jar.replace(target)
    print(target.name, sha(target).upper(), len(content), "entries")
    return target


if __name__ == "__main__":
    build(parser().parse_args())
