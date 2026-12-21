"""Verify baseline, runtime, disk and clean-source evidence before creating a local candidate."""
import argparse,json,os,re,shutil,subprocess,sys,tempfile,zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
ROOT=HERE.parents[3]
sys.path.insert(0,str(HERE.parent/"review60"))
from clean_rebuild import check as rebuild
from hashlib import file_digest

def sha(path,algorithm="sha256"):
    with path.open("rb") as f:return file_digest(f,algorithm).hexdigest()
def read(path):return json.loads(path.read_bytes())
def write(path,obj):path.write_text(json.dumps(obj,ensure_ascii=False,indent=2)+"\n","utf8")
def require(ok,msg):
    if not ok:raise ValueError(msg)
def excerpt(log,target):
    keys=("U62_","XP62 block=","B62 plugin x=","B62_PREVIOUS ","FABRIC62_NATIVE ")
    lines=[line for line in log.read_text("utf8",errors="replace").splitlines() if any(k in line for k in keys)]
    require(lines,log)
    target.write_text("\n".join(lines)+"\n"+sha(log)+"  "+log.name+"\n","utf8")

def protocols(o,ev,engine):
    before=read(o.previous/"result.json");after=read(o.positive/"result.json")
    require(before["inputs"]==after["inputs"] and after["engine"]==engine and before["engine"]==read(o.baseline/"checkpoint.json")["engine"],"identical XP fixtures")
    for name,folder,data,expected in [("previous",o.previous,before,[[0,0,5,5],[0,0,0,3]]),("candidate",o.positive,after,[[5,5,5,5],[5,0,5,3]])]:
        for mode,values in zip(("bare","reader"),expected,strict=True):
            row=data["cases"][mode];log=folder/mode/"contract.log"
            require(json.loads(row["result"])==values and row["logSHA256"]==sha(log),(name,mode))
            excerpt(log,ev/(name+"-"+mode+"-xp.txt"))
        write(ev/(name+"-xp.json"),data)
    for plat,folder,unit,oldname in [("forge",o.forge,o.forge_tests,"forge-upstream-tests.json"),("neo",o.neo,o.neo_tests,"neoforge-upstream-tests.json")]:
        result=read(folder/"result.json")
        require(result["engine"]==engine and result["fixture"]==sha(folder/"fixture/surfacecheck.jar"),plat)
        require(set(result["hosts"])=={"official","unity-bare","unity","unity-full"},plat+" modes")
        for host,row in result["hosts"].items():
            log=folder/host/"contract.log"
            require(sha(log)==row["logSHA256"] and row["result"]==result["hosts"]["official"]["result"],log)
            require(sha(folder/host/"mods/surfacecheck.jar")==result["fixture"],"installed fixture")
            for n,digest in result["authors"].items():require(sha(folder/host/"mods"/n,"sha512")==digest,n)
            spawner,custom=map(int,re.fullmatch(r"spawner=(\d+) customHarvest=(\d+)",row["xp"]).groups())
            forge_only=plat=="forge" and host in ("official","unity-bare")
            require((15<=spawner<=43 if forge_only else spawner==0) and custom==(0 if plat=="forge" and host=="official" else 9),row)
            if plat=="forge":require(row["registeredOre"]=="directForge=true plainOre=6 silkSamples=0",row)
            else:require(row["authorChecks"]=="Puzzles Lib shelf=2.75 primary=silk equip=head",row)
            if host!="official":require(row["fabric"]==("drops=[5, 5, 5, 5] overloads=5/5/5" if host=="unity-bare" else "drops=[5, 0, 5, 3] overloads=5/5/5"),row)
            excerpt(log,ev/(plat+"-"+host+".txt"))
        write(ev/(plat+"-reference.json"),result)
        junit=read(unit/"result.json");old=read(o.baseline/oldname)
        require(junit["engine"]==engine and junit["sources"]==old["sources"],plat+" test sources")
        for row in junit["cases"].values():require(row["exit"]==0 and row["tests"]==old["cases"]["official"]["tests"] and row["passed"]==len(row["tests"]),plat+" JUnit")
        write(ev/oldname,junit)
    native=read(o.fabric/"result.json");require(native["engine"]==engine,"Fabric engine")
    for host,row in native["hosts"].items():
        log=o.fabric/host/"direct.log";require(sha(log)==row["logSHA256"],log)
        for n,digest in native["mods"].items():require(sha(o.fabric/host/"mods"/n)==digest,n)
        result=re.fullmatch(r"conditional=5 direct=5 spawner=(\d+)",row["observed"])
        require(result and 15<=int(result[1])<=43,row)
        excerpt(log,ev/("native-fabric-"+host+".txt"))
    write(ev/"fabric-reference.json",native)

