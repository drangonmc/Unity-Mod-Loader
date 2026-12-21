"""Bind raw observations and the local, reproducible candidate to a single engine digest."""
import argparse,hashlib,json,os,shutil,subprocess,sys,tempfile,zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
ROOT=HERE.parents[3]
sys.path.insert(0,str(HERE.parent/"review60"))
from clean_rebuild import check as rebuild
def sha(p):
    with p.open("rb")as f:return hashlib.file_digest(f,"sha256").hexdigest()
def read(p):return json.loads(p.read_bytes())
def write(p,d):p.write_text(json.dumps(d,ensure_ascii=False,indent=2)+"\n","utf8")

def check(o):
    digest=sha(o.engine)
    previous=read(o.baseline/"mixed-mining.json")
    mixed=read(o.matrix/"result.json");pins=read(HERE/"originals.json")
    assert previous["plugins"]==mixed["plugins"] and len(mixed["plugins"])==18 and len(previous["matrix"]["server"])==103
    assert mixed["engine"]==digest
    for side,files in mixed["matrix"].items():
        assert files==previous["matrix"][side]|{n:v["sha512"] for n,v in pins.items()}
        assert not set(previous["matrix"][side]) & set(pins)
    assert all(sha(o.matrix/n)==v for n,v in mixed["logs"].items())
    fresh,restart=mixed["runs"]["fresh"],mixed["runs"]["restart"]
    assert fresh["players"]==restart["players"] and fresh["bags"]==restart["bags"]
    for name in ("VolumeA","VolumeB"):
        assert fresh["gpu"][name] and restart["gpu"][name]
        q=fresh["surface"][name];assert q["forgeAppearance"] and q["neoAppearance"] and q["worldLight"]==q["light"] and "facing=east" in q["rotated"]
        rows=fresh["ores"][name]["trials"]
        assert all(row["wear"]==1 and row["bothAir"] for row in rows)
        assert [(row["kind"],row["count"],row["experience"])for row in rows[:2]]==[("wrong",0,0),("silk",1,0)]
        assert len(rows)>=6 and all(row["kind"]=="fortune" and 1<=row["count"]<=4 and row["experience"]>0 for row in rows[2:]) and max(row["count"] for row in rows[2:])>1
    ranking=read(o.rank/"extensions-ranking.json")
    assert ranking["engine"]==digest and ranking["baseline"]==previous["engine"] and len(ranking["ranking"])==291 and ranking["remaining"]+ranking["newlyMatched"]==291
    assert read(o.rank/"sdk-coverage.json")["releaseTagEligible"] is False
    audit=read(o.audit);assert audit["sha256"]==digest and not any(audit["matches"].values()) and not audit["missingOrChangedSources"]
    for platform,previousName in (("forge","forge-junit.json"),("neo","neoforge-junit.json")):
        unit=read(getattr(o,platform+"_tests")/"result.json");old=read(o.baseline/previousName)
        assert unit["engine"]==digest and unit["sources"]==old["sources"]
        for row in unit["cases"].values():assert row["exit"]==0 and row["tests"]==old["cases"]["official"]["tests"] and row["passed"]==(40 if platform=="forge" else 175)
        native=getattr(o,platform);receipt=read(native/"result.json")
        assert receipt["engine"]==digest and sha(native/"harvestcheck.jar")==receipt["fixture"]
        assert all(pins[name]["sha512"]==v for name,v in receipt["authors"].items())
        assert set(receipt["hosts"])==({"official","unity"} if platform=="forge" else {"official","unity-light","unity-full"})
        for host,data in receipt["hosts"].items():
            assert data["result"]==receipt["hosts"]["official"]["result"] and "seeded=" in data["result"] and data["measurements"]
            assert sha(native/host/"contract.log")==data["logSHA256"]
            assert sha(native/host/"mods/harvestcheck.jar")==receipt["fixture"]
            if host.startswith("unity-"):assert "neoVeto=0/0 forgeVeto=0/0" in data["cancellation"]
    if o.out.exists():raise FileExistsError(o.out)
    o.out.parent.mkdir(parents=True,exist_ok=True)
    with tempfile.TemporaryDirectory(dir=o.out.parent)as temp:
        stage=Path(temp);ev=stage/"evidence";ev.mkdir()
        with tempfile.TemporaryDirectory(dir=stage)as tmp:
            classes=Path(tmp);libs=[o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
            cp=os.pathsep.join(map(str,[classes,*libs]));world=o.matrix/"instance/server/world"
            subprocess.run(["javac","--release","25","-proc:none","-cp",cp,"-d",classes,HERE.parent/"review30/SavedWorld.java",HERE/"SavedHarvest.java"],check=True)
            subprocess.run(["java","-cp",cp,"SavedHarvest",world,ev/"closed-save.json"],check=True)
            disk=read(ev/"closed-save.json")
            for who,data in disk["players"].items():
                assert data["bag"]==restart["bags"][who] and data["xp"]==restart["players"][who]["xp"] and data["level"]==restart["players"][who]["level"]
                assert data["enchantments"]=={"1":{"minecraft:silk_touch":1},"2":{"minecraft:fortune":3}}
            cells=disk["blocks"]
            assert cells=={"8,220,10":"minecraft:air","28,220,10":"minecraft:air","8,219,10":"minecraft:bedrock","28,219,10":"minecraft:bedrock","17,220,10":"rangedwirelessredstone:redstone_receiver"}
        sources=stage/"Unity-0.6.1-Harvest-Source.zip"
        rebuild(sources,o.engine,o.cache/"mojang-server-26.2.jar",stage,ev/"clean-source.json")
        for file,name in [(o.matrix/"result.json","mixed-harvest.json"),(HERE/"originals.json","originals.json"),
            (o.forge/"result.json","forge-reference.json"),(o.neo/"result.json","neoforge-reference.json"),(o.forge_tests/"result.json","forge-upstream-tests.json"),(o.neo_tests/"result.json","neoforge-upstream-tests.json"),
            (o.audit,"purity.json"),(ROOT/"README.md","compatibility.md"),(ROOT/"MAINTENANCE.md","MAINTENANCE.md")]:
            shutil.copy2(file,ev/name)
        adapter=o.rank.parent/("adapter-"+digest[:8])/"result.json"
        record=read(adapter)
        assert record["engine"]==digest and record["byteIdentical"] and sha(ROOT/"standalone/lib"/record["adapter"])==record["sha256"]
        shutil.copy2(adapter,ev/"client-adapter-rebuild.json")
        references={}
        for platform,folder,sub in [("forge",o.forge,"minecraftforge/forge"),("neoforge",o.neo,"neoforged/neoforge")]:
            dist=folder/"official/libraries/net"/sub
            argfile,=dist.glob("*/win_args.txt")
            references[platform]={"launcherArguments":sha(argfile),"jars":{p.name:sha(p) for p in sorted(argfile.parent.glob("*.jar"))}}
        write(ev/"native-inputs.json",references)
        for name in ["extensions-ranking.json","author-instructions.tsv","sdk-coverage.json","sdk-symbols.tsv","sdk-inputs.tsv"]:shutil.copy2(o.rank/name,ev/name)
        for folder in [o.forge,o.neo]:
            receipt=read(folder/"result.json")
            for host in receipt["hosts"]:
                log=folder/host/"contract.log"
                lines=[line for line in log.read_text("utf8",errors="replace").splitlines() if any(t in line for t in ("U61HARVEST_RESULT ","U61HARVEST_RAW ","HARVEST_POLICY ","MINING61_BUKKIT denied"))]
                (ev/(receipt["platform"]+"-"+host+"-log.txt")).write_text("\n".join(lines)+"\n"+sha(log)+"  contract.log\n","utf8")
        from PIL import Image
        for name in ("VolumeA","VolumeB"):
            digest_on_fresh=next(r["screenshot"] for r in fresh["ores"][name]["trials"] if r.get("screenshot"))
            for filename,expected in [("fresh-"+name+"-ore.png",digest_on_fresh),("restart-"+name+"-world.png",restart["screenshots"][name])]:
                path=o.matrix/filename;assert sha(path)==expected
                with Image.open(path)as frame:
                    assert frame.size==(960,540) and len(frame.convert("RGB").resize((120,67)).getcolors(10000))>32
                shutil.copy2(path,ev/filename)
        for phase in ("fresh","restart"):
            log=o.matrix/(phase+".log")
            lines=[line for line in log.read_text("utf8",errors="replace").splitlines() if "[CommandsSpy]" not in line and any(t in line for t in ("[Server] HARVEST_", "following entity data: ", "[Server] TOOL_"))]
            (ev/(phase+"-server.txt")).write_text("\n".join(lines)+"\n"+sha(log)+"  server.log\n","utf8")
        write(ev/"checkpoint.json",dict(minecraft="26.2",version="0.6.1-Beta candidate",engine=digest,tagCreated=False,allOfficialBehaviorVerified=False,files={p.name:sha(p)for p in sorted(ev.iterdir())}))
        evidence=stage/"Unity-0.6.1-Harvest-Evidence.zip"
        with zipfile.ZipFile(evidence,"w")as zipout:
            for p in sorted(ev.iterdir()):zipout.writestr(zipfile.ZipInfo(p.name,(2026,1,1,0,0,0)),p.read_bytes(),compress_type=zipfile.ZIP_DEFLATED)
        with zipfile.ZipFile(evidence)as z:assert z.testzip() is None and all(z.read(p.name)==p.read_bytes()for p in ev.iterdir())
        engine=stage/"unity-loader-0.6.1-harvest-candidate.jar";shutil.copy2(o.engine,engine)
        (stage/"SHA256SUMS").write_text("".join(sha(p)+"  "+p.name+"\n" for p in (engine,sources,evidence)),"utf8")
        stage.rename(o.out)
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for key in ("engine","baseline","matrix","rank","audit","forge","neo","forge-tests","neo-tests","cache","out"):p.add_argument("--"+key,required=True,type=lambda v:Path(v).resolve())
    check(p.parse_args())
