"""Identical mod bytes exercise a real reload or an enchanted tool on both hosts."""
import argparse
import json
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / "contracts62"))
from compare import compile_jar, harness

def run(o):
    o.out.mkdir(parents=True)
    neo = o.platform == "neo"
    libs = [o.cache / "versions/26.2/server-26.2.jar", *sorted((o.cache / "libraries").rglob("*.jar"))]
    sdk = ["neo.jar", "neo-loader.jar", "neo-bus.jar", "dist.jar"] if neo else ["forge.jar", "fmlloader.jar", "fmlcore.jar", "javafmllanguage.jar", "bus.jar", "dist.jar"]
    mod = "repairprobe" if neo else "syncprobe"
    metadata = f'modLoader="javafml"\nloaderVersion="[1,)"\nlicense="MIT"\n[[mods]]\nmodId="{mod}"\nversion="1"\n'
    jar = compile_jar(o.out / "fixture", [HERE / ("MendingProbe.java" if neo else "SyncProbe.java")],
        [*(o.sdk / name for name in sdk), *libs], {"META-INF/" + ("neoforge.mods.toml" if neo else "mods.toml"): metadata}, mod + ".jar")
    o.author = []
    result = harness.pair(o, jar, "REPAIR62" if neo else "FORGESYNC62", ["official", "unity"], lambda host, game: [])
    (o.out / "result.json").write_text(json.dumps(result, indent=2), "utf8")

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    for key in ("out", "engine", "sdk", "reference", "eula", "cache"):
        parser.add_argument("--" + key, required=True, type=lambda p: Path(p).resolve())
    parser.add_argument("--platform", choices=["forge", "neo"], required=True)
    run(parser.parse_args())
