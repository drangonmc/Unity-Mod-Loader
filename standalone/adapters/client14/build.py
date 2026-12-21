"""Compile the client API slice from source against the installed vanilla 26.2 SDK."""
import os, subprocess, sys, tempfile, zipfile
from pathlib import Path
ROOT=Path(__file__).resolve().parents[3]
def build(core,home,dest):
    src=Path(__file__).with_name("src")
    files=sorted(src.rglob("*.java"))
    owned={p.relative_to(src).with_suffix("").as_posix() for p in files}
    with tempfile.TemporaryDirectory(dir=os.environ.get("UNITY_BUILD_WORK") or ROOT/".work") as temp:
        temp=Path(temp); api=temp/"unity-api.jar"; classes=temp/"classes";classes.mkdir()
        with zipfile.ZipFile(core) as original,zipfile.ZipFile(api,"w") as view:
            for n in original.namelist():
                if n.endswith(".class") and n[:-6].split("$",1)[0] not in owned:view.writestr(n,original.read(n))
        client = home/"versions/26.2/26.2.jar"
        sdk = temp/"sdk"
        subprocess.run(["java",Path(__file__).with_name("ClientSdk.java"),client,sdk],check=True)
        subprocess.run(["java",ROOT/"standalone/src/main/java/mc/unity/bootstrap/ClientApiAccess.java",client,sdk],check=True)
        cp=[sdk,ROOT/"standalone/vendor/bukkit/annotations-26.1.0.jar",ROOT/"standalone/lib/unity-neo-transfer-26.2.0.93.jar",api,client,*sorted((home/"libraries").rglob("*.jar"))]
        # All signatures for the client implementation come from the real 26.2 SDK.
        subprocess.run(["javac","-proc:none","--release","25","-encoding","UTF-8","-g:none","-cp",os.pathsep.join(map(str,cp)),"-d",str(classes),*files],check=True)
        with zipfile.ZipFile(dest,"w") as out:
            for c in sorted(classes.rglob("*.class")):out.writestr(zipfile.ZipInfo(c.relative_to(classes).as_posix()),c.read_bytes(),compress_type=zipfile.ZIP_DEFLATED)
if __name__=="__main__":build(*(Path(x).resolve() for x in sys.argv[1:]))
