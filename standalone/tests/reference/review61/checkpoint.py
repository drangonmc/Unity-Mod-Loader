"""Build and verify a local checkpoint for an untagged candidate."""
import argparse
import hashlib
import json
import shutil
import sys
import tempfile
from pathlib import Path
from types import SimpleNamespace

from candidate import collect
HERE=Path(__file__).resolve().parent
ROOT=HERE.parents[3]
sys.path.insert(0,str(HERE.parent/"review60"))
from clean_rebuild import check

def run(o):
    runtime=o.runtime
    digest=hashlib.sha256(o.engine.read_bytes()).hexdigest()
    for receipt in ("mixed55","native","plugins","neoforge","fabric","transfer","language","stock","paper","bounds"):
        if (runtime/(receipt+".passed")).read_text()!=digest:raise ValueError(receipt)
    o.out.parent.mkdir(parents=True,exist_ok=True)
    with tempfile.TemporaryDirectory(dir=o.out.parent) as temp:
        delivery=Path(temp)
        source=delivery/"Unity-0.6.1-Candidate-Source.zip"
        check(source,o.engine,o.bundle,runtime,o.work/"clean-source.json")
        pack=delivery/"Unity-0.6.1-Candidate-Evidence.zip"
        collect(SimpleNamespace(engine=o.engine,runtime=runtime,work=o.work,mixed=runtime/("extensions-run" if o.extensions else "mixed55"),extensions=o.extensions,plugins=runtime/"clipboard2",
                                native=runtime/"native-run",out=pack,baseline=o.baseline))
        local=delivery/"unity-loader-0.6.1-candidate.jar"
        shutil.copy2(o.engine,local)
        rows=[hashlib.sha256(p.read_bytes()).hexdigest()+"  "+p.name for p in (local,source,pack)]
        (delivery/"SHA256SUMS").write_text("\n".join(rows)+"\n","utf8")
        if o.out.exists():raise FileExistsError(o.out)
        delivery.rename(o.out)

if __name__=="__main__":
    parser=argparse.ArgumentParser()
    for name in ("engine","work","runtime","bundle","baseline","out"):parser.add_argument("--"+name,required=True,type=lambda v:Path(v).resolve())
    parser.add_argument("--extensions",action="store_true")
    run(parser.parse_args())

