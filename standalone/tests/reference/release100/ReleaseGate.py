"""Recheck original archive identity, two independent clients and post-shutdown world data for Unity 1.0."""
from pathlib import Path
import hashlib,json,re,subprocess,zipfile

PLAYERS=("VolumeA","VolumeB")
PHASES=("fresh","restart")
ROLES=("server",*PLAYERS)
HERE=Path(__file__).resolve().parent
ROOT=HERE.parents[3]

def read(file):return json.loads(file.read_bytes())
def write(file,obj):
    file.parent.mkdir(parents=True,exist_ok=True)
    file.write_text(json.dumps(obj,ensure_ascii=False,indent=2)+"\n","utf8",newline="\n")
def sha(file,algorithm="sha256"):
    with file.open("rb") as f:return hashlib.file_digest(f,algorithm).hexdigest()
def log(file):return file.read_text("utf8",errors="replace")
def originals(folder,algorithm):
    return {file.name:sha(file,algorithm) for file in sorted(folder.glob("*.jar"))}

def validate_logs(run,phase):
    text=log(run/(phase+".log"))
    assert "Standalone ready" in text and "Standalone stopped" in text
    assert "Saved the game" in text and "All dimensions are saved" in text
    assert all(f"{p} joined the game" in text for p in PLAYERS)
    traces=[text]+[log(run/(phase+player+"-client.log")) for player in PLAYERS]
    for trace in traces:
        for marker in ("Critical injection failure","failed injection check","ClassFormatError:","NoSuchMethodError:",
                       "java.lang.VerifyError:","InvalidMixinException:","Failed to encode packet","Failed to decode packet",
                       "Encountered an unexpected exception","Game crashed!","Light check failed","Network check failed",
                       "java.lang.AssertionError:","Could not pass event","No key layers in MapLike"):
            assert marker not in trace,(run,phase,marker)
    return text

def callbacks(row):
    assert set(row["events"])==set(PLAYERS)
    for who,counters in row["events"].items():
        assert counters["input"]>0 and counters["background"]==counters["foreground"]>0, (who,counters)
        assert counters["renderSubscriptions"]==1 and counters["avatars"]>0,(who,counters)
        client=row["login"][who]
        assert client["remote"] and client["gpu"] and not client["visible"]
        assert min(client["modelBake"])>0

def validate_session(run,runtime,base,counts):
    receipt=read(run/"result.json")
    assert receipt["engine"]==sha(runtime)
    matrix=read(run/"matrix.json")
    assert set(matrix)==set(ROLES)
    assert [len(matrix[r]) for r in ROLES]==counts
    for role in ROLES:
        actual=originals(run/"instance"/role/"mods","sha512")
        assert actual==matrix[role]
        assert all(actual.get(k)==v for k,v in base[role].items())
    folder=run/"instance/server/plugins"
    assert set(originals(folder,"sha512"))==set(receipt["plugins"])|{"multi-probe.jar"}
    assert sha(folder/"multi-probe.jar")==receipt["observer"]
    assert all(sha(folder/name,"sha512")==value for name,value in receipt["plugins"].items())
    assert len(receipt["plugins"])==18 and set(receipt["runs"])==set(PHASES)
    names=set()
    for file in receipt["plugins"]:
        with zipfile.ZipFile(folder/file) as z:
            descriptor=z.read("plugin.yml").decode("utf-8-sig")
            names.add(re.search(r"(?m)^name\s*:\s*([^\r\n#]+)",descriptor)[1].strip().strip(chr(39)+chr(34)))
    assert len(names)==18
    for phase in PHASES:
        raw=validate_logs(run,phase)
        enabled=set(re.findall(r"mc\.unity\.plugins\.Host enable\s+[^\n]*?Enabled ([^ \n]+)",raw))
        assert names|{"MultiProbe"}<=enabled,(run,phase,names-enabled)
        assert "Inactive generated loot table" in raw
        assert "Couldn't parse data file" not in raw and "WorldEdit needs an update" not in raw
        row=receipt["runs"][phase]
        assert read(run/(phase+".json"))==row
        callbacks(row)
    fresh,restart=(receipt["runs"][p] for p in PHASES)
    assert fresh["bags"]==restart["bags"] and fresh["serverInventory"]==restart["serverInventory"]
    assert len(fresh["views"])==22 and len(restart["views"])==1 and len(fresh["operations"])==21
    assert sum(op["refusal"] is not None and "ledger=0 commits=0" in op["receipt"] for op in fresh["operations"])==2
    return receipt,matrix

def checkpoint(row):
    return {k:sorted((p["player"],p["physical"],p["barrel"]) for p in v["clients"]) for k,v in row["views"].items()}

