"""Compile the client API slice from source against the installed vanilla 26.2 SDK."""
import hashlib, json, os, subprocess, sys, tempfile, zipfile
from pathlib import Path
ROOT=Path(__file__).resolve().parents[3]

def verified(path, expected, algorithm="sha256"):
    with path.open("rb") as stream:
        if hashlib.file_digest(stream,algorithm).hexdigest()!=expected:
            raise ValueError(f"Client SDK digest mismatch: {path.name}")
    return path

def pinned(path):
    checksums=(path.parent/"SHA256SUMS").read_text("utf8").splitlines()
    pins={name:digest for digest,name in (line.split("  ",1) for line in checksums if line.strip())}
    return verified(path,pins[path.name])

def client_files(home):
    descriptor=verified(home/"versions/26.2/26.2.json","cf103b8fab4900562221bf7f23b72725dd9a914a","sha1")
    spec=json.loads(descriptor.read_bytes())
    client=verified(home/"versions/26.2/26.2.jar",spec["downloads"]["client"]["sha1"],"sha1")
    platform={"win32":"windows","darwin":"osx","linux":"linux"}.get(sys.platform,sys.platform)
    libraries=[]
    for lib in spec["libraries"]:
        allowed="rules" not in lib
        for rule in lib.get("rules",[]):
            if rule.get("os",{}).get("name",platform)==platform:
                allowed=rule["action"]=="allow"
        if allowed:
            artifact=lib["downloads"]["artifact"]
            libraries.append(verified(home/"libraries"/artifact["path"],artifact["sha1"],"sha1"))
    return client, sorted(libraries)

def build(core,home,dest):
    src=Path(__file__).with_name("src")
    files=sorted(src.rglob("*.java"))
    owned={p.relative_to(src).with_suffix("").as_posix() for p in files}
    with tempfile.TemporaryDirectory(dir=os.environ.get("UNITY_BUILD_WORK") or ROOT/".work") as temp:
        temp=Path(temp); api=temp/"unity-api.jar"; classes=temp/"classes";classes.mkdir()
        with zipfile.ZipFile(core) as original,zipfile.ZipFile(api,"w") as view:
            for n in original.namelist():
                if n.endswith(".class") and n[:-6].split("$",1)[0] not in owned:view.writestr(n,original.read(n))
        client,libraries=client_files(home)
        annotations=pinned(ROOT/"standalone/vendor/bukkit/annotations-26.1.0.jar")
        transfer=pinned(ROOT/"standalone/lib/unity-neo-transfer-26.2.0.93.jar")
        sdk = temp/"sdk"
        subprocess.run(["java",Path(__file__).with_name("ClientSdk.java"),client,sdk],check=True)
        subprocess.run(["java",ROOT/"standalone/src/main/java/mc/unity/bootstrap/ClientApiAccess.java",client,sdk],check=True)
        cp=[sdk,annotations,transfer,api,client,*libraries]
        # All signatures for the client implementation come from the real 26.2 SDK.
        subprocess.run(["javac","-proc:none","--release","25","-encoding","UTF-8","-g:lines,source","-cp",os.pathsep.join(map(str,cp)),"-d",str(classes),*files],check=True)
        with zipfile.ZipFile(dest,"w") as out:
            for c in sorted(classes.rglob("*.class")):out.writestr(zipfile.ZipInfo(c.relative_to(classes).as_posix()),c.read_bytes(),compress_type=zipfile.ZIP_DEFLATED)
if __name__=="__main__":build(*(Path(x).resolve() for x in sys.argv[1:]))
