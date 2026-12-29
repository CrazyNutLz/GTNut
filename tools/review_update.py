"""Explain a target or loader change on independent JAR copies. Never authorize a new hash."""
import argparse
import hashlib
from pathlib import Path
import re
import sys
import zipfile

sys.path.insert(0, str(Path(__file__).resolve().parent))
from check_delta import GT, UNI

TST = "fe77b83ad87cac816e820908ed9a0b580f70f387a4103ea1cdce0535136aa530"
FIXED = {
    "array": ("com/Nxer/TwistSpaceTechnology/common/machine/TST_BigBroArray",
              "com/Nxer/TwistSpaceTechnology/common/machine/multiMachineClasses/GTCM_MultiMachineBase"),
    "compact": ("gregtech/api/util/GTUtility", "gregtech/api/interfaces/item/ItemStackSizeCalculator",
                "gregtech/api/metatileentity/implementations/MTEHatchInputBus"),
    "tesla": ("tectech/mechanics/tesla/", "tectech/thing/metaTileEntity/single/MTETeslaCoil",
              "gregtech/api/metatileentity/implementations/MTEBasicBatteryBuffer",
              "gregtech/api/metatileentity/CommonBaseMetaTileEntity",
              "gregtech/api/metatileentity/BaseMetaTileEntity", "gregtech/api/metatileentity/BaseTileEntity"),
    "power": ("gregtech/api/graphs/", "gregtech/api/metatileentity/implementations/MTECable",
              "gregtech/api/metatileentity/BaseMetaPipeEntity", "gregtech/api/interfaces/tileentity/IEnergyConnected"),
    "slots": ("gregtech/api/metatileentity/CommonMetaTileEntity", "gregtech/common/covers/",
              "gregtech/api/interfaces/tileentity/IGregTechTileEntity"),
    "machines": ("gregtech/api/metatileentity/BaseMetaTileEntity", "gregtech/api/metatileentity/MetaTileEntity",
                 "gregtech/api/metatileentity/implementations/MTEBasicMachine",
                 "gregtech/api/metatileentity/implementations/MTEBasicGenerator",
                 "gregtech/api/metatileentity/implementations/MTEBasicMachineWithRecipe",
                 "gregtech/api/metatileentity/implementations/MTEHatchEnergy",
                 "gregtech/api/metatileentity/implementations/MTETieredMachineBlock",
                 "gregtech/api/metatileentity/CommonBaseMetaTileEntity",
                 "gregtech/common/tileentities/generators/MTESteamTurbine",
                 "gregtech/api/covers/CoverRegistry", "gregtech/api/enums/GTValues"),
    "query": ("gregtech/api/recipe/FindRecipeQuery", "gregtech/api/recipe/RecipeMap",
              "gregtech/api/recipe/RecipeMapBackend", "gregtech/api/recipe/RecipeMapBackendProperties",
              "gregtech/api/recipe/maps/FurnaceBackend", "gregtech/api/recipe/maps/NonGTBackend",
              "gregtech/api/util/GTRecipe", "gregtech/api/util/GTUtility", "gregtech/api/util/GTStreamUtil"),
    "ingredients": ("gregtech/api/recipe/lookup/", "gregtech/api/recipe/RecipeMapBackend",
                    "gregtech/api/util/GTOreDictUnificator"),
    "loader": ("com/gtnewhorizon/gtnhmixins/", "org/spongepowered/asm/mixin/", "com/llamalad7/mixinextras/"),
}


def sha(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def signatures(path, prefixes):
    result = {}
    with zipfile.ZipFile(path) as jar:
        for entry in jar.infolist():
            name = entry.filename
            if not name.endswith(".class"):
                continue
            cls = re.sub("^META-INF/versions/[0-9]+/", "", name[:-6])
            if not any(cls.startswith(p) if p.endswith("/") else cls == p or cls.startswith(p + "$")
                       for p in prefixes):
                continue
            if name in result or entry.file_size > 16 * 1024 * 1024:
                raise ValueError("invalid class entry")
            with jar.open(entry) as stream:
                result[name] = hashlib.file_digest(stream, "sha256").hexdigest()
    return result


def review(original, candidate, loader=False, tst=False):
    if loader and tst:
        raise ValueError("one dependency per review")
    known = TST if tst else UNI if loader else GT
    if sha(original) != known:
        raise ValueError("supply the exact reference JAR")
    other = sha(candidate)
    print("Reference SHA-256", known)
    print("Candidate SHA-256", other)
    for name, targets in FIXED.items():
        if loader != (name == "loader") or tst != (name == "array"):
            continue
        old, new = signatures(original, targets), signatures(candidate, targets)
        if not old:
            raise ValueError("missing reference group")
        changed = sorted(k for k in old.keys() | new.keys() if old.get(k) != new.get(k))
        print(name, "reference", len(old), "candidate", len(new), "changed", len(changed))
        for key in changed[:12]:
            if re.fullmatch(r"[a-zA-Z0-9_./$-]+", key):
                print(" ", "removed" if key not in new else "added" if key not in old else "changed", key)
    if known != other:
        print("STOP: unrecognized archive. Inactive even if the selected class bytes match.")
        return 1
    print("PASS: exact archive only. Check the other dependencies and isolate any pack change.")
    return 0


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("reference", type=Path)
    p.add_argument("candidate", type=Path)
    options = p.add_mutually_exclusive_group()
    options.add_argument("--loader", action="store_true", help="review UniMixins instead of GregTech")
    options.add_argument("--tst", action="store_true", help="review TST's BigBroArray and base class")
    a = p.parse_args()
    raise SystemExit(review(a.reference, a.candidate, a.loader, a.tst))