def observation(o,engine,runtime,survey,evidence,copy,cp):
    work=o.build.parent
    trial=o.build.name
    matrix=read(o.run/"matrix.json")
    reference,_=validate_session(o.run,runtime,matrix,[108,116,116])
    witness=sha(o.build/"unity-client-witness.jar")
    def check_witness(run):
        for player in PLAYERS:assert sha(run/"instance"/player/"unity-mods/unity-client-witness.jar")==witness
    check_witness(o.run)
    trusted={}
    for group in survey["platforms"].values():
        for file,value in group["sha256"].items():
            if file in trusted:assert trusted[file]==value
            trusted[file]=value
    full=ROOT/"standalone/vendor/fabric-api-0.161.0+26.2.jar"
    trusted[full.name]=sha(full)
    data={"core":sha(runtime),"sdk":sha(engine),"clientWitness":witness,"originals":{},"sessions":{}}
    check_witness(work/"runs"/("light-live-"+trial))
    for profile in ("small","sodium","lithium","architecture","animation"):
        run=work/"runs"/(profile+"-"+trial)
        check_witness(run)
        info=read(run/"result.json")
        assert info["engine"]==sha(runtime) and info["mode"]==profile and info["complete"]
        assert set(info["roles"])==set(ROLES) and set(info["joined"])==set(PHASES)
        assert info["roles"]["VolumeA"]==info["roles"]["VolumeB"]
        for role in ROLES:
            files=originals(run/"instance"/role/"mods","sha256")
            assert files==info["roles"][role] and files
            assert all(trusted.get(k)==v for k,v in files.items())
        for phase in PHASES:
            validate_logs(run,phase)
            row=info["joined"][phase]
            assert set(row)==set(PLAYERS)
            for who,check in row.items():
                assert check["probeBlock"]=="minecraft:gold_block" and check["remote"] and check["gpu"] and not check["visible"]
        data["originals"][profile]=info
        for file in run.glob("*.log"):copy(file,Path("profiles")/profile/file.name)
    extras={}
    for key,count in [("release",[108,116,116]),("plus",[111,121,121]),("options",[112,122,122])]:
        run=work/"runs"/(key+"-"+trial)
        check_witness(run)
        current,inventory=validate_session(run,runtime,matrix,count)
        assert reference["observer"]==current["observer"] and current["plugins"]==reference["plugins"]
        extra={role:sorted(set(inventory[role])-set(matrix[role])) for role in ROLES}
        for role,files in extra.items():
            for name in files:assert sha(run/"instance"/role/"mods"/name)==trusted[name]
        extras[key]=extra
        assert len(extra["server"])==count[0]-108 and extra["VolumeA"]==extra["VolumeB"]
        for phase in PHASES:
            actual=current["runs"][phase];expected=reference["runs"][phase]
            assert checkpoint(actual)==checkpoint(expected)
            assert {n:r["server"].split("physical=")[-1] for n,r in actual["views"].items()}=={
                n:r["server"].split("physical=")[-1] for n,r in expected["views"].items()}
        assert [(x["action"],x["movedOrQuoted"],x["refusal"]) for x in current["runs"]["fresh"]["operations"]]==[
            (x["action"],x["movedOrQuoted"],x["refusal"]) for x in reference["runs"]["fresh"]["operations"]]
        dest=evidence/"profiles"/key
        dest.mkdir(exist_ok=True,parents=True)
        disk=dest/"disk.json"
        subprocess.run(["java","-cp",cp,"SavedMulti",run/"instance/server/world",disk],check=True)
        closed=read(disk)
        assert closed["bags"]==current["runs"]["restart"]["bags"]
        assert closed["blocks"]["restoredLink"]=="storagedrawers:oak_trim" and closed["blocks"]["unrelatedAfterMining"]=="minecraft:air"
        totals={}
        for item,expected in [("amethyst_shard",96),("lapis_lazuli",137),("gold_nugget",72)]:
            bags=sum(int(stack.split("*")[1].split("@")[0]) for bag in closed["bags"].values()
                     for stack in bag.values() if stack.startswith("minecraft:"+item+"*"))
            total=closed["blocks"]["drawer-"+item]+closed["blocks"]["barrel-"+item]+bags
            assert total==expected and all(closed["blocks"][f"port{n}-{item}"]==0 for n in [19,20,23,25])
            totals[item]=total
        if key!="release":
            for file in [run/"matrix.json",run/"result.json",*run.glob("*.log")]:copy(file,Path("profiles")/key/file.name)
        summary={"archives":dict(zip(ROLES,count)),"plugins":len(current["plugins"]),"extra":extra,
                 "events":{phase:current["runs"][phase]["events"] for phase in PHASES},"totals":totals,
                 "bags":closed["bags"],"operations":21,"observations":[22,1]}
        if key=="options":
            inputs=read(run/"config-input.json")
            assert set(inputs)=={"lithium.properties"}
            active=b"mixin.entity.collisions.movement=false\n"
            assert hashlib.sha256(active).hexdigest()==inputs["lithium.properties"]
            for phase in PHASES:
                for name in [phase,phase+"VolumeA-client",phase+"VolumeB-client"]:
                    text=log(run/(name+".log"))
                    assert "mixin.entity.collisions.movement" in text and "user configuration" in text
            summary["configuration"]={"lithium.properties":active.decode().strip(),"sha256":inputs["lithium.properties"]}
        data["sessions"][key]=summary
    pairs={}
    covered=set()
    registered=ROOT/"src/plugin/resources/mc/unity/plugins/game-events.tsv"
    for line in registered.read_text("utf8").splitlines():
        event,description=line.split("\t",1)
        assert description and event not in covered
        covered.add(event)
    copy(registered,"api/bukkit/game-events.tsv")
    pending=set()
    for phase in PHASES:
        raw=log(o.run/(phase+".log"))
        current=set(re.findall(r"游戏触发路径 ([a-zA-Z0-9.$_]+)",raw))
        pairs[phase]=sorted(current)
        pending.update(current)
    write(evidence/"api/bukkit/boundaries.json",{"listedPaths":len(covered),"observedUnverified":sorted(pending),"byPhase":pairs})
    data["bukkit"]={"listedPaths":len(covered),"observedUnverified":len(pending)}
    # Test a real conflict with default settings as well. Never patch a third party's bytecode for this case.
    failure=work/"runs"/("expanded-"+trial)
    failure_log=log(failure/"fresh.log")
    assert read(failure/"matrix.json")==read(work/"runs"/("options-"+trial)/"matrix.json")
    assert "Critical injection failure" in failure_log and "disableEntityCollisions" in failure_log
    assert "Standalone ready" not in failure_log and "user configuration" not in failure_log
    assert not (failure/"result.json").exists() and not (failure/"config-input.json").exists()
    assert all(originals(failure/"instance"/role/"mods","sha512")==read(failure/"matrix.json")[role] for role in ROLES)
    copy(failure/"fresh.log","profiles/stock-conflict/fresh.log")
    copy(failure/"matrix.json","profiles/stock-conflict/matrix.json")
    data["defaultConflict"]={"serverMods":112,"clientMods":122,"ready":False,
        "result":"Two gameplay modifications intercept the same collision code. See profiles/stock-conflict/fresh.log."}
    write(evidence/"profiles/result.json",data)
    return data

