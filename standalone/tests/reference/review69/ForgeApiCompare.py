"""Compile one Forge inventory consumer and compare it on the official and candidate class paths."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess

HERE = Path(__file__).resolve().parent


def sha(path):
    with path.open("rb") as f:
        return hashlib.file_digest(f, "sha256").hexdigest()


def run(engine, sdk, cache, out):
    out.mkdir(parents=True, exist_ok=True)
    classes = out / "classes"
    classes.mkdir(exist_ok=True)
    java = HERE / "ForgeApiInventory.java"
    original = [sdk / n for n in ("forge.jar", "fmlloader.jar", "fmlcore.jar", "bus.jar", "dist.jar")]
    vanilla = cache / "versions/26.2/server-26.2.jar"
    libraries = sorted((cache / "libraries").rglob("*.jar"))

    def cp(platform):
        return os.pathsep.join(map(str, [classes, *platform, vanilla, *libraries]))

    subprocess.run(["javac", "-encoding", "UTF-8", "-proc:none", "--release", "25",
                    "-cp", cp(original), "-d", classes, java], cwd=out, check=True)
    checks = {}
    for name, platform in (("official", original), ("unity", [engine])):
        result = out / (name + ".json")
        with (out / (name + ".log")).open("wb") as log:
            subprocess.run(["java", "-cp", cp(platform), "ForgeApiInventory", result],
                           cwd=out, stdout=log, stderr=subprocess.STDOUT, check=True)
        checks[name] = json.loads(result.read_bytes())
    if not checks["official"] or checks["official"] != checks["unity"]:
        raise AssertionError("Forge item wrapper behavior differs")
    report = {
        "engine": sha(engine),
        "official": {p.name: sha(p) for p in original},
        "server": sha(vanilla),
        "source": sha(java),
        "consumer": {p.name: sha(p) for p in sorted(classes.glob("ForgeApiInventory*.class"))},
        "compared": len(checks["unity"]),
        "observations": checks["unity"],
        "scope": "Offline SDK comparison: combined, ranged, empty, sided, container, recipe and stacked insertion paths."
    }
    (out / "result.json").write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print("Matched", report["compared"], "Forge inventory observations")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    for key in ("engine", "sdk", "cache", "out"):
        parser.add_argument("--" + key, type=lambda s: Path(s).resolve(), required=True)
    run(**vars(parser.parse_args()))
