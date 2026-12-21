"""Rebuild Forge biome codec registration against Unity and Minecraft 26.2."""
from pathlib import Path
import os,subprocess,sys,tempfile,zipfile
root=Path(__file__).resolve().parents[3]
core,cache,out=map(lambda p:Path(p).resolve(),sys.argv[1:])
work = Path(os.environ.get("UNITY_BUILD_WORK", out.parent))
work.mkdir(parents=True, exist_ok=True)
with tempfile.TemporaryDirectory(dir=work) as tmp:
    classes=Path(tmp)/"classes";classes.mkdir()
    cp=[core,cache/"versions/26.2/server-26.2.jar",*sorted((cache/"libraries").rglob("*.jar"))]
    subprocess.run(["javac","--release","25","-g:lines,source","-encoding","UTF-8","-proc:none","-cp",os.pathsep.join(map(str,cp)),"-d",classes,*sorted(Path(__file__).with_name("src").rglob("*.java"))],check=True)
    with zipfile.ZipFile(out,"w") as z:
        for file in sorted(classes.rglob("*.class")):z.writestr(zipfile.ZipInfo(file.relative_to(classes).as_posix()),file.read_bytes(),compress_type=zipfile.ZIP_DEFLATED)
