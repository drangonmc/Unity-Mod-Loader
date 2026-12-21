"""Seal a local mining checkpoint only after matching upstream, live-client and save evidence."""
import argparse,hashlib,json,os,shutil,subprocess,sys,tempfile,zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
ROOT=HERE.parents[3]
sys.path.insert(0,str(HERE.parent/"review60"))
from clean_rebuild import check as rebuild

def h(p):
    with p.open("rb")as f:return hashlib.file_digest(f,"sha256").hexdigest()

def read(p):return json.loads(p.read_bytes())

def dump(p,d):p.write_text(json.dumps(d,ensure_ascii=False,indent=2)+"\n","utf8")

def seal(o):
    sha=h(o.engine)
    matrix=read(o.matrix/"result.json")
    old=read(o.baseline/"mixed-102.json")
    assert sha==matrix["engine"] and old["plugins"]==matrix["plugins"] and len(matrix["plugins"])==18
    knownNew={p.name:hashlib.sha512(p.read_bytes()).hexdigest() for p in o.authors}
    originals=read(HERE/"originals.json")
    for name,item in originals.items():
        assert matrix["matrix"]["server"][name]==item["sha512"]
    for role,files in matrix["matrix"].items():
        assert files==old["matrix"][role]|knownNew
    assert all(h(o.matrix/k)==v for k,v in matrix["logs"].items())
    fresh,restart=matrix["runs"]["fresh"],matrix["runs"]["restart"]
    assert fresh["bags"]==restart["bags"] and fresh["harder"]["progress"]<fresh["flat"]["progress"]
    assert not fresh["wrong"]["correctTool"] and fresh["correct"]["correctTool"]
    assert all("minecraft:air" in v for key in ["hammerSite","oreSite"] for v in restart[key].values())
    for phase in (fresh,restart):assert set(phase["gpu"])=={"VolumeA","VolumeB"} and all(phase["gpu"].values())
    assert not read(o.ranking/"sdk-coverage.json")["releaseTagEligible"]
    table=read(o.ranking/"extensions-ranking.json")
    assert table["engine"]==sha and len(table["ranking"])==307 and table["beforeMatched"]+table["newlyMatched"]+table["remaining"]==372
    oldJar=next(o.baseline.parent.glob("*.jar"));assert table["baseline"]==h(oldJar)
    adapter=read(o.adapter); assert adapter["engine"]==sha and adapter["byteIdentical"] and h(ROOT/"standalone/lib"/adapter["adapter"])==adapter["sha256"]
    audit=read(o.audit);assert audit["sha256"]==sha and not any(audit["matches"].values()) and not audit["missingOrChangedSources"]
    for platform in ("forge","neo"):
        official=getattr(o,platform);record=read(official/"result.json")
        assert record["engine"]==sha and record["hosts"]["official"]["result"]==record["hosts"]["unity"]["result"]
        for n,data in record["hosts"].items():assert h(official/n/"contract.log")==data["logSHA256"]
        unit=read(getattr(o,"junit_"+platform)/"result.json")
        previous=read(o.baseline/(("forge" if platform=="forge" else "neoforge")+"-upstream-tests.json"))
        assert unit["sources"]==previous["sources"] and unit["cases"]["official"]["tests"]==previous["cases"]["official"]["tests"]
        assert unit["engine"]==sha and unit["cases"]["official"]["tests"]==unit["cases"]["unity"]["tests"]
        for data in unit["cases"].values():assert data["passed"]==(40 if platform=="forge" else 175) and data["exit"]==0
    if o.out.exists():raise FileExistsError(o.out)
    o.out.parent.mkdir(exist_ok=True,parents=True)
    with tempfile.TemporaryDirectory(dir=o.out.parent)as tmp:
        stage=Path(tmp);ev=stage/"evidence";ev.mkdir()
        with tempfile.TemporaryDirectory(dir=stage) as scratch:
            classes=Path(scratch)
            libs=[o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
            cp=os.pathsep.join(map(str,[classes,*libs]))
            subprocess.run(["javac","-proc:none","--release","25","-cp",cp,"-d",classes,HERE.parent/"review30/SavedWorld.java",HERE/"SavedMining.java"],check=True)
            world=o.matrix/"instance/server/world";capture=ev/"closed-save.json"
            subprocess.run(["java","-cp",cp,"SavedMining",world,capture],check=True)
            disk=read(capture)
            assert disk["bags"]==restart["bags"] and len(disk["blocks"])==12
            assert all(v==("minecraft:bedrock" if k.split(",")[1]=="219" else "minecraft:air") for k,v in disk["blocks"].items())
        src=stage/"Unity-0.6.1-Mining-Source.zip"
        rebuild(src,o.engine,o.bundle,stage,ev/"clean-source.json")
        for oldPath,name in [(o.matrix/"result.json","mixed-mining.json"),(HERE/"originals.json","originals.json"),(o.ranking/"extensions-ranking.json","extensions-ranking.json"),
            (o.ranking/"author-instructions.tsv","author-instructions.tsv"),(o.ranking/"sdk-symbols.tsv","sdk-symbols.tsv"),
            (o.ranking/"sdk-inputs.tsv","sdk-inputs.tsv"),(o.ranking/"sdk-coverage.json","sdk-coverage.json"),(o.audit,"purity.json"),(o.adapter,"client-adapter-rebuild.json"),
            (o.forge/"result.json","forge-reference.json"),(o.neo/"result.json","neoforge-reference.json"),
            (o.junit_forge/"result.json","forge-junit.json"),(o.junit_neo/"result.json","neoforge-junit.json"),
            (o.migration,"storage-migration.json"),(ROOT/"MAINTENANCE.md","MAINTENANCE.md"),(ROOT/"README.md","compatibility.md")]:
            shutil.copy2(oldPath,ev/name)
        for platform in ("forge","neo"):
            for host in ("official","unity"):
                log=getattr(o,platform)/host/"contract.log"
                lines=[line for line in log.read_text("utf8",errors="replace").splitlines() if any(key in line for key in ("MINING61_RESULT ","MINING61_BUKKIT ","MINING61_POLICY ","MINING61_METADATA "))]
                assert any("MINING61_RESULT " in line for line in lines)
                (ev/(platform+"-"+host+"-observations.txt")).write_text("\n".join(lines)+"\n"+h(log)+"  contract.log\n","utf8")
        for phase in ("fresh","restart"):
            lines=(o.matrix/(phase+".log")).read_text("utf8",errors="replace").splitlines()
            obs=[s for s in lines if "[CommandsSpy]" not in s and any(token in s for token in ("[Server] HAMMER_","[Server] SAVED_","[Server] TOOL_","[Server] NO_WOODEN_DIAMOND","[Server] IRON_BROKE_ORE","following entity data: [","has the following entity data: ["))]
            (ev/(phase+"-observations.txt")).write_text("\n".join(obs)+"\n","utf8")
        dump(ev/"checkpoint.json",dict(version="0.6.1-Beta candidate",minecraft="26.2",engine=sha,tagCreated=False,
            allOfficialBehaviorVerified=False,files={p.name:h(p) for p in sorted(ev.iterdir())}))
        archive=stage/"Unity-0.6.1-Mining-Evidence.zip"
        with zipfile.ZipFile(archive,"w")as z:
            for p in sorted(ev.iterdir()):z.writestr(zipfile.ZipInfo(p.name,(2026,1,1,0,0,0)),p.read_bytes(),compress_type=zipfile.ZIP_DEFLATED)
        with zipfile.ZipFile(archive)as z:
            assert z.testzip() is None and all(z.read(p.name)==p.read_bytes() for p in ev.iterdir())
        loader=stage/"unity-loader-0.6.1-mining-candidate.jar";shutil.copy2(o.engine,loader)
        (stage/"SHA256SUMS").write_text("".join(h(p)+"  "+p.name+"\n" for p in (loader,src,archive)),"utf8")
        stage.rename(o.out)

if __name__=="__main__":
    p=argparse.ArgumentParser()
    for arg in ("engine","baseline","matrix","ranking","audit","adapter","forge","neo","junit-forge","junit-neo","cache","bundle","out","migration"):
        p.add_argument("--"+arg,type=lambda v:Path(v).resolve(),required=True)
    p.add_argument("--authors",nargs="+",type=Path,required=True)
    seal(p.parse_args())
