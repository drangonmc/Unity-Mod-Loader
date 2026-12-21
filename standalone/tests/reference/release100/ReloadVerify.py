"""Run reload checks against the actual loader plus the two SDK spawn predicate implementations."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess

HERE = Path(__file__).resolve().parent


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def run(o):
    o.out.mkdir(parents=True, exist_ok=True)
    classes = o.out / "classes"
    classes.mkdir(exist_ok=True)
    env = dict(os.environ, TEMP=str(o.out), TMP=str(o.out))
    libs = [o.cache / "versions/26.2/server-26.2.jar", *sorted((o.cache / "libraries").rglob("*.jar"))]

    def check(command, label):
        with (o.out / (label + ".log")).open("wb") as log:
            subprocess.run(command, cwd=o.out, env=env, stdout=log, stderr=subprocess.STDOUT, check=True, timeout=150)

    def cp(items):
        return os.pathsep.join(map(str, items))

    sources = [HERE / "ReloadChecks.java", HERE / "ReloadSpawn.java"]
    check(["javac", "--release", "25", "-encoding", "UTF-8", "-proc:none", "-cp", cp([o.engine, *libs]),
           "-d", classes, *sources], "compile")
    java = ["java", "-XX:-UsePerfData", "-Djava.io.tmpdir=" + str(o.out), "-cp"]
    receipt = o.out / "observed.json"
    check([*java, cp([classes, o.engine, *libs]), "mc.unity.adapter.neoforge.ReloadChecks", receipt], "reload")
    observations = json.loads(receipt.read_bytes())
    implementations = {
        "forge": (o.sdk / "forge.jar", "net.minecraftforge.event.entity.SpawnPlacementRegisterEvent$MergedSpawnPredicate"),
        "neoforge": (o.sdk / "neo.jar", "net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent$MergedSpawnPredicate"),
        "unity": (o.engine, "mc.unity.core.SpawnRules$Row"),
    }
    predicate = {}
    for label, (jar, name) in implementations.items():
        check([*java, cp([classes, jar, *libs]), "qa.release100.ReloadSpawn", name], "spawn-" + label)
        lines = (o.out / ("spawn-" + label + ".log")).read_text("utf8", errors="replace").splitlines()
        predicate[label] = [line.split("REPLACE=", 1)[1] for line in lines if "REPLACE=" in line]
    if len(predicate["unity"]) != 2 or not predicate["forge"] == predicate["neoforge"] == predicate["unity"]:
        raise ValueError(predicate)
    result = {"engine": digest(o.engine), "sources": {s.name: digest(s) for s in sources},
              "inputs": {label: digest(jar) for label, (jar, _) in implementations.items()},
              "checks": len(observations), "observations": observations, "spawn": predicate}
    (o.out / "result.json").write_text(json.dumps(result, indent=2) + "\n", "utf8")
    print("Reload checks", len(observations), "spawn predicates match on Forge, NeoForge and Unity")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    for key in ("engine", "cache", "sdk", "out"):
        parser.add_argument("--" + key, type=lambda value: Path(value).resolve(), required=True)
    run(parser.parse_args())
