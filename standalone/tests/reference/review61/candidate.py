"""Collect hash-bound development evidence; the official-release gate is independent of this candidate."""
import argparse
import csv
import hashlib
import json
from pathlib import Path
import shutil
import tempfile
import zipfile
import sys
from PIL import Image
import numpy as np

HERE=Path(__file__).resolve().parent
ROOT=HERE.parents[3]
def read(path):return json.loads(path.read_bytes())
def write(path,value):path.write_text(json.dumps(value,ensure_ascii=False,indent=2)+"\n","utf8")
def sha(path):
    with path.open("rb") as stream:return hashlib.file_digest(stream,"sha256").hexdigest()

def collect(o):
    digest=sha(o.engine)
    archive=read(o.mixed/"result.json")
    extended=getattr(o,"extensions",False)
    baseline=read(o.baseline/("mixed-99.json" if extended else "original-mixed-98.json"))
    assert archive["engine"]==digest and archive["hashesRecheckedAfterRestart"]
    players=("VolumeA","VolumeB")
    tested=read(HERE.parent/"extensions61/originals.json") if extended else {}
    extra=set(tested) if extended else {"014-xaeroworldmap-neoforge-26.2-1.47.2.jar"}
    for role in ("server",*players):
        added=archive["matrix"][role]
        assert set(added)==set(baseline["matrix"][role])|extra and not (extra & set(baseline["matrix"][role]))
        assert all(added[n]==v for n,v in baseline["matrix"][role].items())
        for n,v in tested.items():assert added[n]==v["sha512"]
    assert archive["plugins"]==baseline["plugins"] and len(archive["plugins"])==18
    assert all(sha(o.mixed/name)==value for name,value in archive["logs"].items())
    fresh,restart=archive["runs"]
    assert fresh["bags"]==restart["restoredBags"]==restart["bags"]
    plugins=read(o.plugins/"result.json")
    assert plugins["engine"]==digest
    for host in ("paper","unity"):
        for action,steps in (("write",["pasted","undo","redo"]),("read",["persisted"])):
            row=plugins["cases"][host+"-"+action]
            assert row["worldEdit"].startswith("active ") and "waterlogged" in row["worldEdit"]
            assert row["clipboard"]==steps
    command_trial=o.runtime/("commands-reference" if extended else "commands-ref")
    reference=read(command_trial/"result.json")
    assert reference["engine"]==digest and reference["cases"]["unity"]==reference["cases"]["reference"]=="originalGold=true replacementGold=false exceptionExecuted=true"
    if extended:
        circuit=read(o.runtime/"persisted-wire/result.json")
        assert circuit["engine"]==digest and circuit["bags"]==archive["runs"][1]["bags"]
        assert [(r["controlledBy"],r["powered"]) for r in circuit["runs"]]==[("VolumeB",True),("VolumeA",False)]
        for step in circuit["runs"]:
            assert set(step["clients"])==set(players) and all("power="+str(step["powered"]).lower() in s for s in step["clients"].values())
        assert all(sha(o.runtime/"persisted-wire"/name)==v for name,v in circuit["logs"].items())
        controls=read(o.runtime/"author-contracts/result.json")
        assert controls["engine"]==digest and set(controls["results"])=={"neo","forge"}
        seen={}
        for row in controls["results"].values():
            assert row["official"]==row["unity"]
            seen.update(row["authors"])
        assert seen=={n:v["sha256"] for n,v in tested.items()}
        assert "itemFuel=300 furnaceFuel=300" in controls["results"]["forge"]["unity"]
        assert "wire=east-side" in controls["results"]["neo"]["unity"] and "damage=1" in controls["results"]["neo"]["unity"]
        for phase,run in zip(("fresh","restart"),archive["runs"],strict=True):
            obs=run["extensionActions"]
            assert set(obs["wire"])==set(players) and all("east=side" in x and "north=side" in x for x in obs["wire"].values())
            assert set(obs["pistonHead"])==set(players) and all("piston_head" in x for x in obs["pistonHead"].values())
            assert all("minecraft:air" in x for x in obs["pistonDestination"].values())
            assert all("gircredstone:emitter" in x for x in obs["emitter"].values())
            assert "minecraft:iron_ingot" in obs["serverFurnace"] and "xLinkedPos: 43" in obs["serverEmitter"]
            if phase=="fresh":assert "lit_total_time: 300" in obs["fuelWhenLit"] and "linkingToolTag" in obs["selectedAfterFirstUse"]
    native=read(o.native/"result.json")
    assert native["engine"]==digest
    for marker in ("ABI original","MOB pitcher","PLAY roundtrip","STORAGE dual"):
        assert any(l.startswith(marker) for l in native["server61"])
    if extended:assert any("EXTENSIONS selected drop veto" in marker for marker in native["server61"])
    assert all((o.runtime/(name+".passed")).read_text()==digest for name in
               ("mixed55","native","plugins","neoforge","fabric","transfer","language","stock","paper","bounds"))
    tests=o.work
    sdk=read(tests/"sdk/sdk-coverage.json")
    assert sdk["engine"]==digest and not sdk["releaseTagEligible"]
    static=read(tests/"survey/result.json")
    assert static["after"]==digest and all(g["files"]==50 and not g["newUnexplainedGaps"] for g in static["groups"].values())
    audit=read(tests/"audit.json");assert audit["sha256"]==digest and not any(audit["matches"].values()) and not audit["missingOrChangedSources"]
    assert read(tests/"adapters/result.json")["loaderSHA256"]==digest
    assert read(o.runtime/"stock-rebuild/vanilla/result.json")["engine"]==digest
    for platform in ("forge","neo"):
        upstream=read(tests/(platform+"-junit")/"result.json")
        assert upstream["engine"]==digest
        a,b=upstream["cases"]["official"],upstream["cases"]["unity"]
        assert a["exit"]==b["exit"]==0 and a["tests"]==b["tests"] and a["passed"]==len(a["tests"])
    store=read(tests/"world-map-persistence.json")
    assert sha(o.engine)==read(tests/"clean-source.json")["loaderSHA256"]
    assert read(o.runtime/"metadata/result.json")["engine"]==digest
    assert store["engine"]==digest and all(store["unchangedRegions"][name] for name in players)
    with tempfile.TemporaryDirectory(dir=o.out.parent) as temp:
        ev=Path(temp);pictures={}
        for phase,row in zip(("fresh","restart"),archive["runs"],strict=True):
            assert row["chestEmeralds"]==13
            for player in players:
                client=row["clients"][player];snap=o.mixed/(phase+"-"+player+"-worldmap.png")
                assert client["map"]["screen"]=="xaero.map.gui.GuiMap" and sha(snap)==client["map"]["imageSHA256"]
                rgb=np.asarray(Image.open(snap).convert("RGB"),dtype=int)
                assert rgb.shape==(540,960,3)
                rr,gg,bb=np.moveaxis(rgb,-1,0)
                terrain=int(((gg>rr+14)&(rr>bb+8)).sum())
                center=rgb[240:302,452:507];arrow=int(((center[:,:,0]>center[:,:,1]*2)&(center[:,:,0]>90)).sum())
                labels=int((rgb[:53].min(axis=2)>185).sum())
                assert terrain>10000 and arrow>20 and labels>80,(snap,terrain,arrow,labels)
                pictures[snap.name]=dict(terrainPixels=terrain,centerMarkerPixels=arrow,textAndCompassPixels=labels,sha256=sha(snap))
                shutil.copy2(snap,ev/snap.name)
        write(ev/"map-pixels.json",pictures)
        files={o.plugins/"result.json":"clipboard-paper-unity.json",o.mixed/"result.json":("mixed-102.json" if extended else "mixed-99.json"),
               o.native/"result.json":"native-contracts.json",command_trial/"result.json":"commands-official-neoforge.json",tests/"world-map-persistence.json":"world-map-persistence.json",
               tests/"sdk/sdk-coverage.json":"sdk-coverage.json",tests/"sdk-before/sdk-coverage.json":"sdk-baseline.json",tests/"sdk/sdk-symbols.tsv":"sdk-symbols.tsv",tests/"upstream-methods/result.json":"upstream-executed-methods.json",
               tests/"upstream-methods/forge/methods.tsv":"forge-executed-methods.tsv",tests/"upstream-methods/neoforge/methods.tsv":"neoforge-executed-methods.tsv",
               tests/"sdk/upstream-to-vanilla.tsv":"upstream-to-vanilla.tsv",tests/"sdk/sdk-inputs.tsv":"sdk-inputs.tsv",tests/"sdk-upstream-sources.json":"sdk-upstream-sources.json",tests/"sdk/sdk-gap-by-package.tsv":"sdk-gap-by-package.tsv",tests/"upstream-suite-index.json":"upstream-suite-index.json",
               tests/"survey/result.json":"static-comparison.json",tests/"audit.json":"production-audit.json",tests/"owners.json":"author-symbols.json",
               tests/"adapters/result.json":"adapter-rebuild.json",tests/"grief-anchors.json":"grief-anchors.json",
               tests/"version-ranges.json":"version-ranges.json",tests/"forge-junit/result.json":"forge-upstream-tests.json",
               tests/"neo-junit/result.json":"neoforge-upstream-tests.json",o.runtime/"metadata/result.json":"forge-spi-behavior.json",tests/"clean-source.json":"clean-source.json",
               ROOT/"MAINTENANCE.md":"maintenance.md",ROOT/"README.md":"compatibility.md"}
        sys.path.insert(0,str(HERE.parent/"purity"))
        from pixels import check as check_overlay
        if extended:
            for name in ("author-extension-uses.tsv","block-item-coverage.json"):
                files[tests/name]=name
            files[o.runtime/"author-contracts/result.json"]="extension-platform-reference.json"
            transcripts=read(o.runtime/"author-contracts/transcripts.json")
            for platform,terms in controls["results"].items():
                for host in ("official","unity"):
                    assert "U61 EXT "+terms[host] in transcripts[platform+"-"+host]["line"]
            files[o.runtime/"author-contracts/transcripts.json"]="extension-platform-logs.json"
            files[o.runtime/"persisted-wire/result.json"]="wireless-saved-link.json"
            log=o.runtime/"persisted-wire/post-restart.log"
            signals=[s for s in log.read_text("utf8",errors="replace").splitlines() if "[Server] EXT_REMOTE_" in s and "[CommandsSpy]" not in s]
            assert any("EXT_REMOTE_0" in s for s in signals) and any("EXT_REMOTE_1" in s for s in signals)
            (ev/"wireless-saved-link-server.txt").write_text("\n".join(signals)+"\n"+sha(log)+"  server.log\n","utf8")
            initial=o.runtime/"first-matrix/extensions-run"
            if (initial/"result.json").is_file():
                prior=read(initial/"result.json")
                snap=initial/"restart-VolumeB-worldmap.png"
                assert prior["engine"]==digest and prior["matrix"]==archive["matrix"]
                assert sha(snap)==prior["runs"][1]["clients"]["VolumeB"]["map"]["imageSHA256"]
                files[snap]="initial-underground-worldmap.png"
            for phase in ("fresh","restart"):
                log=o.mixed/(phase+".log")
                rows=[l for l in log.read_text("utf8",errors="replace").splitlines() if ("[Server] EXT_" in l or
                      "xLinkedPos" in l or "lit_total_time" in l or "linkingToolTag" in l) and "[CommandsSpy]" not in l]
                (ev/("extensions-"+phase+"-server.txt")).write_text("\n".join(rows)+"\n"+sha(log)+"  server.log\n","utf8")
        template=o.baseline/("fabric-fresh-VolumeA-recipe.png" if extended else "reference-fabric-0.5.3.png")
        for name in ("neo","fabric"):
            folder=o.runtime/("neoforge" if name=="neo" else name)
            files[folder/"result.json"]=name+"-mixed.json"
            verified=read(folder/"result.json")
            assert verified["engine"]==digest and all(sha(folder/n)==v for n,v in verified["logs"].items())
            screenshots=sorted(p for p in folder.glob("*.png") if p.stem.endswith(("-search","-recipe")))
            pixels={p.name:check_overlay(p,template) for p in screenshots}
            assert len(pixels)==8 and all(r["searchTextIoU"]>.94 and r["ironIconMatch"]>.94 for r in pixels.values())
            write(ev/(name+"-pixels.json"),pixels)
            for screenshot in screenshots:files[screenshot]=name+"-"+screenshot.name
        for case in ("independent","together"):
            log=o.runtime/"transfer"/case/"server.log"
            lines=log.read_text("utf8",errors="replace").splitlines()
            marker=next(l for l in lines if "U61 FABRIC caught entrypoint failure, retained key and cause" in l)
            (ev/("fabric-entrypoint-"+case+".txt")).write_text(marker+"\n"+sha(log)+"  server.log\n","utf8")
        files[o.runtime/"transfer/result.json"]="fabric-transfer.json"
        files[o.runtime/"stock-rebuild/vanilla/result.json"]="vanilla-clients.json"
        for host in ("unity","paper"):
            for phase in ("write","read"):
                log=o.plugins/host/(phase+".log")
                excerpts=[line for line in log.read_text("utf8",errors="replace").splitlines()
                          if any(m in line for m in ("U61 EDIT","U61_STATE_","U60 EDIT active","U60 PROFILE"))]
                assert any("U61_STATE_"+phase in line for line in excerpts)
                (ev/(host+"-clipboard-"+phase+".txt")).write_text("\n".join(excerpts)+"\n"+sha(log)+"  server.log\n","utf8")
        for system in ("reference","unity"):
            log=command_trial/system/"commands.log"
            excerpts=[line for line in log.read_text("utf8",errors="replace").splitlines()
                      if "U61 REFERENCE originalGold=" in line or "U61 cancelled with cause" in line]
            assert any("U61 REFERENCE" in line for line in excerpts) and any("cancelled with cause" in line for line in excerpts)
            (ev/("commands-"+system+".txt")).write_text("\n".join(excerpts)+"\n"+sha(log)+"  commands.log\n","utf8")
        for name in ("paper","language","bounds"):
            files[o.runtime/name/"result.json"]=name+".json"
        for source,name in files.items():shutil.copy2(source,ev/name)
        from importlib.util import spec_from_file_location,module_from_spec
        spec=spec_from_file_location("rankings",HERE.parent/"review41/ranking.py");module=module_from_spec(spec);spec.loader.exec_module(module)
        write(ev/"top20.json",module.rankings(tests/"survey"))
        write(ev/"candidate.json",dict(version="0.6.1-Beta candidate",loaderSHA256=digest,tagCreated=False,
              allOfficialBehaviorVerified=False,files={p.name:sha(p) for p in sorted(ev.iterdir())}))
        with zipfile.ZipFile(o.out,"w") as z:
            for p in sorted(ev.iterdir()):z.writestr(zipfile.ZipInfo(p.name,(2026,1,1,0,0,0)),p.read_bytes(),compress_type=zipfile.ZIP_DEFLATED)
        with zipfile.ZipFile(o.out) as z:
            assert z.testzip() is None
            for p in ev.iterdir():assert z.read(p.name)==p.read_bytes()
        shutil.copytree(ev,o.out.parent/"evidence",dirs_exist_ok=True)

if __name__=="__main__":
    p=argparse.ArgumentParser()
    for key in ("work","engine","runtime","mixed","native","plugins","out","baseline"):p.add_argument("--"+key,required=True,type=lambda v:Path(v).resolve())
    collect(p.parse_args())

