"""Compile one contract fixture with NeoForge's real SDK and compare its output with the shipped JAR."""
from pathlib import Path
import argparse
import hashlib
import json
import os
import subprocess

HERE = Path(__file__).resolve().parent


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def classpath(jars):
    return os.pathsep.join(map(str, jars))


def run(args):
    args.out.mkdir(parents=True, exist_ok=True)
    classes = args.out / "test-classes"
    classes.mkdir(exist_ok=True)
    fixture = HERE / "NeoApiCases.java"
    reference = [args.sdk / name for name in ("neo.jar", "neo-loader.jar", "neo-bus.jar", "dist.jar")]
    libraries = [args.cache / "versions/26.2/server-26.2.jar", *sorted((args.cache / "libraries").rglob("*.jar"))]
    env = dict(os.environ, TEMP=str(args.out), TMP=str(args.out))
    with (args.out / "javac.log").open("wb") as log:
        subprocess.run(["javac", "--release", "25", "-encoding", "UTF-8", "-proc:none",
                        "-cp", classpath(reference + libraries), "-d", classes, fixture],
                       check=True, env=env, cwd=args.out, stdout=log, stderr=subprocess.STDOUT)
    results = {}
    for role, platform in (("official", reference), ("unity", [args.engine])):
        observed = args.out / (role + ".json")
        with (args.out / (role + ".log")).open("wb") as log:
            subprocess.run(["java", "-Djava.io.tmpdir=" + str(args.out), "-XX:-UsePerfData", "-cp",
                            classpath([classes, *platform, *libraries]), "qa.review70.NeoApiCases", observed],
                           env=env, cwd=args.out, check=True, stdout=log, stderr=subprocess.STDOUT)
        results[role] = json.loads(observed.read_bytes())
    if not results["official"] or results["unity"] != results["official"]:
        raise AssertionError("NeoForge SDK and Unity differ. See official.json and unity.json.")
    summary = {"engine": sha(args.engine), "sdk": {f.name: sha(f) for f in reference}, "source": sha(fixture),
               "testClasses": {f.relative_to(classes).as_posix(): sha(f) for f in sorted(classes.rglob("*.class"))},
               "matchingAssertions": len(results["official"]), "identical": True, "results": results}
    (args.out / "result.json").write_text(json.dumps(summary, indent=2) + "\n", "utf8")
    print(f'NeoForge API: {summary["matchingAssertions"]} matching assertions')


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    for option in ("engine", "sdk", "cache", "out"):
        parser.add_argument("--" + option, type=lambda arg: Path(arg).resolve(), required=True)
    run(parser.parse_args())