def verify_light(run,runtime,survey):
    receipt=read(run/"result.json")
    assert receipt["engine"]==sha(runtime)
    assert len(receipt["author"])==1
    manifest=receipt["author"]
    assert all(survey["platforms"]["fabric"]["sha256"][k]==v for k,v in manifest.items())
    for role in ROLES:
        assert originals(run/"instance"/role/"mods","sha256")==manifest
    raw=log(run/"light.log")
    assert "U100_INTERACTIONS points=4 levels=2 start=cancel/4 stop=cancel finish=bottle bow=4/0" in raw
    assert "travel=cancel blast=2/1" in raw
    assert "U100_MOVEMENT glide=3 leash=2 unleash=2 leads=1" in raw
    assert "U100_FISHING [FISHING, FISHING, REEL_IN] cancelled=1 damage=0" in raw
    assert "U100_WORLD constructing=1/1 equipment=1/1 section=1/1 fall=1/1 cancelled=true" in raw
    assert "U100_RELOAD tables=" in receipt["reloaded"] and " PASS" in receipt["reloaded"]
    assert "U100_FABRIC capacity=128 rolledBack=0 committed=64+9 bucket=rollback/empty barrel=0/90/0" in raw
    assert "effects=[allow, allow, before, after, remove, removing, removed] item=[item, block]" in raw
    match=re.search(r"U100_UNWATCH forge=(\d+) neo=(\d+)",raw)
    assert match and int(match[1])>0 and match[1]==match[2]
    assert "Light check failed" not in raw and "Standalone stopped" in raw

def check_loader_api():
    vendor=ROOT/"standalone/vendor"
    def snapshot(number):
        with zipfile.ZipFile(vendor/("fabric-loader-"+number+".jar"))as jar:
            return {f:hashlib.sha256(jar.read(f)).hexdigest() for f in jar.namelist() if f.startswith("net/fabricmc/loader/api/") and f.endswith(".class")}
    old=snapshot("0.19.5");new=snapshot("0.20.1")
    assert old==new and len(old)==36
    return {"from":"0.19.5","to":"0.20.1","publicLoaderClasses":new,"byteIdentical":True,
            "inputs":{n:sha(vendor/("fabric-loader-"+n+".jar")) for n in ("0.19.5","0.20.1")}}

