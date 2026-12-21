"""Offline audit of the three published ZIPs, checksums, client installation and a disposable negative copy."""
import argparse,hashlib,json,os,re,subprocess,sys,tempfile,zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path.insert(0,str(HERE.parents[3]/"tools"))
import distribution
VERSION="1.0.0"

def hashfile(file,kind="sha256"):
    with file.open("rb") as f:return hashlib.file_digest(f,kind).hexdigest()

def inventory(folder):
    return {file.relative_to(folder).as_posix():hashfile(file) for file in sorted(folder.rglob("*")) if file.is_file()}

def check_archive(path):
    with zipfile.ZipFile(path) as z:
        entries=z.namelist()
        assert len(entries)==len(set(entries)) and z.testzip() is None,path
        for name in entries:
            parts=name.split("/")
            if "\\" in name or ":" in name or name.startswith("/") or any(n in parts for n in
                    ("..",".git","__pycache__",".work","playerdata","region","crash-reports")):
                raise ValueError("Unexpected entry "+name)
            if name.lower().endswith((".pyc",".pyo",".mca",".mcr",".sqlite",".key",".pem",".pfx","/usercache.json","/eula.txt")):
                raise ValueError("Unexpected entry "+name)
            if name.endswith(".sh") and "Evidence" not in path.name:assert (z.getinfo(name).external_attr>>16)&0o111
        return len(entries)

def check(artifacts,bundle,work):
    work.mkdir(parents=True,exist_ok=True)
    expected={f"Unity-{VERSION}-{part}.zip" for part in ("Standalone","Source","Evidence")}
    checks={}
    for line in (artifacts/"SHA256SUMS").read_text("ascii").splitlines():
        value,name=line.split("  ")
        assert name in expected and name not in checks and hashfile(artifacts/name)==value
        checks[name]=value
    assert set(checks)==expected
    archives={n:check_archive(artifacts/n) for n in sorted(checks)}
    with zipfile.ZipFile(artifacts/f"Unity-{VERSION}-Evidence.zip")as evidence:
        summary=json.loads(evidence.read("verification.json"))
        assert set(evidence.namelist())==set(summary["files"])|{"verification.json"}
        for name,digest in summary["files"].items():
            assert hashlib.sha256(evidence.read(name)).hexdigest()==digest,name
        assert summary["source"]==checks[f"Unity-{VERSION}-Source.zip"]
        assert summary["candidate"]==VERSION and not summary["allOfficialBehaviorVerified"]
        assert set(summary["additionalRuns"])=={"release","plus","options"}
        assert json.loads(evidence.read("clean-source.json"))["byteIdentical"]
        assert json.loads(evidence.read("distribution.json"))["cleanLayoutReproduced"]
        assert not any(json.loads(evidence.read("purity.json"))["matches"].values())
        unverified=json.loads(evidence.read("api/bukkit/boundaries.json"))["observedUnverified"]
        assert len(unverified)==summary["bukkit"]["observedUnverified"]
    if hashfile(bundle)!="cdacdfb25898de5e4b4b0e5ddcc2722f77067e46605709c2d886c000ebb63ec5":
        raise ValueError("Use the original 26.2 server bundle")
    with tempfile.TemporaryDirectory(dir=work,prefix="Unity QA ") as folder:
        scratch=Path(folder)
        runtime=scratch/"独立运行"
        with zipfile.ZipFile(artifacts/f"Unity-{VERSION}-Standalone.zip")as z:z.extractall(runtime)
        assert inventory(runtime)==summary["distributionFiles"]
        result=distribution.verify(runtime)
        assert result["core"]==summary["engine"]
        core=runtime/f"unity-loader-{VERSION}.jar"
        environment=dict(os.environ,TMP=str(scratch),TEMP=str(scratch))
        def launch(*args):
            return subprocess.run(["java","-XX:ActiveProcessorCount=3","-XX:-UsePerfData","-Djava.io.tmpdir="+str(scratch),
                    "-jar",core,*args],env=environment,cwd=scratch,capture_output=True,timeout=150)
        prepare=["--prepare-only","--runtime-dir",scratch/"cache","--server-jar",bundle]
        clean=launch(*prepare)
        if clean.returncode:raise AssertionError(clean.stderr[-500:])
        assert (scratch/"cache/versions/26.2/server-26.2.jar").is_file()
        home=scratch/"client home"
        profile=f"unity-standalone-{VERSION}-26.2"
        for _ in range(2):
            client=launch("--install-client",home)
            if client.returncode:raise AssertionError(client.stderr[-500:])
            metadata=json.loads((home/"versions"/profile/(profile+".json")).read_bytes())
            assert metadata["inheritsFrom"]=="26.2" and metadata["mainClass"]=="mc.unity.bootstrap.ClientEntry"
            files=metadata["libraries"]
            assert len(files)==1
            installed=home/"libraries"/files[0]["downloads"]["artifact"]["path"]
            assert hashfile(installed)==summary["engine"]
            assert inventory(installed.parent/"libraries")==inventory(runtime/"libraries")
        assert inventory(runtime)==summary["distributionFiles"]
        modified=runtime/"libraries/runtime/nightconfig-core-3.9.0.jar"
        data=bytearray(modified.read_bytes());data[len(data)//2]^=1
        modified.write_bytes(data)
        denied=launch(*prepare)
        assert denied.returncode and b"Unity library mismatch" in denied.stdout+denied.stderr
    report={"version":VERSION,"archives":archives,"sha256":checks,"core":result["core"],
            "evidenceFiles":len(summary["files"]),"runtimeFiles":len(summary["distributionFiles"]),
            "prepareOnly":True,"clientInstallTwice":True,"modifiedLibraryRejected":True}
    (work/"installed-verification.json").write_text(json.dumps(report,indent=2)+"\n","utf8")
    print(json.dumps(report))
if __name__=="__main__":
    if not __debug__:raise RuntimeError("Assertions must be enabled")
    parser=argparse.ArgumentParser()
    for k in ("artifacts","bundle","work"):parser.add_argument("--"+k,type=lambda p:Path(p).resolve(),required=True)
    check(**vars(parser.parse_args()))
