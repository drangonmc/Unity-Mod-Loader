"""Test Forge tanks using the exact upstream classes on Unity's common FluidStack data layer."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess
import zipfile

from ForgeApiCompare import sha

HERE = Path(__file__).resolve().parent
TYPES = (
    "FluidActionResult", "FluidUtil", "IFluidTank", "capability/IFluidHandler",
    "capability/IFluidHandler$FluidAction", "capability/templates/EmptyFluidHandler",
    "capability/templates/VoidFluidHandler", "capability/templates/FluidTank",
)


def run(engine, sdk, cache, out):
    out.mkdir(parents=True, exist_ok=True)
    classes = out / "classes"
    classes.mkdir(exist_ok=True)
    sdk_jar = sdk / "forge.jar"
    original = out / "upstream-tanks.jar"
    sources = {}
    with zipfile.ZipFile(sdk_jar) as sdk_file, zipfile.ZipFile(original, "w") as artifact:
        for name in TYPES:
            member = "net/minecraftforge/fluids/" + name + ".class"
            data = sdk_file.read(member)
            artifact.writestr(zipfile.ZipInfo(member), data)
            sources[name] = hashlib.sha256(data).hexdigest()
    vanilla = cache / "versions/26.2/server-26.2.jar"
    libraries = sorted((cache / "libraries").rglob("*.jar"))
    source = HERE / "ForgeApiFluid.java"

    def cp(platform):
        return os.pathsep.join(map(str, [classes, *platform, vanilla, *libraries]))

    subprocess.run(["javac", "-encoding", "UTF-8", "-proc:none", "--release", "25",
                    "-cp", cp([sdk_jar]), "-d", classes, source], cwd=out, check=True)
    checks = {}
    for name, platform in (("upstream-tanks", [original, engine]), ("unity", [engine])):
        result = out / (name + ".json")
        with (out / (name + ".log")).open("wb") as log:
            subprocess.run(["java", "-cp", cp(platform), "ForgeApiFluid", result],
                           cwd=out, stdout=log, stderr=subprocess.STDOUT, check=True)
        checks[name] = json.loads(result.read_bytes())
    if not checks["upstream-tanks"] or checks["upstream-tanks"] != checks["unity"]:
        raise AssertionError("Forge tank behavior differs")
    report = {
        "engine": sha(engine), "forgeSdk": sha(sdk_jar), "upstreamClasses": sources,
        "source": sha(source), "consumer": sha(classes / "ForgeApiFluid.class"),
        "cases": len(checks["unity"]), "observations": checks["unity"],
        "scope": "Standalone tank and transfer behavior. Both paths use Unity FluidStack and vanilla registries. "
                 "The NBT and codec checks validate Unity round trips only. This does not start an FML server."
    }
    (out / "result.json").write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print("Matched", report["cases"], "observations with shared FluidStack data layer")


if __name__ == "__main__":
    p = argparse.ArgumentParser()
    for name in ("engine", "sdk", "cache", "out"):
        p.add_argument("--" + name, type=lambda s: Path(s).resolve(), required=True)
    run(**vars(p.parse_args()))