def verify_independent(o,engine,runtime,survey,evidence,copy):
    suite=o.build.parent/"evidence"/o.build.name
    parts=read(suite/"rebuild-parts.json")
    assert parts==dict(engine=sha(engine),runtime=sha(runtime),
        client=sha(ROOT/"standalone/lib/unity-client-api-26.2.jar"),
        parents=sha(ROOT/"standalone/src/main/resources/META-INF/unity/26.2-client-parents.tsv"),
        fabric=sha(ROOT/"standalone/lib/unity-fabric-common-26.2.jar"))
    copy(suite/"rebuild-parts.json","api/rebuilt-interfaces.json")
    chunks=suite/"chunks-reopen"
    snapshot=read(chunks/"result.json")
    assert snapshot["engine"]==sha(runtime) and snapshot["observer"]==read(o.build.parent/"runs"/("light-live-"+o.build.name)/"result.json")["observer"]
    assert snapshot["isolatedCopy"] and min(snapshot["saves"],snapshot["reads"])>0
    assert snapshot["tables"][0]==snapshot["tables"][1]>0
    assert snapshot["distant"]=="minecraft:lapis_block" and "U100_REMOTE_CHUNK" in log(chunks/"restart.log")
    for f in ("result.json","prepare.log","restart.log"):copy(chunks/f,"api/chunk-restart/"+f)
    clients=read(suite/"stock/vanilla/result.json")
    assert clients["engine"]==sha(runtime)
    assert clients["clientSHA1"]==sha(o.cache/"client-home/versions/26.2/26.2.jar","sha1")
    assert set(clients["cases"])=={"bare","plugin","servermod","emptyRequest"}
    for case,result in clients["cases"].items():
        assert result["joined"] and result["receivedBeforeAndAfterReload"] and result["stockMain"]=="net.minecraft.client.main.Main"
        logpath=suite/"stock/vanilla"/case/"dedicated.log"
        text=log(logpath)
        assert "Vanilla46 joined the game" in text and "Standalone stopped" in text and "Reloading!" in text
        if case in ("servermod","emptyRequest"):
            assert "U46 RECIPE reload requested="+str(case=="servermod").lower() in text
        copy(logpath,Path("stock")/(case+".log"))
    copy(suite/"stock/vanilla/result.json","stock/result.json")
    for script in ("vanilla.py","vanilla_ci.py","VanillaListener.java","RecipeWire.java"):
        copy(HERE.parent/"review46"/script,Path("protocol/review46")/script)
    edits=suite/"edits"
    result=read(edits/"result.json")
    assert result["engine"]==sha(runtime) and set(result["cases"])=={"unity-write","unity-read","paper-write","paper-read"}
    for case,info in result["cases"].items():
        role,action=case.split("-")
        assert info["profile"][1]=="UnityCacheProbe" and "PaperweightAdapter" in info["worldEdit"]
        for name,digest in result["plugins"].items():
            assert sha(edits/role/"plugins"/name)==digest
        assert info["clipboard"]==(["pasted","undo","redo"] if action=="write" else ["persisted"])
        raw=log(edits/role/(action+".log"))
        for flag in (["write","undo","redo"] if action=="write" else ["read"]):
            assert "U61_STATE_"+flag in raw
        copy(edits/role/(action+".log"),Path("edits")/(case+".log"))
    copy(edits/"result.json","edits/result.json")
    for script in ("plugins.py","ClipboardCheck.java","PluginCheck.java"):
        copy(HERE.parent/"review61"/script,Path("protocol/review61")/script)
    limits=read(suite/"boundaries/result.json")
    assert limits["engine"]==sha(runtime)
    names={(platform,name) for platform,data in survey["platforms"].items() for name in data["newlyClear"]}
    assert {(row["platform"],row["file"]) for row in limits["results"]}==names
    for row in limits["results"]:
        assert row["sha256"]==survey["platforms"][row["platform"]]["sha256"][row["file"]]
        if row["result"]=="server-ready":
            assert row["ready"] and row["flushed"] and row["exit"]==0 and row["stopped"] and row["detected"]
        logpath=suite/"boundaries"/(Path(row["file"]).stem+".log")
        copy(logpath,Path("boundaries")/logpath.name)
    copy(suite/"boundaries/result.json","boundaries/result.json")
    return {"stock":len(clients["cases"]),"edits":len(result["cases"]),"extraOriginals":len(limits["results"])}
