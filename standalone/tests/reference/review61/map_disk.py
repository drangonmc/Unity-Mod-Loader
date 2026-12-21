"""Record the same players' region archives at the first stop and after the second close."""
import hashlib
import json
from pathlib import Path
import sys
import time
import zipfile

def regions(root):
    result={}
    for who in ("VolumeA","VolumeB"):
        base=root/"instance"/who/"xaero/world-map"
        files={}
        for archive in base.rglob("*.zip"):
            with zipfile.ZipFile(archive) as z:
                region=z.read("region.xaero")
                if region:
                    files[archive.relative_to(base).as_posix()]={"size":len(region),"sha256":hashlib.sha256(region).hexdigest()}
        if not files:raise AssertionError("No persisted map regions for "+who)
        result[who]=files
    return result

def capture(root,out):
    old=out/"world-map-first-stop.json"
    for phase,marker in [("first","fresh-result.json"),("restart","result.json")]:
        deadline=time.monotonic()+550
        while not (root/marker).is_file():
            if time.monotonic()>deadline:raise TimeoutError(marker)
            time.sleep(.4)
        if phase=="first":
            if (root/"restart-VolumeA-worldmap.png").is_file():raise AssertionError("First stop sampling too late")
            fresh=regions(root)
            old.write_text(json.dumps(fresh,indent=2),"utf8")
        else:
            restored=regions(root)
            same={p:[k for k,v in fresh[p].items() if restored[p].get(k)==v] for p in fresh}
            if not all(same.values()):raise AssertionError("No unchanged map region for each player")
            (out/"world-map-persistence.json").write_text(json.dumps({"engine":json.loads((root/marker).read_bytes())["engine"],
                "firstStop":fresh,"secondStop":restored,"unchangedRegions":same},indent=2),"utf8")

if __name__=="__main__":capture(Path(sys.argv[1]),Path(sys.argv[2]))

