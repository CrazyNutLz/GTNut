"""Offline build with local, pinned dependencies. Run using Python 3.11+ and JDK 21."""
import argparse
import hashlib
import os
import re
from pathlib import Path
import subprocess
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parent
OUT = ROOT / "build"
PKG = "io/github/crazynutlz/gtnut"
VERSION, = re.findall(r'public static final String VERSION = "(1\.3\.0-(?:dev|rc)\.[1-9]\d*)";',
                      (ROOT / "src/main/java" / PKG / "GTNutMod.java").read_text("utf-8"))
DEPS = {
    "gt": ("mods/gregtech-5.09.54.265.jar", "b969e11625a0298416a75b6e39703da795233edb71cb66f25fb9bbf654d75528"),
    "uni": ("mods/+unimixins-all-1.7.10-0.3.1.jar", "ad0ea4f92daf7bf7ec5c10e16258425e47929126954aea5d80df69ce26cd7318"),
    "core": ("", "5e6da464c344927e734679ca9af9a343c694f1c5544a5b6fc7c44409d67ebe39"),
    "appliedenergistics2": ("mods/appliedenergistics2-rv3-beta-1095-GTNH.jar",
          "f66e1d5db3496a209f48e6264c566264c50b0f00f071e2a29efc93611696dbea"),
    "gtnhlib": ("mods/gtnhlib-0.11.54.jar",
          "61340948f200ce52f210380ec00ec763fe867fac10c6342743e04c1688e85039"),
    "industrialcraft": ("mods/industrialcraft-2-2.2.828-experimental.jar",
          "de1d4597972be036eccd1c3b37e9980c3c9d9cdb92f52df2bf470971873893f6"),
    "modularui": ("mods/modularui-1.3.4.jar",
          "9221b07c9b09725fc4e935cf63e8116751667fe9c0e7a98bd523a6411141b33f"),
    "modularui2": ("mods/modularui2-2.3.94-1.7.10.jar",
          "5fee68e74b5d20eb5b2e8a5de668c74a1975bd0f8a6f463ed2be98844803dfdc"),
    "structurelib": ("mods/structurelib-1.4.47.jar",
          "b434f3fa8be3e3f9d27bbba028a6284654bead5d4a5eb5ada88b5116187b9d90"),
    "mc": ("libraries/net/minecraft/server/1.7.10/server-1.7.10.jar",
           "c70870f00c4024d829e154f7e5f4e885b02dd87991726a3308d81f513972f3fc"),
}


def sha(file):
    with file.open("rb") as f:
        return hashlib.file_digest(f, "sha256").hexdigest()


def parser():
    p = argparse.ArgumentParser()
    p.add_argument("--kit", type=Path, required=True, help="development copy with mods and libraries")
    p.add_argument("--core", type=Path, required=True, help="verified Crucible Nut 1.5-1.8 RC or 1.8.1 RC.1 JAR")
    return p


def dependencies(args):
    paths = {}
    for name, (rel, digest) in DEPS.items():
        f = (args.kit / rel if rel else args.core).resolve(strict=True)
        trusted = {digest}
        if name == "core":
            trusted.add("117f79a5877828a4e86f9233272126d0c957e3a95dc2a7e5a37fa2fe5437d532")  # 1.6 RC.1
            trusted.add("b33f8a9400ca233c878e306cfb66092bafff82c90d80703b436dc5fcef749e9a")  # 1.7 RC.1
            trusted.add("96df54203b1f4d82e46943840876bf2facdfa5f6e92484d3bdb1dbf024b82ce6")  # 1.8 RC.1
            trusted.add("95c547b4e323ee5f8ccabf148f442c839d7143815dc09aa6eb48121122641156")  # 1.8 RC.2
            trusted.add("58667eaa5a2d1c1a15ab4743ab84753ff12896718f76f6e688fecbe1a5a4a961")  # 1.8.1-nsm.1 (486ffdd)
            trusted.add("c9629be2a8ae1afddbe6b7009e7867730566972a0abca131c5768def80171687")  # 1.8.1 RC.1 (ed7aeb1)
        if not f.is_file() or sha(f) not in trusted:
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
        # The obfuscated game archive omits SRG names. Minecraft stubs supply
        # the compile-time descriptors only. All GT signatures come from the pinned JAR.
        api = Path(tmp) / "api"
        compile_java(api, (ROOT / "src/test/stubs/net/minecraft").rglob("*.java"), [])
        # Build the plain files and optional tracing entry points together.
        # Resolve this sibling by path even with isolated Python (-I).
        import runpy
        variants = Path(tmp) / "tracing"
        runpy.run_path(str(ROOT / "profile_sources.py"))["instrument"](main / "java" / PKG, variants / PKG)
        compile_java(classes, [*(main / "java").rglob("*.java"), *variants.rglob("*.java")], [api, *paths.values()])
        # Do not declare ModSide. JarJar 0.3.7 reads a non-public FML field
        # on this server when that manifest attribute is present. GTNut checks
        # the side via the public API before selecting mixins.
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
        content["mcmod.info"] = ('[{"modid":"gtnut","name":"GTNut","version":"' + VERSION
                                  + '","mcversion":"1.7.10","description":"Server-side GT optimizations."}]\n').encode("ascii")
        jar = Path(tmp) / "dist.jar"
        with zipfile.ZipFile(jar, "x") as z:
            for name, data in content.items():
                z.writestr(zipfile.ZipInfo(name), data)
        with zipfile.ZipFile(jar) as z:
            if (z.testzip() is not None or set(z.namelist()) != set(content)
                    or b"modside:" in z.read("META-INF/MANIFEST.MF").lower()
                    or b"Lcpw/mods/fml/common/Mod;" not in z.read(PKG + "/GTNutMod.class")
                    or b"Lcom/gtnewhorizon/gtnhmixins/LateMixin;" not in z.read(PKG + "/GTNut.class")):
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
