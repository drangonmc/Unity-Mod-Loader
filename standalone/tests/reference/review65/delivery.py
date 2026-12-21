"""Verify stopped saves independently, bind all evidence to the tested binary, and package the candidate."""
import argparse, hashlib, json, os, shutil, subprocess, sys, zipfile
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
    assert {p.name for p in plugins.glob("*.jar")}==set(result["plugins"])|{"transfer-probe.jar"}
    assert result["observer"]==digest(plugins/"transfer-probe.jar")
    assert set(result["runs"])=={"fresh","restart"}
    fresh=result["runs"]["fresh"];restart=result["runs"]["restart"]
    assert fresh["hopperViews"]==[0,0] and fresh["deniedHopper"]==0
    assert len(fresh["views"])==6 and fresh["bags"]==restart["bags"] and fresh["serverInventory"]==restart["serverInventory"]
    assert fresh["machineNbt"]==restart["machineNbt"]
    assert set(fresh["gpu"])==set(restart["gpu"])=={"VolumeA","VolumeB"}
    raw=(test/"fresh.log").read_text("utf8")
    for direction,actor,commit,drawer,cabinet in [
        ("forward","VolumeA","false",1,0),("forward","VolumeA","true",0,1),
        ("reverse","VolumeB","false",0,1),("reverse","VolumeB","true",1,0)]:
        stage=direction+("-commit" if commit=="true" else "-abort")
        assert f"U65_TX {stage} actor={actor} commit={commit} drawer={drawer} cabinet={cabinet} damage=17" in raw
        assert [v["cabinetCount"] for v in fresh["views"][stage]]==[cabinet,cabinet]
    assert "U65_OK conflict drawer=1 cabinet=0" in raw and "U65_HOPPER_CANCELLED" in raw
    assert "PlatformDrawerItemHandler file:" in raw
    def copy(src,relative):
        target=evidence/relative;target.parent.mkdir(parents=True,exist_ok=True);shutil.copyfile(src,target)
    seen = {}
    for key, sample in (("worldEditProperty", "WorldEdit needs an update to support IntegerSetProperty"),
                        ("tinyPipesLoot", "tinypipes:blocks/debug_energy_cell")):
        seen[key] = [line for line in raw.splitlines() if sample in line][:2]
    write(evidence/"startup-observations.json",seen)
    for f in test.glob("*.log"):copy(f,Path("session")/f.name)
    for f in ("fresh.json","restart.json","result.json","matrix.json"):copy(test/f,Path("session")/f)
    for f in ("TransferProbe.java","session.py","SavedMachines.java","AUDIT.md"):copy(HERE/f,Path("protocol")/f)
    copy(o.metadata,"authors/storage-drawers.json")
    native_tom,=[name for name in matrix["server"] if "toms_storage" in name.lower()]
    tom_metadata=o.metadata.with_name("toms-version.json")
    assert any(f["filename"]==native_tom and f["hashes"]["sha512"]==matrix["server"][native_tom]
               for f in read(tom_metadata)["files"])
    copy(tom_metadata,"authors/toms-storage.json")
    reader=work/"tmp"/"save-reader";reader.mkdir(parents=True,exist_ok=True)
    libs=[o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    cp=os.pathsep.join(map(str,[reader,*libs]))
    subprocess.run(["javac","-proc:none","--release","25","-cp",cp,"-d",reader,HERE/"SavedMachines.java",HERE.parent/"review30/SavedWorld.java"],check=True)
    disk=evidence/"disk.json"
    subprocess.run(["java","-cp",cp,"SavedMachines",test/"instance/server/world",disk],check=True)
    assert read(disk)["bags"]==restart["bags"]
    suite=work/"evidence"/o.build.name
    for name,count in (("forge",40),("neo",175)):
        j=read(suite/name/"result.json");assert j["engine"]==digest(engine)
        for row in j["cases"].values():assert row["passed"]==count and row["exit"]==0
        copy(suite/name/"result.json",Path("upstream")/(name+".json"))
    purity=read(suite/"purity.json")
    assert purity["sha256"]==digest(engine) and not any(purity["matches"].values()) and not purity["missingOrChangedSources"]
    copy(suite/"purity.json","purity.json")
    sdk=read(suite/"sdk/sdk-coverage.json")
    assert sdk["engine"]==digest(engine) and not sdk["allOfficialBehaviorVerified"]
    for f in (suite/"sdk").iterdir():
        if f.is_file():copy(f,Path("sdk")/f.name)
    copy(work/"logs"/(o.build.name+"-build.log"),"build.log");copy(ROOT/"MAINTENANCE.md","MAINTENANCE.md")
    source=dest/"Unity-0.6.5-Beta-Source.zip"
    clean_rebuild.check(source,engine,o.cache/"mojang-server-26.2.jar",work/"tmp",evidence/"clean-source.json")
    shutil.copy2(engine,dest/engine.name)
    inventory={p.relative_to(evidence).as_posix():digest(p) for p in sorted(evidence.rglob("*")) if p.is_file() and p.name!="verification.json"}
    write(evidence/"verification.json",{"engine":digest(engine),"source":digest(source),"minecraft":"26.2","candidate":"0.6.5-Beta",
        "pluginCount":18,"serverMods":108,"clientMods":116,"observerProvidesCapabilities":False,
        "officialForgeTestsPassed":40,"officialNeoForgeTestsPassed":175,"allOfficialBehaviorVerified":False,"tagCreated":False,"files":inventory})
    archive=dest/"Unity-0.6.5-Beta-Evidence.zip"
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
