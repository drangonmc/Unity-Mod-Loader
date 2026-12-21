"""Compare SDK tools and block adapters, then exercise container transfers in the candidate."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess
import zipfile

HERE = Path(__file__).resolve().parent


def sha(path):
    with path.open("rb") as f:
        return hashlib.file_digest(f, "sha256").hexdigest()


def run(engine, sdk, cache, out):
    out.mkdir(parents=True, exist_ok=True)
    classes = out / "classes"
    classes.mkdir(exist_ok=True)
    vanilla = cache / "versions/26.2/server-26.2.jar"
    libs = [vanilla, *sorted((cache / "libraries").rglob("*.jar"))]
    official = [sdk / f for f in ("forge.jar", "fmlcore.jar", "fmlloader.jar", "bus.jar", "dist.jar")]
    client = cache / "client-home/versions/26.2/26.2.jar"
    client_libs = sorted((cache / "client-home/libraries").rglob("*.jar"))
    source = [HERE / "ForgeApiUtilities.java", HERE / "ForgeApiContainers.java", HERE / "ForgeApiClient.java"]

    def cp(platform):
        return os.pathsep.join(map(str, [classes, *platform, *libs]))

    subprocess.run(["javac", "--release", "25", "-encoding", "UTF-8", "-proc:none",
                    "-cp", cp([*official,client]), "-d", classes, *source], cwd=out, check=True)
    # Forge's live GameData requires the upstream patched server. Only the tested block
    # adapter is swapped for this offline comparison, with the same FluidStack on each side.
    reference = out / "block-adapter.jar"
    member = "net/minecraftforge/fluids/capability/wrappers/FluidBlockWrapper.class"
    with zipfile.ZipFile(official[0]) as src, zipfile.ZipFile(reference, "w") as target:
        raw = src.read(member)
        target.writestr(zipfile.ZipInfo(member), raw)

    def exercise(label, platform, suite, *args):
        dest = out / (label + ".json")
        with (out / (label + ".log")).open("wb") as log:
            res = subprocess.run(["java", "-cp", cp(platform), suite, *args, dest], cwd=out,
                                 stdout=log, stderr=subprocess.STDOUT)
        if res.returncode:
            raise RuntimeError(f"{label} failed. See {out / (label + '.log')}")
        return json.loads(dest.read_bytes())

    utilities = exercise("official-tools", official, "ForgeApiUtilities")
    candidate = exercise("unity-tools", [engine], "ForgeApiUtilities")
    if not utilities or utilities != candidate:
        raise AssertionError("Forge utility observations differ")
    adapter = exercise("upstream-block", [reference, engine], "ForgeApiContainers", "blocks")
    block = exercise("unity-block", [engine], "ForgeApiContainers", "blocks")
    if not adapter or adapter != block:
        raise AssertionError("Forge fluid block observations differ")
    buckets = exercise("unity-buckets", [engine], "ForgeApiContainers", "buckets")
    client_checks = exercise("unity-client", [engine, client, *client_libs], "ForgeApiClient")
    report = {
        "engine": sha(engine), "sdk": {p.name: sha(p) for p in official}, "vanilla": sha(vanilla),
        "sources": {p.name: sha(p) for p in source},
        "consumer": {p.name: sha(p) for p in sorted(classes.glob("ForgeApi*.class"))},
        "upstreamBlockClass": hashlib.sha256(raw).hexdigest(),
        "compared": len(utilities), "sharedFluidStackCompared": len(block),
        "bucketChecks": len(buckets), "clientChecks": len(client_checks), "client": client_checks, "clientJar": sha(client), "utilities": utilities, "block": block, "buckets": buckets,
        "scope": "Offline SDK utilities differential. The block comparison swaps only the unchanged Forge "
                 "FluidBlockWrapper on a shared Unity FluidStack. Bucket, stow and client extension checks run only on Unity."
    }
    (out / "result.json").write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print("Matched", len(utilities), "official utilities and", len(block),
          "block checks with shared FluidStack. Unity bucket checks:", len(buckets), "Unity client checks:", len(client_checks))


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    for key in ("engine", "sdk", "cache", "out"):
        parser.add_argument("--" + key, type=lambda s: Path(s).resolve(), required=True)
    run(**vars(parser.parse_args()))