def world(o,ev,engine,stage):
    data=read(o.matrix/"result.json");old=read(o.baseline/"mixed-harvest.json")
    require(data["engine"]==engine and data["plugins"]==old["plugins"] and len(data["plugins"])==18,"pack")
    extra=sha(o.matrix/"instance/server/mods/surfacefabric.jar","sha512")
    for side,files in data["matrix"].items():
        require(files==old["matrix"][side]|{"surfacefabric.jar":extra},side)
        for n,digest in files.items():require(sha(o.matrix/"instance"/side/"mods"/n,"sha512")==digest,n)
    for n,digest in data["plugins"].items():require(sha(o.matrix/"instance/server/plugins"/n,"sha512")==digest,n)
    for n,digest in data["logs"].items():require(sha(o.matrix/n)==digest,n)
    fresh,restart=data["runs"]["fresh"],data["runs"]["restart"]
    require(fresh["bags"]==restart["bags"] and fresh["players"]==restart["players"],"restart")
    for name in ("VolumeA","VolumeB"):
        obs=fresh["extra"][name];require(obs["xpAfter"]-obs["xpBefore"]==5 and obs["workbench"]["remainder"]=="minecraft:diamond" and obs["remainderStored"],name)
        trials=fresh["ores"][name]["trials"]
        require([(r["count"],r["experience"])for r in trials[:2]]==[(0,0),(1,0)] and all(r["wear"]==1 for r in trials) and all(r["experience"]>0 for r in trials[2:]),"ore regression")
        require(fresh["gpu"][name] and restart["gpu"][name],"rendering")
        for prefix,digest in [("fresh-"+name+"-ore",trials[2]["screenshot"]),("restart-"+name+"-world",restart["screenshots"][name])]:
            p=o.matrix/(prefix+".png");require(sha(p)==digest,p);shutil.copy2(p,ev/p.name)
    write(ev/"mixed-062.json",data)
    with tempfile.TemporaryDirectory(dir=stage)as temp:
        cp=os.pathsep.join(map(str,[temp,o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]))
        subprocess.run(["javac","--release","25","-proc:none","-cp",cp,"-d",temp,HERE.parent/"review30/SavedWorld.java",HERE.parent/"harvest61/SavedHarvest.java",HERE/"SavedSurfaces.java"],check=True)
        subprocess.run(["java","-cp",cp,"SavedSurfaces",o.matrix/"instance/server/world",ev/"closed-save.json"],check=True)
    disk=read(ev/"closed-save.json")
    for name,who in disk["players"].items():
        require(who["bag"]==restart["bags"][name] and who["xp"]==restart["players"][name]["xp"],name)
        require(who["enchantments"]=={"1":{"minecraft:silk_touch":1},"2":{"minecraft:fortune":3}},"saved enchantments")
    for x in [8,28]:require(disk["blocks"][f"{x},220,10"]=="minecraft:air" and disk["blocks"][f"{x+1},220,10"]=="minecraft:crafting_table","saved workbench")

def seal(o):
    if o.out.exists():raise FileExistsError(o.out)
    o.out.parent.mkdir(exist_ok=True,parents=True);engine=sha(o.engine)
    with tempfile.TemporaryDirectory(dir=o.out.parent)as temp:
        stage=Path(temp);ev=stage/"evidence";ev.mkdir()
        protocols(o,ev,engine);world(o,ev,engine,stage)
        rank=read(o.sdk/"extensions-ranking.json");sdk=read(o.sdk/"sdk-coverage.json");audit=read(o.audit)
        require(rank["engine"]==sdk["engine"]==audit["sha256"]==engine and rank["baseline"]==read(o.baseline/"checkpoint.json")["engine"],"inventory inputs")
        require(not sdk["releaseTagEligible"] and not any(audit["matches"].values()) and not audit["missingOrChangedSources"],"release gate or source audit")
        require(len(rank["ranking"])==267 and rank["newlyMatched"]+rank["remaining"]==267,"coverage baseline")
        for n in ["extensions-ranking.json","sdk-coverage.json","sdk-symbols.tsv","sdk-inputs.tsv","author-instructions.tsv"]:shutil.copy2(o.sdk/n,ev/n)
        shutil.copy2(o.audit,ev/"purity.json");shutil.copy2(ROOT/"MAINTENANCE.md",ev/"MAINTENANCE.md");shutil.copy2(ROOT/"README.md",ev/"compatibility.md")
        source=stage/"Unity-0.6.2-Candidate-Source.zip";rebuild(source,o.engine,o.cache/"mojang-server-26.2.jar",stage,ev/"clean-source.json")
        write(ev/"checkpoint.json",dict(version="0.6.2-Beta candidate",minecraft="26.2",engine=engine,tagCreated=False,allOfficialBehaviorVerified=False,files={p.name:sha(p)for p in sorted(ev.iterdir())}))
        bundle=stage/"Unity-0.6.2-Candidate-Evidence.zip"
        with zipfile.ZipFile(bundle,"w")as z:
            for p in sorted(ev.iterdir()):z.writestr(zipfile.ZipInfo(p.name,(2026,1,1,0,0,0)),p.read_bytes(),compress_type=zipfile.ZIP_DEFLATED)
        with zipfile.ZipFile(bundle)as z:require(z.testzip() is None and all(z.read(p.name)==p.read_bytes()for p in ev.iterdir()),bundle)
        jar=stage/o.engine.name;shutil.copy2(o.engine,jar)
        (stage/"SHA256SUMS").write_text("".join(sha(p)+"  "+p.name+"\n" for p in (jar,source,bundle)),"utf8");stage.rename(o.out)
if __name__=="__main__":
    parser=argparse.ArgumentParser()
    for k in ("out","engine","cache","baseline","forge","neo","forge-tests","neo-tests","sdk","audit","matrix","fabric","previous","positive"):parser.add_argument("--"+k,type=lambda v:Path(v).resolve(),required=True)
    seal(parser.parse_args())
