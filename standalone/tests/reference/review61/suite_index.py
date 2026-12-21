"""Index source-set files separately from the test cases actually discovered and executed by JUnit."""
import argparse
import hashlib
import json
from pathlib import Path
import zipfile

def sha(data):return hashlib.sha256(data).hexdigest()

def collect(source, platform, observed):
    executed=observed["sources"] if platform=="forge" else {n:v for n,v in observed["sources"].items() if n.endswith(("Test","Tests"))}
    result={}
    with zipfile.ZipFile(source) as archive:
        for entry in archive.namelist():
            if not entry.endswith(".java"):continue
            path=entry.split("/",1)[1]
            if platform=="forge":
                if not path.startswith(("src/test/","src/test_old/","src/gameTest/")):continue
            elif not path.startswith("tests/src/"):continue
            data=archive.read(entry)
            simple=path.rsplit("/",1)[-1][:-5]
            result[path]={"sha256":sha(data),"includedInSelectedJUnitRun":executed.get(simple)==sha(data)}
    return result

if __name__=="__main__":
    p=argparse.ArgumentParser()
    for name in ("forge","neo","evidence"):p.add_argument("--"+name,type=Path,required=True)
    o=p.parse_args()
    report={"scope":"Repository test source files, including fixtures and helper classes. A file count is not a test count or API coverage."}
    for platform in ("forge","neo"):
        observed=json.loads((o.evidence/(platform+"-junit")/"result.json").read_bytes())
        report[platform]=collect(getattr(o,platform),platform,observed)
    (o.evidence/"upstream-suite-index.json").write_text(json.dumps(report,indent=2),"utf8")

