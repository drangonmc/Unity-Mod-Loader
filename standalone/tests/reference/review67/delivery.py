"""Verify stopped saves independently, bind all evidence to the tested binary, and package the candidate."""
import argparse, hashlib, json, os, re, shutil, subprocess, sys, zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
ROOT=HERE.parents[3]
sys.path.insert(0,str(HERE.parent/"review60"))
import clean_rebuild

def digest(path,algorithm="sha256"):
    with path.open("rb") as stream:return hashlib.file_digest(stream,algorithm).hexdigest()

def read(path):return json.loads(path.read_bytes())
def write(path,value):path.write_text(json.dumps(value,indent=2,ensure_ascii=False)+"\n","utf8")

def build(o):
    test=o.run;work=o.build.parent;engine=next(o.build.glob("unity-loader*.jar"));dest=o.delivery
    evidence=dest/"evidence";evidence.mkdir(exist_ok=True,parents=True)
    result=read(test/"result.json"); assert result["engine"]==digest(engine)
    matrix=read(test/"matrix.json");assert [len(matrix[k]) for k in ("server","VolumeA","VolumeB")]==[108,116,116]
    metadata=read(o.metadata);author,=metadata["files"]
    for name,expected in matrix.items():
        directory=test/"instance"/name/"mods"
        assert {p.name:digest(p,"sha512") for p in directory.glob("*.jar")}==expected
        assert expected[author["filename"]]==author["hashes"]["sha512"]
    plugins=test/"instance/server/plugins"
    assert len(result["plugins"])==18 and all(digest(plugins/f,"sha512")==v for f,v in result["plugins"].items())
    assert {p.name for p in plugins.glob("*.jar")}==set(result["plugins"])|{"bulk-probe.jar"}
    probe=plugins/"bulk-probe.jar"
    assert result["observer"]==digest(probe)
    # Bind the archived test source to the exact observer executed by both clients.
    import tempfile
    sys.path[:0]=[str(HERE.parent/"contracts62"),str(HERE.parent),str(HERE.parents[1])]
    from compare import compile_jar
    libs=[engine,*sorted((HERE.parents[2]/"vendor/bukkit").glob("*.jar")),o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    with tempfile.TemporaryDirectory(dir=work/"tmp") as temp, zipfile.ZipFile(probe) as original:
        built=compile_jar(Path(temp),[HERE/"BulkProbe.java"],libs,{"plugin.yml":original.read("plugin.yml")},"bulk-probe.jar")
        assert digest(built)==result["observer"],"Observer source differs from the live run"
    assert set(result["runs"])=={"fresh","restart"}
    fresh=result["runs"]["fresh"];restart=result["runs"]["restart"]
    assert fresh["bags"]==restart["bags"] and fresh["serverInventory"]==restart["serverInventory"]
    assert fresh["competitorBag"]["2"]=="minecraft:amethyst_shard*32@0"
    assert fresh["chainBag"]["3"]=="minecraft:amethyst_shard*64@0"
    assert fresh["bags"]["VolumeB"]["2"]=="minecraft:amethyst_shard*32@0"
    raw=(test/"fresh.log").read_text("utf8")
    assert "U67_REFUSED Inventory network topology changed" in raw and "U67_REFUSED Item transfer route or stock changed before commit" in raw
    for action,amount in [("chain-pull",64),("chain-push",64),("forward",64),("reverse",64),("reverse",7),("hold-forward",7),("forward",7),("forward",0)]:
        assert any(o["action"]==action and o["movedOrQuoted"]==amount for o in fresh["operations"]),(action,amount)
    extra=fresh["forgeFixture"];assert extra>64
    for stage,(draw,barrel) in {"forge-seven-free":(extra,64),"forge-limited":(extra+7,57),
        "fixture-returned":(7,57),"before-full-reverse":(0,64),"seed":(64,0),"forge-call-extract":(0,0),"forge-call-insert":(64,0),"standard-move":(0,64),
        "standard-stacking":(64,0),"aborted":(64,0),"unrelated-same-chunk":(0,64),"broken-route":(0,64),"reconnected":(64,0),
        "seven-free":(64,57),"partial-abort":(64,57),"partial-commit":(57,64),"full-target":(57,64),"rival-kept-half":(57,32),"restored":(57,32)}.items():
        state=(restart if stage=="restored" else fresh)["views"][stage]
        assert f"drawer={draw} controller={draw} barrel={barrel}" in state["server"]
        assert {(v["player"],v["drawer"],v["barrel"]) for v in state["clients"]}=={(n,draw,barrel) for n in ("VolumeA","VolumeB")}
    assert set(fresh["gpu"])==set(restart["gpu"])=={"VolumeA","VolumeB"}
    def copy(src,relative):
        target=evidence/relative;target.parent.mkdir(parents=True,exist_ok=True);shutil.copyfile(src,target)
    names={}
    for name in result["plugins"]:
        with zipfile.ZipFile(plugins/name) as z:
            descriptor=z.read("plugin.yml").decode("utf-8-sig")
            names[name]=re.search(r"(?m)^name\s*:\s*([^\r\n#]+)",descriptor)[1].strip().strip(chr(39)+chr(34))
    enabled={}
    for phase in ("fresh","restart"):
        log=(test/(phase+".log")).read_text("utf8")
        enabled[phase]=sorted(set(re.findall(r"mc\.unity\.plugins\.Host enable\s+[^\n]*?Enabled ([^ \n]+)",log)))
        assert (set(names.values()) | {"BulkProbe"}) <= set(enabled[phase])
    write(evidence/"enabled-plugins.json",{"original":names,"observed":enabled})
    seen = {}
    for key, sample in (("worldEditProperty", "WorldEdit needs an update to support IntegerSetProperty"),
                        ("tinyPipesLoot", "tinypipes:blocks/debug_energy_cell")):
        seen[key] = [line for line in raw.splitlines() if sample in line][:2]
    write(evidence/"startup-observations.json",seen)
    for f in test.glob("*.log"):copy(f,Path("session")/f.name)
    for f in ("fresh.json","restart.json","result.json","matrix.json"):copy(test/f,Path("session")/f)
    for f in ("BulkProbe.java","PrefixContract.java","RouteAnchors.java","session.py","SavedBulk.java","AUDIT.md"):copy(HERE/f,Path("protocol")/f)
    ordered=work/"runs"/"ordered-topology"/"pilot.log"
    orderedLog=ordered.read_text("utf8")
    start=orderedLog.index("U67 hold-forward actor=CONSOLE amount=64")
    edited=orderedLog.index("Changed the block at 29, 201, 12",start)
    done=orderedLog.index("U67 finish actor=CONSOLE amount=64",edited)
    broken=orderedLog.index("Changed the block at 18, 201, 10",done)
    assert orderedLog.index("U67_REFUSED Inventory network topology changed",broken)>broken
    assert "U67 finish actor=CONSOLE amount=0 drawer=0 controller=0 barrel=64" in orderedLog[broken:]
    copy(ordered,"ordered-topology.log")
    copy(o.metadata,"authors/storage-drawers.json")
    native_tom,=[name for name in matrix["server"] if "toms_storage" in name.lower()]
    tom_metadata=o.metadata.with_name("toms-version.json")
    assert any(f["filename"]==native_tom and f["hashes"]["sha512"]==matrix["server"][native_tom]
               for f in read(tom_metadata)["files"])
    copy(tom_metadata,"authors/toms-storage.json")
    reader=work/"tmp"/"save-reader";reader.mkdir(parents=True,exist_ok=True)
    libs=[o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    cp=os.pathsep.join(map(str,[reader,*libs]))
    subprocess.run(["javac","-proc:none","--release","25","-cp",cp,"-d",reader,HERE/"SavedBulk.java",HERE.parent/"review30/SavedWorld.java"],check=True)
    disk=evidence/"disk.json"
    subprocess.run(["java","-cp",cp,"SavedBulk",test/"instance/server/world",disk],check=True)
    closed=read(disk);assert closed["bags"]==restart["bags"]
    bags=sum(int(v.split("*")[1].split("@")[0]) for bag in closed["bags"].values() for v in bag.values() if v.startswith("minecraft:amethyst_shard*"))
    assert (closed["blocks"]["drawerShards"],closed["blocks"]["barrelShards"],bags)==(57,32,32)
    assert closed["blocks"]["drawerShards"]+closed["blocks"]["barrelShards"]+bags==121
    suite=work/"evidence"/o.build.name
    for name,count in (("forge",40),("neo",175)):
        j=read(suite/name/"result.json");assert j["engine"]==digest(engine)
        for row in j["cases"].values():assert row["passed"]==count and row["exit"]==0
        copy(suite/name/"result.json",Path("upstream")/(name+".json"))
    purity=read(suite/"purity.json")
    assert purity["sha256"]==digest(engine) and not any(purity["matches"].values()) and not purity["missingOrChangedSources"]
    copy(suite/"purity.json","purity.json")
    prefix=read(suite/"prefix.json");assert prefix["engine"]==digest(engine) and prefix["output"]=="PASS prefix cases=72"
    copy(suite/"prefix.json","upstream/prefix.json")
    anchors=read(suite/"anchors.json");assert anchors["engine"]==digest(engine) and len(anchors["anchors"])==2
    copy(suite/"anchors.json","upstream/route-anchors.json")
    sdk=read(suite/"sdk/sdk-coverage.json")
    assert sdk["engine"]==digest(engine) and not sdk["allOfficialBehaviorVerified"]
    for f in (suite/"sdk").iterdir():
        if f.is_file():copy(f,Path("sdk")/f.name)
    copy(work/"logs"/(o.build.name+"-build.log"),"build.log");copy(ROOT/"MAINTENANCE.md","MAINTENANCE.md")
    source=dest/"Unity-0.6.7-Beta-Source.zip"
    clean_rebuild.check(source,engine,o.cache/"mojang-server-26.2.jar",work/"tmp",evidence/"clean-source.json")
    shutil.copy2(engine,dest/engine.name)
    inventory={p.relative_to(evidence).as_posix():digest(p) for p in sorted(evidence.rglob("*")) if p.is_file() and p.name!="verification.json"}
    write(evidence/"verification.json",{"engine":digest(engine),"source":digest(source),"wholeStackAndPartialCapacity":True,"unrelatedEditPreserved":True,"networkDisconnectAndContendedWithdrawal":True,"minecraft":"26.2","candidate":"0.6.7-Beta",
        "pluginCount":18,"serverMods":108,"clientMods":116,"observerProvidesCapabilities":False,
        "officialForgeTestsPassed":40,"officialNeoForgeTestsPassed":175,"allOfficialBehaviorVerified":False,"tagCreated":False,"files":inventory})
    archive=dest/"Unity-0.6.7-Beta-Evidence.zip"
    with zipfile.ZipFile(archive,"w") as z:
        for f in sorted(evidence.rglob("*")):
            if f.is_file():z.writestr(zipfile.ZipInfo(f.relative_to(evidence).as_posix(),(2026,1,1,0,0,0)),f.read_bytes(),compress_type=zipfile.ZIP_DEFLATED)
    with zipfile.ZipFile(archive) as z:
        assert z.testzip() is None
        for name,sha in inventory.items():assert hashlib.sha256(z.read(name)).hexdigest()==sha
    checksum=dest/"SHA256SUMS";checksum.write_text("".join(digest(f)+"  "+f.name+"\n" for f in (dest/engine.name,source,archive)),"ascii")
    for line in checksum.read_text().splitlines():
        expected,name=line.split("  ");assert digest(dest/name)==expected
    print(checksum.read_text())
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for key in ("build","run","cache","metadata","delivery"):p.add_argument("--"+key,type=Path,required=True)
    build(p.parse_args())
