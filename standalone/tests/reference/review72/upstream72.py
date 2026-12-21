"""One fixture compiled once against original SDKs. No Unity on the reference classpath."""
from pathlib import Path
import json,hashlib,sys,subprocess,os,zipfile,io
HERE=Path(__file__).resolve().parent
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def run(engine,sdk,cache,work):
    work.mkdir(exist_ok=True,parents=True)
    libs=[cache/"versions/26.2/server-26.2.jar",*sorted((cache/"libraries").rglob("*.jar"))]
    source=HERE/"Upstream72.java"
    with zipfile.ZipFile(HERE.parents[2]/"vendor/fabric-api-0.161.0+26.2.jar") as bundle:
        key,=[n for n in bundle.namelist() if "/fabric-transfer-api-v1-" in n and n.endswith(".jar")]
        transfer=work/Path(key).name
        transfer.write_bytes(bundle.read(key))
    refs=[sdk/"forge.jar",sdk/"neo.jar",transfer]
    def cp(files):return os.pathsep.join(str(p) for p in [work,*files,*libs])
    subprocess.run(["javac","-encoding","UTF-8","--release","25","-proc:none","-cp",cp(refs),"-d",work,source],check=True,cwd=work)
    checks={}
    for name,env in (("upstream",refs),("unity",[engine])):
        process=subprocess.run(["java","-cp",cp(env),"qa.review72.Upstream72"],capture_output=True,cwd=work)
        (work/(name+".log")).write_bytes(process.stdout+process.stderr)
        if process.returncode:raise ValueError(process.stderr[-700:])
        checks[name]=[l for l in process.stdout.decode("utf8").splitlines() if l.startswith("CHECK ")]
    assert len(checks["upstream"])==6 and checks["upstream"]==checks["unity"],checks
    result={"engine":sha(engine),"sdk":{f.name:sha(f)for f in refs},"fixture":sha(source),"checks":checks,"identical":True}
    (work/"result.json").write_text(json.dumps(result,indent=2),"utf8")
    print(checks["unity"])
if __name__=="__main__":run(*(Path(s).resolve()for s in sys.argv[1:]))