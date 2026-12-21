"""Produce an offline-verifiable 26.2 candidate after the server, two clients and their saves agree."""
import argparse,hashlib,json,math,os,shutil,subprocess,sys,zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
ROOT=HERE.parents[3]
sys.path.insert(0,str(HERE.parent/"review60"))
import clean_rebuild

def digest(file,alg="sha256"):
    with file.open("rb") as stream:return hashlib.file_digest(stream,alg).hexdigest()

def read(file):return json.loads(file.read_bytes())
def write(file,value):file.write_text(json.dumps(value,indent=2,ensure_ascii=False)+"\n","utf8")

def verify(o):
    trial=o.build.name;engine=next(o.build.glob("unity-loader*.jar"));sha=digest(engine)
    work=o.build.parent;d=o.out;d.mkdir(parents=True,exist_ok=True)
    evidence=d/"evidence";evidence.mkdir(exist_ok=True);suite=work/"evidence"/trial
    def copy(source,target):
        target=evidence/target;target.parent.mkdir(exist_ok=True,parents=True);shutil.copy2(source,target)
    def logs(folder,category):
        for p in folder.rglob("*"):
            if p.is_file() and (p.suffix==".log" or p.name in {"result.json","fresh.json","restart.json","observed.json"}):
                copy(p,Path(category)/p.relative_to(folder))
    def same(a,b):
        if isinstance(a,(float,int)) and isinstance(b,(float,int)):return math.isclose(a,b,abs_tol=0.0001,rel_tol=0.00001)
        if isinstance(a,dict) and isinstance(b,dict):return a.keys()==b.keys() and all(same(a[k],b[k]) for k in a)
        if isinstance(a,list) and isinstance(b,list):return len(a)==len(b) and all(same(x,y) for x,y in zip(a,b))
        return a==b
    tests=read(suite/"jobs.json")
    assert tests and all(v==0 for v in tests.values()),tests
    roles={};paths={}
    for role in ("paper","unity"):
        folder=work/"runs"/(trial+"-"+role);paths[role]=folder
        result=read(folder/"result.json");roles[role]=result
        assert result["engine"]==sha and set(result["runs"])=={"fresh","restart"}
        a,b=result["runs"]["fresh"],result["runs"]["restart"]
        assert a["serverInventory"]==b["serverInventory"] and a["bags"]==b["bags"] and set(b["bags"])=={"VolumeA","VolumeB"}
        assert a["transfer"]["denied"]==[8,0,0] and a["transfer"]["allowed"]==[0,0,8]
        assert a["transfer"]["replacement"]=={"ironConsumed":1,"diamondsReceived":1}
        logs(folder,role)
    a=roles["paper"]["runs"]["fresh"]["damage"];b=roles["unity"]["runs"]["fresh"]["damage"]
    assert same(a,b) and len(a)==12,(a,b)
    for name,case in b.items():
        hp=case["serverAndClients"];assert len(hp)==3 and all(same(hp[0],x) for x in hp[1:]),name
    assert roles["paper"]["plugin"]==roles["unity"]["plugin"]
    mix=roles["unity"]
    assert [len(mix["matrix"][k]) for k in ("server","VolumeA","VolumeB")]==[107,115,115] and len(mix["originalPlugins"])==18
    folder=paths["unity"]/"instance"
    for role,files in mix["matrix"].items():
        actual=folder/role/"mods"
        assert all(digest(actual/name,"sha512")==value for name,value in files.items())
        assert digest(actual/"machines.jar")==mix["fixture"] and len(list(actual.glob("*.jar")))==len(files)+1
    plugs=folder/"server/plugins"
    assert all(digest(plugs/name,"sha512")==value for name,value in mix["originalPlugins"].items())
    assert digest(plugs/"behavior.jar")==mix["plugin"] and len(list(plugs.glob("*.jar")))==19
    assert mix["runs"]["fresh"]["machineViews"]==mix["runs"]["restart"]["machineViews"]==[6,6]
    raw=(paths["unity"]/"fresh.log").read_text("utf8",errors="replace")
    for term in ["U64_DIRECTION forge-to-neo damage=17 rollback=true commit=true","U64_DIRECTION neo-to-forge damage=17 rollback=true commit=true","U64_HANDLE_OK"]:
        assert term in raw,term
    disk=o.work_dir/"disk-reader";disk.mkdir(exist_ok=True,parents=True)
    libs=[o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    cp=os.pathsep.join(map(str,[disk,*libs]))
    subprocess.run(["javac","--release","25","-proc:none","-d",disk,"-cp",cp,HERE.parent/"review30/SavedWorld.java",HERE/"SavedTransfer.java"],check=True)
    for role,folder in paths.items():
        receipt=evidence/role/"closed-world.json"
        subprocess.run(["java","-cp",cp,"SavedTransfer",folder/"instance/server/world",role,receipt],check=True)
        assert read(receipt)["bags"]==roles[role]["runs"]["restart"]["bags"],(role,read(receipt)["bags"],roles[role]["runs"]["restart"]["bags"])
    for name,prefix in [("refund","refund"),("capability","cap"),("saves","saves"),("meta","meta"),("host","host"),("fabric","fabric")]:
        selected={"capability":"subscriber-valid","fabric":"phase-final"}
        path=work/"runs"/selected.get(name,prefix+"-"+trial)
        assert read(path/"result.json")["engine"]==sha
        logs(path,name)
    assert "U64_REFUNDS deadHeld=true keepHeld=true dropped=3" in (evidence/"refund/transaction.log").read_text("utf8",errors="replace")
    assert "externalClear=0 legacy=39" in read(evidence/"saves/result.json")["observed"]
    for role in ("official","unity"):assert "U64_CAP oldKeyAbsent=true" in (evidence/"capability"/role/"contract.log").read_text("utf8",errors="replace")
    for role in ("official","unity"):assert "U64_SUBSCRIBER owner=capreview" in (evidence/"capability"/role/"contract.log").read_text("utf8",errors="replace")
    cfg=paths["unity"]/"instance/server/config/keep_but_penalty.toml"
    copy(cfg,"unity/keep_but_penalty.toml")
    for name,num in [("forge",40),("neo",175)]:
        results=read(suite/name/"result.json");assert results["engine"]==sha
        for host in ("official","unity"):
            values=results["cases"][host]["tests"];assert len(values)==num and set(values.values())=={"passed"}
        for f in (suite/name).rglob("*"):
            if f.suffix in (".xml",".log") or f.name=="result.json":copy(f,Path("junit")/name/f.relative_to(suite/name))
    assert read(suite/"sdk/sdk-coverage.json")["engine"]==sha
    for f in (suite/"sdk").iterdir():copy(f,Path("sdk")/f.name)
    corpus=read(suite/"corpus/result.json");assert corpus["after"]==sha
    for group in corpus["groups"].values():assert group["files"]==50 and not group["newUnexplainedGaps"]
    for f in (suite/"corpus").iterdir():
        if f.is_file():copy(f,Path("corpus")/f.name)
    purity=read(suite/"purity.json");assert purity["sha256"]==sha and not any(purity["matches"].values()) and not purity["missingOrChangedSources"]
    copy(suite/"purity.json","purity.json");copy(HERE/"AUDIT.md","AUDIT.md");copy(ROOT/"MAINTENANCE.md","MAINTENANCE.md")
    for file in (work/"logs").glob(trial+"-*.log"):copy(file,Path("drivers")/file.name)
    write(evidence/"comparison.json",{"engine":sha,"plugin":mix["plugin"],"matchingDamageCases":list(a),"damage":b,
          "hopper":mix["runs"]["fresh"]["transfer"],"machineBalances":{"quarry":6,"destinationBarrel":1,"drawer":6,"hopper":0},"tests":tests})
    archive=d/"Unity-0.6.4-Beta-Source.zip"
    clean_rebuild.check(archive,engine,o.cache/"mojang-server-26.2.jar",work/"tmp",evidence/"clean-source.json")
    shutil.copy2(engine,d/engine.name);assert digest(d/engine.name)==sha
    entries={f.relative_to(evidence).as_posix():{"bytes":f.stat().st_size,"sha256":digest(f)} for f in sorted(evidence.rglob("*")) if f.is_file() and f.name!="verification.json"}
    write(evidence/"verification.json",{"version":"0.6.4-Beta","minecraft":"26.2","engine":sha,"source":digest(archive),
         "allOfficialBehaviorVerified":False,"tagCreated":False,"files":entries})
    proof=d/"Unity-0.6.4-Beta-Evidence.zip"
    with zipfile.ZipFile(proof,"w",compression=zipfile.ZIP_DEFLATED)as z:
        for f in sorted(evidence.rglob("*")):
            if f.is_file():z.write(f,f.relative_to(evidence).as_posix())
    with zipfile.ZipFile(proof)as z:
        assert z.testzip() is None
        for n,row in entries.items():
            with z.open(n)as f:assert hashlib.file_digest(f,"sha256").hexdigest()==row["sha256"]
    (d/"SHA256SUMS").write_text("".join(digest(file)+"  "+file.name+"\n" for file in (d/engine.name,archive,proof)),"ascii")
    print((d/"SHA256SUMS").read_text())
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for key in ("build","cache","out","work-dir"):p.add_argument("--"+key,required=True,type=lambda x:Path(x).resolve())
    verify(p.parse_args())
