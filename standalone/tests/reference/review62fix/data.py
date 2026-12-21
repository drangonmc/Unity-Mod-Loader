"""Assert last-good data maps, corrupt TOML recovery and isolation of malformed loot rules."""
import argparse
import json
import shutil
import sys
import time
from pathlib import Path
HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / "contracts62"))
from compare import acceptance, compile_jar

def run(o):
    game = o.out
    (game / "mods").mkdir(parents=True)
    cp = [o.sdk / n for n in ("neo.jar", "neo-loader.jar", "neo-bus.jar", "dist.jar")]
    cp.extend([o.cache / "versions/26.2/server-26.2.jar", *sorted((o.cache / "libraries").rglob("*.jar"))])
    meta = 'modLoader="javafml"\nloaderVersion="[1,)"\nlicense="MIT"\n[[mods]]\nmodId="dataprobe"\nversion="1"\n'
    jar = compile_jar(game / "compile", [HERE / "DataProbe.java"], cp, {"META-INF/neoforge.mods.toml": meta}, "dataprobe.jar")
    shutil.copy2(jar, game / "mods" / jar.name)
    shutil.copy2(o.eula, game / "eula.txt")
    (game / "server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nlevel-type=minecraft:flat\nview-distance=2\nsimulation-distance=2\ngenerate-structures=false\n")
    config = game / "config" / "dataprobe-common.toml"
    config.parent.mkdir()
    broken = b'flag = [ not closed\n'
    config.write_bytes(broken)
    pack = game / "world/datapacks/review"
    def write(path, data):
        path = pack / path
        path.parent.mkdir(exist_ok=True, parents=True)
        path.write_text(data if isinstance(data,str) else json.dumps(data), "utf8")
    write("pack.mcmeta", {"pack":{"description":"Review control","min_format":82,"max_format":180}})
    for table,value in {"waxables":"gold_block","oxidizables":"iron_block","strippables":"bricks"}.items():
        write("data/neoforge/data_maps/block/"+table+".json", {"values":{"minecraft:stone":"minecraft:"+value}})
    write("data/neoforge/data_maps/item/furnace_fuels.json", {"values":{"minecraft:apple":437}})
    data = "data/neoforge/data_maps/item/compostables.json"
    write(data, {"values":{"minecraft:diamond": 0.25}})
    for side in ["forge", "neoforge"]:
        write(f"data/{side}/loot_modifiers/global_loot_modifiers.json", {"entries":["review:skipped","review:invalid"]})
        write("data/review/loot_modifiers/skipped.json", {side + ":conditions":[{"type":side+":false"}], "neoforge:conditions":[{"type":"neoforge:false"}],"type":"review:absent"})
        write("data/review/loot_modifiers/invalid.json", {"type":"review:unsupported"})
    acceptance.EVIDENCE = game
    server = acceptance.Server(game,"data",o.engine,o.cache/"mojang-server-26.2.jar",o.cache)
    observed = []
    def sample(value):
        deadline = time.monotonic() + 22
        while True:
            row = server.send("reviewdatamap", "REVIEW_MAP chance=")
            if "chance="+value+" flag=true" in row:
                observed.append(row.strip());return
            if time.monotonic() > deadline:raise AssertionError(row)
            time.sleep(.2)
    def reload():
        server.send("reload","Reloading")
        server.expect("Loaded [0-9]+ advancements",60)
    try:
        server.expect("Standalone ready",140)
        sample("0.25")
        write(data, {"values":{"minecraft:diamond": 0.75}})
        reload(); sample("0.75")
        write(data, '{"values": {')
        reload(); sample("0.75")
        write(data, {"neoforge:conditions":[{"type":"neoforge:false"}], "values":{"minecraft:diamond": 1}})
        reload(); sample("absent")
    finally:server.close()
    assert broken in [p.read_bytes() for p in config.parent.glob("*.bak")]
    assert "flag" in config.read_text("utf8")
    log=(game/"data.log").read_text("utf8",errors="replace")
    assert "Retaining active data maps" in log and "Skipping invalid" in log
    (game/"result.json").write_text(json.dumps({"engine":acceptance.digest(o.engine),"observed":observed,
        "backupEqual":True,"rawLogSHA256":acceptance.digest(game/"data.log")},indent=2),"utf8")
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for key in ("out","engine","sdk","eula","cache"):p.add_argument("--"+key,required=True,type=lambda x:Path(x).resolve())
    run(p.parse_args())
