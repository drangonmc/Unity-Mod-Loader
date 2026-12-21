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
    baseline=read(o.baseline/"original-mixed-98.json")
    assert archive["engine"]==digest and archive["hashesRecheckedAfterRestart"]
    players=("VolumeA","VolumeB")
    extra="014-xaeroworldmap-neoforge-26.2-1.47.2.jar"
    for role in ("server",*players):
        added=archive["matrix"][role]
        assert set(added)-{extra}==set(baseline["matrix"][role]) and extra in added
        assert all(added[n]==v for n,v in baseline["matrix"][role].items())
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
    reference=read(o.runtime/"commands-ref/result.json")
    assert reference["engine"]==digest and reference["cases"]["unity"]==reference["cases"]["reference"]=="originalGold=true replacementGold=false exceptionExecuted=true"
    native=read(o.native/"result.json")
    assert native["engine"]==digest
    for marker in ("ABI original","MOB pitcher","PLAY roundtrip","STORAGE dual"):
        assert any(l.startswith(marker) for l in native["server61"])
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
        files={o.plugins/"result.json":"clipboard-paper-unity.json",o.mixed/"result.json":"mixed-99.json",
               o.native/"result.json":"native-contracts.json",o.runtime/"commands-ref/result.json":"commands-official-neoforge.json",tests/"world-map-persistence.json":"world-map-persistence.json",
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
        template=o.baseline/"reference-fabric-0.5.3.png"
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
            log=o.runtime/"commands-ref"/system/"commands.log"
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

