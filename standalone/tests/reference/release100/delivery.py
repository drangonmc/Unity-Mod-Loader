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
    assert __debug__
    sys.path.insert(0,str(ROOT/"tools"))
    import distribution,package_single,ReleaseGate
    live_dir=work/(o.build.name+"-slim")
    runtime=next(live_dir.glob("unity-loader-*.jar"))
    result=read(test/"result.json");assert result["engine"]==digest(runtime)
    matrix=read(test/"matrix.json");assert [len(matrix[k]) for k in ("server","VolumeA","VolumeB")]==[108,116,116]
    metadata=read(o.metadata);author,=metadata["files"]
    for name,expected in matrix.items():
        directory=test/"instance"/name/"mods"
        assert {p.name:digest(p,"sha512") for p in directory.glob("*.jar")}==expected
        assert expected[author["filename"]]==author["hashes"]["sha512"]
    plugins=test/"instance/server/plugins"
    assert len(result["plugins"])==18 and all(digest(plugins/f,"sha512")==v for f,v in result["plugins"].items())
    assert {p.name for p in plugins.glob("*.jar")}==set(result["plugins"])|{"multi-probe.jar"}
    probe=plugins/"multi-probe.jar"
    assert result["observer"]==digest(probe)
    # Bind the archived test source to the exact observer executed by both clients.
    import tempfile
    sys.path[:0]=[str(HERE.parent/"contracts62"),str(HERE.parent),str(HERE.parents[1])]
    from compare import compile_jar
    plugin_libs=[engine,*sorted((HERE.parents[2]/"vendor/bukkit").glob("*.jar")),o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    with tempfile.TemporaryDirectory(dir=work/"tmp") as temp, zipfile.ZipFile(probe) as original:
        built=compile_jar(Path(temp),[HERE/"MultiProbe.java",HERE/"NeoApiWire.java"],plugin_libs,{"plugin.yml":original.read("plugin.yml")},"multi-probe.jar")
        assert digest(built)==result["observer"],"Observer source differs from the live run"
    assert set(result["runs"])=={"fresh","restart"}
    fresh=result["runs"]["fresh"];restart=result["runs"]["restart"]
    assert fresh["bags"]==restart["bags"] and fresh["serverInventory"]==restart["serverInventory"]
    assert fresh["competitorBag"]["2"]=="minecraft:gold_nugget*32@0"
    assert fresh["bags"]["VolumeB"]["2"]=="minecraft:gold_nugget*32@0"
    raw=(test/"fresh.log").read_text("utf8")
    assert "U71_REFUSED Inventory network topology changed" in raw and "U71_REFUSED Item transfer route or stock changed before commit" in raw
    assert "U71 hold-direct-forward actor=VolumeA amount=192" in raw
    assert "U71_NEO fluidTypes=3 ingredients=6 conditions=12 bytes=5 conditionRoundTrip=true negotiated=true" in raw
    assert "U71 finish actor=VolumeA amount=192 physical=32,16,8 ports=32,16,8 network=64,64,64" in raw
    assert "U71_API component=57 combined=7 simulated=7" in raw and "U71_ALIAS compensated" in raw
    assert "Network check failed" not in raw
    for phase in ("fresh","restart"):
        trace=(test/(phase+".log")).read_text("utf8")
        assert "WorldEdit needs an update to support" not in trace
        assert "Took too long to log in" not in trace
        assert trace.count("Resuming verified plugin login")==2
        assert "All dimensions are saved" in trace and "Standalone stopped" in trace
    start=[96,80,72]; empty=[0,0,0]; shifted=[32,16,8]; full=[64,64,64]; final=[32,73,8]
    outcomes={"seed":(start,empty),"overlap-rollback":(start,empty),"outer-abort":(start,empty),
        "only-parent":([32,80,72],[64,0,0]),"after-parent-return":(start,empty),
        "full-forward":(shifted,full),"outer-abort-reverse":(shifted,full),"only-parent-reverse":([96,16,8],[0,64,64]),
        "returned-two":(start,empty),"unrelated-same-chunk":(shifted,full),"broken-route":(shifted,full),
        "reconnected":(start,empty),"seven-free":(start,[0,57,0]),"partial-abort":(start,[0,57,0]),
        "partial-commit":(final,full),"full-target":(final,full),"rival-kept-half":(final,[64,64,32]),"restored":(final,[64,64,32])}
    extra=fresh["temporaryLapis"]
    assert extra>0
    outcomes.update({"forge-seven-free":([32,16+extra,8],full),
        "forge-partial-rollback":([32,16+extra,8],full),
        "forge-partial-commit":([96,23+extra,72],[0,57,0]),
        "fixture-returned":([96,23,72],[0,57,0]),"refilled":(shifted,full)})
    assert f"U71 release-fixture actor=CONSOLE amount={extra} " in raw
    assert "U71_PARTS reverse 64,7,64" in raw and "U71_PARTS rollback-reverse 64,7,64" in raw
    for stage,(physical,barrel) in outcomes.items():
        state=(restart if stage=="restored" else fresh)["views"][stage]
        f=",".join(map(str,physical));n=",".join(map(str,barrel))
        assert f"physical={f} ports={f} network={n}" in state["server"]
        assert {v["player"] for v in state["clients"]}=={"VolumeA","VolumeB"}
        assert all(v["physical"]==physical and v["barrel"]==barrel for v in state["clients"])
    assert set(fresh["gpu"])==set(restart["gpu"])=={"VolumeA","VolumeB"}
    for row in (fresh,restart):
        for player in ("VolumeA","VolumeB"):
            assert row["login"][player]["remote"] and not row["login"][player]["visible"] and row["gpu"][player]
    assert "minecraft:gold_nugget" in fresh["competitorServer"] and "count: 32" in fresh["competitorServer"]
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
        assert (set(names.values()) | {"MultiProbe"}) <= set(enabled[phase])
    write(evidence/"enabled-plugins.json",{"original":names,"observed":enabled})
    seen = {}
    for key, sample in (("worldEditProperty", "WorldEdit needs an update to support IntegerSetProperty"),
                        ("tinyPipesLoot", "tinypipes:blocks/debug_energy_cell")):
        seen[key] = [line for line in raw.splitlines() if sample in line][:2]
    seen["inactiveSelfDrop"]=[line for line in raw.splitlines() if "Inactive generated loot table" in line][:2]
    assert not seen["worldEditProperty"] and not seen["tinyPipesLoot"] and seen["inactiveSelfDrop"]
    write(evidence/"startup-observations.json",seen)
    for f in test.glob("*.log"):copy(f,Path("session")/f.name)
    for f in ("fresh.json","restart.json","result.json","matrix.json"):copy(test/f,Path("session")/f)
    for f in ("MultiProbe.java","ExactContract.java","PrefixContract.java","RouteAnchors.java","session.py","SavedMulti.java","AUDIT.md"):copy(HERE/f,Path("protocol")/f)
    assert "U71_PARTS forward 64,7,64" in raw and "U71_PARTS rollback-forward 64,7,64" in raw
    for action,amount in [("forward",192),("reverse",192),("child-abort-forward",64),("child-abort-reverse",64),
                          ("rollback-forward",192),("rollback-reverse",192),("rollback-forward",135),("rollback-reverse",135),("reverse",135),("forward",135),("forward",0)]:
        resultLine=next(o["receipt"] for o in fresh["operations"] if o["action"]==action and o["movedOrQuoted"]==amount)
        assert ("ledger=0 commits=0" if action.startswith("rollback") else f"ledger={1000+amount} commits=1") in resultLine
    assert sum(o["refusal"] is not None and "ledger=0 commits=0" in o["receipt"] for o in fresh["operations"])==2
    write(evidence/"caller-transactions.json",fresh["operations"])
    copy(o.metadata,"authors/storage-drawers.json")
    native_tom,=[name for name in matrix["server"] if "toms_storage" in name.lower()]
    tom_metadata=o.metadata.with_name("toms-version.json")
    assert any(f["filename"]==native_tom and f["hashes"]["sha512"]==matrix["server"][native_tom]
               for f in read(tom_metadata)["files"])
    copy(tom_metadata,"authors/toms-storage.json")
    reader=work/"tmp"/"save-reader";reader.mkdir(parents=True,exist_ok=True)
    libs=[o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    cp=os.pathsep.join(map(str,[reader,*libs]))
    subprocess.run(["javac","-proc:none","--release","25","-cp",cp,"-d",reader,HERE/"SavedMulti.java",HERE.parent/"review30/SavedWorld.java"],check=True)
    disk=evidence/"disk.json"
    subprocess.run(["java","-cp",cp,"SavedMulti",test/"instance/server/world",disk],check=True)
    closed=read(disk);assert closed["bags"]==restart["bags"]
    totals={}
    for item,expected in (("amethyst_shard",96),("lapis_lazuli",137),("gold_nugget",72)):
        bags=sum(int(v.split("*")[1].split("@")[0]) for bag in closed["bags"].values() for v in bag.values() if v.startswith("minecraft:"+item+"*"))
        total=closed["blocks"]["drawer-"+item]+closed["blocks"]["barrel-"+item]+bags
        assert total==expected,(item,total)
        totals[item]=total
    write(evidence/"conservation.json",totals)
    suite=work/"evidence"/o.build.name
    for name,count in (("forge",40),("neo",175)):
        j=read(suite/name/"result.json");assert j["engine"]==digest(engine)
        for row in j["cases"].values():assert row["passed"]==count and row["exit"]==0
        copy(suite/name/"result.json",Path("upstream")/(name+".json"))
    for name in "bootstrap client launcher contracts purity machines sdk forge neo reload fabric signals bukkit processors".split():
        marker=suite/(name+"-passed.json")
        status=read(marker)
        assert status["exit"]==0 and status["engine"]==digest(engine) and status["script"]==digest(HERE/"Verification.py")
        copy(marker,Path("receipts")/marker.name)
        if name in {"contracts","purity","sdk","forge","neo"}:continue
        report=read(suite/name/"result.json")
        if name=="launcher":
            assert report["installer"]==digest(ROOT/"tools/unity.py")
            for script,value in report["scripts"].items():assert digest(ROOT/script)==value
        else:assert report["engine"]==digest(engine)
        if name=="machines":
            assert set(report["phases"])=={"fresh","restart"}
            assert "void capacity=" in (suite/name/"fresh.log").read_text("utf8")
        if name=="bukkit":
            for role in ("paper","unity"):assert report["profiles"][role]["edit"]=="OK edit"
        copy(suite/name/"result.json",Path("api")/name/"result.json")
        for logfile in (suite/name).glob("*.log"):copy(logfile,Path("api")/name/logfile.name)
    import SchedulerCheck
    write(evidence/"api/scheduler.json",SchedulerCheck.run(live_dir,o.cache,work/"tmp"))
    placement=suite/"bukkit"
    p_report=read(placement/"result.json")
    assert p_report["engine"]==digest(engine)
    assert p_report["profiles"]["unity"]["placement"]=="OK placement"
    assert all(p_report["profiles"][side]["edit"]=="OK edit" for side in ("paper","unity"))
    assert "B71_OK placement" in (placement/"unity.log").read_text("utf8")
    for name in ("transfer","attachment","lazy","blocks","platformData"):
        row=read(suite/(name+".json"))
        assert row["engine"]==digest(engine) and row["anchors"]
        copy(suite/(name+".json"),Path("contracts")/(name+".json"))
    for source_file in HERE.iterdir():
        if source_file.suffix in (".java",".py",".tsv",".md"):copy(source_file,Path("protocol")/source_file.name)
    light=work/"runs"/("light-live-"+o.build.name)
    live=read(light/"result.json")
    assert live["engine"]==digest(runtime) and len(live["players"])==2
    light_plugin=light/"instance/server/plugins/light-probe.jar"
    assert live["observer"]==digest(light_plugin)
    with tempfile.TemporaryDirectory(dir=work/"tmp") as temp, zipfile.ZipFile(light_plugin) as original:
        built=compile_jar(Path(temp),[HERE/"LightApiLive.java",HERE/"Api72.java",HERE/"InteractionLive.java",HERE/"LightTransfer.java",HERE/"WorldLive.java"],plugin_libs,{"plugin.yml":original.read("plugin.yml")},"light-probe.jar")
        assert digest(built)==live["observer"]
    assert "double=54 facade=true" in live["cache"]
    trace=(light/"light.log").read_text("utf8")
    assert "U72_API heal=5/11/11 order=[forge, high, low, forge, cancelled] craft=1/1 smelt=1/1 menu=1/1 advancement=1/2 storage=45/19" in trace
    assert "U72_PISTON [forge, veto, forge, neo, post-f, post-n]" in trace and "U72_MESSAGES" in trace
    assert len(live["chat"])==1 and "unity72-delivered" in live["chat"][0]
    for who in live["players"]:
        observed=[l for l in (light/("light"+who+"-client.log")).read_text("utf8").splitlines() if "[CHAT]" in l and "unity72-" in l]
        assert len(observed)==1 and "unity72-delivered" in observed[0]
    models={}
    for phase,run in result["runs"].items():
        models[phase]={}
        for who in ("VolumeA","VolumeB"):
            frames=run["login"][who]["modelBake"]
            log=(test/(phase+who+"-client.log")).read_text("utf8")
            assert min(frames)>0 and f"U72_MODELS items={frames[0]} blocks={frames[1]} immutable=true" in log
            models[phase][who]=frames
    write(evidence/"api/baking.json",models)
    import fabric_slice
    assert fabric_slice.build()==(ROOT/"standalone/lib/unity-fabric-common-26.2.jar").read_bytes()
    pair=read(suite/"upstream72/result.json")
    assert pair["engine"]==digest(engine) and pair["fixture"]==digest(HERE/"Upstream72.java")
    assert pair["checks"]["unity"]==pair["checks"]["upstream"] and len(pair["checks"]["unity"])==6
    copy(suite/"upstream72/result.json","upstream/comparison72.json")
    survey=read(suite/"survey/comparison.json")
    assert survey["after"]==digest(engine)
    assert survey["scanner"]==digest(HERE.parents[1]/"CorpusPreflight.java")
    assert survey["before"]==read(o.base_sdk/"sdk-coverage.json")["engine"]
    assert all(not x["newlyMissing"] and len(x["sha256"])==50 for x in survey["platforms"].values())
    for f in (suite/"survey").glob("*.json"):copy(f,Path("corpus")/f.name)
    launches=read(suite/"originals/result.json")
    assert launches["engine"]==digest(runtime)
    assert len(launches["runs"])==4 and all(row["ready"] for row in launches["runs"])
    ReleaseGate.verify_light(light,runtime,survey)
    independent=ReleaseGate.verify_independent(o,engine,runtime,survey,evidence,copy)
    profiles=ReleaseGate.observation(o,engine,runtime,survey,evidence,copy,cp)
    write(evidence/"api/fabric-loader-comparison.json",ReleaseGate.check_loader_api())
    for row in launches["runs"]:
        assert any(s["sha256"].get(row["file"])==row["sha256"] for s in survey["platforms"].values())
        if row["ready"]:assert row["flushed"] and row["exit"]==0 and row["stopped"] and row["loaded"]
        row["diagnostic"]=[line.replace(str(suite/"originals"),"<isolated>") for line in row["diagnostic"]]
    write(evidence/"originals.json",launches)
    for logfile in (suite/"originals").glob("*.log"):copy(logfile,Path("originals")/logfile.name)
    assert "Light check failed" not in (light/"light.log").read_text("utf8")
    for player in live["players"].values():
        assert player["remote"] and not player["visible"] and player["gpu"]
    for key,marker in [("cache","remove PASS"),("player1","live=1 PASS"),("player2","live=2 PASS"),("empty","live=0 PASS")]:
        assert marker in live[key]
    for logfile in light.glob("*.log"):copy(logfile,Path("api/light")/logfile.name)
    copy(light/"result.json","api/light/result.json")
    copy(HERE/"light.py","protocol/light.py")
    for f in HERE.glob("*Api*"):
        if f.suffix in (".py",".java"):copy(f,Path("protocol")/f.name)
    purity=read(suite/"purity.json")
    assert purity["sha256"]==digest(engine) and not any(purity["matches"].values()) and not purity["missingOrChangedSources"]
    copy(suite/"purity.json","purity.json")
    prefix=read(suite/"prefix.json");assert prefix["engine"]==digest(engine) and prefix["output"]=="PASS prefix cases=72"
    copy(suite/"prefix.json","upstream/prefix.json")
    exact=read(suite/"exact.json")
    assert exact["engine"]==digest(engine) and exact["output"].endswith("PASS exact cases=130")
    assert any(line.endswith("PASS split cases=4") for line in exact["anchors"])
    assert any(line.endswith("PASS one-way cases=20") for line in exact["anchors"])
    assert any(line.endswith("PASS grouped cases=128") for line in exact["anchors"])
    copy(suite/"exact.json","contracts/exact.json")
    copy(suite/"exact.log","contracts/exact.log")
    anchors=read(suite/"anchors.json");assert anchors["engine"]==digest(engine) and len(anchors["anchors"])==2
    copy(suite/"anchors.json","upstream/route-anchors.json")
    sdk=read(suite/"sdk/sdk-coverage.json")
    assert sdk["engine"]==digest(engine) and not sdk["allOfficialBehaviorVerified"]
    def matches(file):
        table={}
        for line in file.read_text("utf8").splitlines()[1:]:
            platform,owner,decl,matched=line.split("\t")
            table[platform,owner,decl]=matched=="true"
        return table
    previous=matches(o.base_sdk/"sdk-symbols.tsv")
    current=matches(suite/"sdk"/"sdk-symbols.tsv")
    assert previous.keys()==current.keys()
    summary={}
    for platform in ("forge","neoforge"):
        added=[k for k in current if k[0]==platform and current[k] and not previous[k]]
        removed=[k for k in current if k[0]==platform and previous[k] and not current[k]]
        assert not removed,removed[:10]
        types=sum(k[2]=="TYPE" for k in added)
        summary[platform]=dict(types=types,members=len(added)-types,lost=len(removed))
    write(evidence/"api"/"delta.json",dict(previous=digest(o.base_sdk/"sdk-symbols.tsv"),current=digest(suite/"sdk"/"sdk-symbols.tsv"),changes=summary))
    for f in (suite/"sdk").iterdir():
        if f.is_file():copy(f,Path("sdk")/f.name)
    import heatmap
    activity=heatmap.build(test,suite/"sdk",evidence/"sdk/traffic",work/"tmp")
    assert sum(g["total"] for g in activity["groups"].values())==len(current)
    with zipfile.ZipFile(engine) as jar:
        common={n for n in jar.namelist() if n.startswith("net/fabricmc/fabric/api/") and n.endswith(".class")}
    with zipfile.ZipFile(ROOT/"standalone/lib/unity-fabric-common-26.2.jar") as f:
        new={n for n in f.namelist() if n.startswith("net/fabricmc/fabric/api/") and n.endswith(".class")}
    assert new<=common
    write(evidence/"api/fabric-light.json",dict(total=len(common),slice=sorted(new),
        sliceSHA256=digest(ROOT/"standalone/lib/unity-fabric-common-26.2.jar")))
    copy(work/"logs"/(o.build.name+"-build.log"),"build.log");write(evidence/"maintenance.json",{"sourceFile":"MAINTENANCE.md","sha256":digest(ROOT/"MAINTENANCE.md")})
    source=dest/"Unity-1.0.0-Source.zip"
    clean_rebuild.check(source,engine,o.cache/"mojang-server-26.2.jar",work/"tmp",evidence/"clean-source.json")
    import tempfile
    def files(folder):return {f.relative_to(folder).as_posix():digest(f) for f in sorted(folder.rglob("*")) if f.is_file()}
    stage=work/"distributions"/o.build.name
    runtime_copy=distribution.assemble(engine,stage)
    receipt=distribution.verify(stage)
    assert receipt["core"]==digest(runtime)
    assert files(stage/"libraries")==files(live_dir/"libraries")
    for item in ("SBOM.cdx.json","class-origins.tsv"):
        copy(stage/item,item)
    copy(stage/"sources/sources.json","corresponding-sources.json")
    # Recreate the *whole* layout from the actual source archive in isolation.
    with tempfile.TemporaryDirectory(dir=work/"tmp") as folder:
        checkout=Path(folder)/"checkout"
        with zipfile.ZipFile(source) as archive:archive.extractall(checkout)
        clean=Path(folder)/"clean"
        subprocess.run([sys.executable,"-B",checkout/"tools/distribution.py",engine,clean],check=True,cwd=checkout)
        assert files(clean)==files(stage)
    receipt["cleanLayoutReproduced"]=True
    write(evidence/"distribution.json",receipt)
    # Keep the original local logs outside the shareable archive.
    for log in evidence.rglob("*.log"):
        data=log.read_bytes()
        try:text=data.decode("utf8")
        except UnicodeDecodeError:text=data.decode("gb18030",errors="replace")
        text=re.sub(r'(?i)[a-z]:[\\/]+(?:users[\\/]+[^\\/\s]+|UnityQA|测试|Windows|%e6%b5%8b%e8%af%95)',"<local>",text)
        text=re.sub(r'(?i)\b(?:accessToken|password|authorization)\s*[:=]\s*[^,\s]+',"<redacted>",text)
        text=re.sub(r'(?i)(?:<local>|[a-z]:)[\\/][^\\/\s]+[\\/]Unity(?:-0[.][0-9.]+)?[\\/]',"<source>/",text)
        text=re.sub(r'cache[\\/]0[.]2[.]4-Beta',"<mc-cache>",text)
        log.write_text(text.replace("\r\n","\n"),"utf8",newline="\n")
    # Keep fixture addresses and public mod digests, but never publish local installation paths.
    for table in evidence.rglob("*.json"):
        value=json.loads(table.read_bytes())
        def paths(data):
            if isinstance(data,dict):return {key:paths(item) for key,item in data.items()}
            if isinstance(data,list):return [paths(item) for item in data]
            if not isinstance(data,str):return data
            for base,alias in [(work,"<work>"),(o.cache,"<mc-cache>"),(ROOT,"<source>")]:
                data=data.replace(str(base),alias).replace(base.as_posix(),alias)
            return data
        cleaned=paths(value)
        if cleaned!=value:write(table,cleaned)
    inventory={p.relative_to(evidence).as_posix():digest(p) for p in sorted(evidence.rglob("*")) if p.is_file() and p.name!="verification.json"}
    write(evidence/"verification.json",{"engine":digest(runtime),"sdkEngine":digest(engine),"distributionFiles":files(stage),"source":digest(source),"callerOwnedMixedTransactions":True,"wholeStackAndPartialCapacity":True,"unrelatedEditPreserved":True,"networkDisconnectAndContendedWithdrawal":True,"minecraft":"26.2","candidate":"1.0.0",
        "pluginCount":18,"serverMods":108,"clientMods":116,"observerProvidesCapabilities":False,
        "officialForgeTestsPassed":40,"officialNeoForgeTestsPassed":175,"allOfficialBehaviorVerified":False,
        "releaseGate":"1.0.0 mixed-platform scope, see AUDIT.md","additionalRuns":profiles["sessions"],
        "lightweightAuthorProfiles":sorted(profiles["originals"]),"bukkit":profiles["bukkit"],
        "tagCreatedAtBuild":False,"independentSessions":independent,"files":inventory})
    runtime_zip=dest/"Unity-1.0.0-Standalone.zip"
    package_single.build(runtime_copy,evidence,runtime_zip)
    archive=dest/"Unity-1.0.0-Evidence.zip"
    with zipfile.ZipFile(archive,"w") as z:
        for f in sorted(evidence.rglob("*")):
            if f.is_file():z.writestr(zipfile.ZipInfo(f.relative_to(evidence).as_posix(),(2026,1,1,0,0,0)),f.read_bytes(),compress_type=zipfile.ZIP_DEFLATED)
    with zipfile.ZipFile(archive) as z:
        assert z.testzip() is None
        for name,sha in inventory.items():assert hashlib.sha256(z.read(name)).hexdigest()==sha
    checksum=dest/"SHA256SUMS";checksum.write_text("".join(digest(f)+"  "+f.name+"\n" for f in (runtime_zip,source,archive)),"ascii")
    for line in checksum.read_text().splitlines():
        expected,name=line.split("  ");assert digest(dest/name)==expected
    print(checksum.read_text())
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for key in ("build","run","cache","metadata","delivery","base_sdk"):p.add_argument("--"+key,type=Path,required=True)
    build(p.parse_args())
