"""Verify which stage an unchanged Forge original reaches on the candidate."""
import argparse
import hashlib
import json
import shutil
import subprocess
from pathlib import Path

def digest(path, method):
    with path.open("rb") as stream: return hashlib.file_digest(stream, method).hexdigest()

def run(o):
    mods=o.out/"mods";mods.mkdir(parents=True)
    shutil.copy2(o.original,mods/o.original.name);shutil.copy2(o.eula,o.out/"eula.txt")
    (o.out/"server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\n")
    path=o.out/"preflight.log"
    with path.open("wb") as log:
        p=subprocess.run(["java","-Dstdout.encoding=UTF-8","-Dstderr.encoding=UTF-8","-jar",o.engine,"--server-jar",o.cache/"mojang-server-26.2.jar","--runtime-dir",o.cache,"nogui"],
            cwd=o.out,stdout=log,stderr=subprocess.STDOUT,timeout=90)
    s=path.read_text("utf8",errors="replace")
    assert p.returncode and "AttachCapabilitiesEvent$Entities" in s and "Duplicate or reserved mod class" not in s
    (o.out/"result.json").write_text(json.dumps(dict(engine=digest(o.engine,"sha256"),original=o.original.name,originalSHA512=digest(o.original,"sha512"),
        classCollisionCleared=True,playable=False,firstMissing="net.minecraftforge.event.AttachCapabilitiesEvent$Entities"),indent=2),"utf8")
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for k in ("out","original","cache","engine","eula"):p.add_argument("--"+k,required=True,type=lambda x:Path(x).resolve())
    run(p.parse_args())
