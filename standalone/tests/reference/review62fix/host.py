"""Exercise Bukkit lifecycle, scheduler, command ownership and protected world mutations."""
import argparse
import json
import shutil
import sys
import time
import zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[3]
sys.path.insert(0, str(HERE.parent / "contracts62"))
from compare import acceptance, compile_jar


def fixtures(out):
    dependencies = sorted((ROOT / "standalone/vendor/bukkit").glob("*.jar"))
    control = compile_jar(out / "build", [HERE / "HostProbe.java"], dependencies, {}, "probe.jar")
    with zipfile.ZipFile(control) as jar:
        bytecode = jar.read("qa/hostreview/HostProbe.class")
    jars = []
    definitions = {
        "00control": ("ReviewControl", "commands: {say: {}}"),
        "01broken": ("BrokenLoad", ""),
        "02broken": ("BrokenEnable", ""),
        "03dependent": ("BlockedChild", "depend: [BrokenEnable]"),
        "04missing": ("MissingChild", "depend: [NotInstalled]"),
        "05duplicate": ("ReviewControl", "commands: {say: {}}"),
        "06circle1": ("OneCircle", "depend: [OtherCircle]"),
        "07circle2": ("OtherCircle", "depend: [OneCircle]"),
    }
    for file, (name, metadata) in definitions.items():
        target = out / (file + ".jar")
        with zipfile.ZipFile(target, "w") as z:
            z.writestr("plugin.yml", f"name: {name}\nmain: qa.hostreview.HostProbe\nversion: '1'\napi-version: '26.2'\n{metadata}\n")
            z.writestr("qa/hostreview/HostProbe.class", bytecode)
            z.writestr("pack.mcmeta", "own resource")
        jars.append(target)
    return jars


def run(o):
    o.out.mkdir(parents=True)
    bundle = o.cache / "mojang-server-26.2.jar"
    inputs = fixtures(o.out)
    result = {"engine": acceptance.digest(o.engine), "plugins": {j.name: acceptance.digest(j) for j in inputs}, "hosts": {}}
    for role in ("unity", "paper"):
        game = o.out / role
        plugins = game / "plugins"
        plugins.mkdir(parents=True)
        for j in inputs:
            shutil.copy2(j, plugins / j.name)
        shutil.copy2(o.eula, game / "eula.txt")
        (game / "server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nspawn-protection=0\nlevel-type=minecraft:flat\nview-distance=2\nsimulation-distance=2\ngenerate-structures=false\n")
        args = ["java", "-XX:ActiveProcessorCount=3", "-Xmx1600m", "-Dstdout.encoding=UTF-8"]
        if role == "unity":
            args += ["-Dmc.unity.pluginsDir=" + str(plugins), "-jar", str(o.engine), "--server-jar", str(bundle), "--runtime-dir", str(o.cache), "nogui"]
        else:
            with zipfile.ZipFile(o.paper) as paper:
                sha, _, file = paper.read("META-INF/download-context").decode().strip().split()
            assert acceptance.digest(bundle) == sha
            (game / "cache").mkdir()
            shutil.copy2(bundle, game / "cache" / file)
            args += ["-jar", str(o.paper), "nogui"]
        acceptance.EVIDENCE = game
        server = acceptance.Server(game, "behavior", o.engine, bundle, o.cache, args)
        def say_after(condition, label):
            server.send(f"execute if {condition} run minecraft:say {label}", label)
        try:
            server.expect("Standalone ready" if role == "unity" else "Done \\(", 150)
            server.send("forceload add 0 0")
            server.send("reviewcontrol:say original", "REVIEW_PLUGIN_SAY original")
            server.send("say bare")
            server.send("say veto-probe","REVIEW_CONSOLE_VETO")
            server.send("review-rewrite",r"\[Server\] REVIEW_REWRITTEN")
            server.send("minecraft:say NATIVE_COMMAND", "NATIVE_COMMAND")
            server.send("setblock 8 199 8 minecraft:stone")
            server.send("setblock 8 200 8 minecraft:water")
            server.expect("REVIEW_BLOCKED_FLOW", 35)
            server.send("setblock 3 201 3 minecraft:piston[facing=east]")
            server.send("setblock 4 201 3 minecraft:stone")
            server.send("setblock 2 201 3 minecraft:redstone_block")
            server.expect("REVIEW_BLOCKED_PISTON moved=1", 20)
            say_after("block 9 200 8 minecraft:air", "FLOW_STATE_OK")
            say_after("block 3 201 3 minecraft:piston[extended=false]", "PISTON_STATE_OK")
            say_after("block 4 201 3 minecraft:stone", "PISTON_BLOCK_OK")
            server.send("reviewcontrol:say drain", "REVIEW_DRAIN_STARTED")
        finally:
            server.close()
        log = (game / "behavior.log").read_text("utf8", errors="replace")
        row = {marker: marker in log for marker in ("REVIEW_OWN_RESOURCE_OK", "REVIEW_SYNC_OK", "REVIEW_EXECUTOR_OK",
                "REVIEW_PLUGIN_SAY bare", "REVIEW_DRAIN_FINISHED", "FLOW_STATE_OK", "PISTON_STATE_OK", "PISTON_BLOCK_OK")}
        row["consoleVeto"] = "REVIEW_CONSOLE_VETO" in log and "REVIEW_PLUGIN_SAY veto-probe" not in log
        row["consoleRewrite"] = "[Server] REVIEW_REWRITTEN" in log
        row["logSHA256"] = acceptance.digest(game / "behavior.log")
        result["hosts"][role] = row
        (o.out / "observations.json").write_text(json.dumps(result, indent=2), "utf8")
        if role == "unity":
            assert all(row.values()) and "Invalid dependent enabled:" not in log, row
    (o.out / "result.json").write_text(json.dumps(result, indent=2), "utf8")

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    for key in ("out", "engine", "cache", "eula", "paper"):
        parser.add_argument("--" + key, required=True, type=lambda p: Path(p).resolve())
    run(parser.parse_args())
