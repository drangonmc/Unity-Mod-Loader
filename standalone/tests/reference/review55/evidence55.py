"""Check original inputs, server-authoritative measurements and isolated probes before publishing."""
import hashlib
import json
import re
import shutil
import zipfile
from pathlib import Path


def read(path):
    return json.loads(path.read_bytes())


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def verify(o, ev, engine):
    directory = o.original_matrix
    mixed = read(directory / "result.json")
    baseline = read(o.original_inputs)
    triage = read(o.triage)
    survey = read(o.survey / "result.json")
    names = ("VolumeA", "VolumeB")
    assert mixed["engine"] == engine
    assert mixed["matrix"] == baseline["matrix"] and mixed["plugins"] == baseline["plugins"]
    assert [len(mixed["matrix"][n]) for n in ("server", *names)] == [98, 106, 106]
    assert len(mixed["plugins"]) == 18 and mixed["hashesRecheckedAfterRestart"]
    for name, value in mixed["logs"].items():
        assert digest(directory / name) == value, name
    if getattr(o,"prior_release",None):
        assert survey["before"] == read(o.prior_release / "verified.json")["loaderSHA256"]
        assert triage == read(o.prior_release / "library-preflight-20.json")
    else:
        assert triage["previousEngineSHA256"] == survey["before"]
    assert triage["counts"] == {"common": 7, "client": 8, "datagen": 5}
    assert len({r["owner"] for r in triage["errors"]}) == 20
    mods = directory / "instance/server/mods"
    for name, value in triage["authorArchives"].items():
        assert digest(mods / name) == value
    assert all(not group["newUnexplainedGaps"] for group in survey["groups"].values())
    assert all(group["files"] == 50 for group in survey["groups"].values())
    assert len(mixed["runs"]) == 2
    fresh, restart = mixed["runs"]
    assert fresh["bags"] == restart["restoredBags"] == restart["bags"]
    for index, name in enumerate(names, 6):
        assert list(fresh["bags"][name].values()) == [f"minecraft:diamond*{index}@0"]
    plugins = set()
    for filename in mixed["plugins"]:
        with zipfile.ZipFile(directory / "instance/server/plugins" / filename) as jar:
            descriptor = next(p for p in ("plugin.yml", "paper-plugin.yml") if p in jar.namelist())
            plugin_name = re.search(r"(?m)^name:\s*([^#\r\n]+)", jar.read(descriptor).decode("utf-8-sig"))
            plugins.add(plugin_name[1].strip().strip("'\x22"))
    for phase, row in zip(("fresh", "restart"), mixed["runs"], strict=True):
        lines = (directory / (phase + ".log")).read_text("utf8", errors="replace").splitlines()
        markers = ("TRACK_", "U55_CHEST", "has the following entity data:", "Enabled ", "Saved the game",
                   "Standalone ready", "Standalone stopped", "All dimensions are saved", "joined the game",
                   "propertiesMap", "WorldEdit//com.sk89q.worldedit.world.block.BlockType.computeProperties", "SQLite profile cache")
        excerpt = [line for line in lines if any(marker in line for marker in markers)]
        for marker in ("TRACK_35", "TRACK_37", "TRACK_40", "TRACK_42", "U55_CHEST", "Saved the game", "Standalone stopped"):
            assert any(marker in line for line in excerpt), marker
        (ev / ("original-98-" + phase + "-server.txt")).write_text("\n".join(excerpt) + "\n", "utf8")
        assert row["chestEmeralds"] == 13
        enabled = {line.split("Enabled ", 1)[1].split()[0] for line in mixed["enabledPluginMessages"][phase]}
        assert len(plugins) == 18 and plugins <= enabled, plugins - enabled
        for name in names:
            client = row["clients"][name]
            assert client["gpu"] and client["config"]["controls"] > 0
            stone, path = (row["speeds"][name][surface] for surface in ("stone", "dirt_path"))
            for sample in (stone, path):
                assert sample["forwardTicks"] == 38 and sample["settleTicks"] == 12
                assert sample["server"] > 0 and abs(sample["client"] - sample["server"]) < 0.05
            assert 1.32 < path["server"] / stone["server"] < 1.38
            image = directory / f"{phase}-{name}-path.png"
            assert image.read_bytes().startswith(b"\x89PNG\r\n\x1a\n")
            shutil.copy2(image, ev / ("speed-" + image.name))
    isolated = read(o.native_client / "result.json")
    assert isolated["engine"] == engine
    assert "VANILLA GROUPS REJECTED" in isolated["events"]
    for msg in ("SELECT MODEL", "BLOCK MODEL EVENT", "CLIENT STARTED", "MOVEMENT INPUT", "SHADER AND SKULL", "CLONE",
                "FONT NEO ITEM_COUNT", "FONT NEO TOOLTIP", "FONT FORGE ITEM_COUNT", "FONT FORGE TOOLTIP"):
        assert msg in isolated["client55"], msg
    assert any("add=1 bake=1" in s for s in isolated["server55"])
    assert any("generated sound definition" in s for s in isolated["server55"])
    assert any("HOOKS original offhand stack" in s for s in isolated["server55"])
    predicates = read(o.predicates)
    assert predicates["engine"] == engine and predicates["cases"] == 14 and predicates["output"].startswith("PASS ")
    for source, filename in ((directory / "result.json", "original-mixed-98.json"), (o.triage, "library-preflight-20.json"),
                             (o.predicates, "fabric-conflict-ranges.json")):
        shutil.copy2(source, ev / filename)

