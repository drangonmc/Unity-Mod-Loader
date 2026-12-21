"""Inventory pinned upstream public/protected declarations independently of sampled author mods."""
from pathlib import Path
import argparse
import collections
import csv
import hashlib
import json
import subprocess

HERE=Path(__file__).resolve().parent
SDK=("forge.jar","fmlloader.jar","fmlcore.jar","javafmllanguage.jar","bus.jar","dist.jar","neo.jar","neo-loader.jar","neo-bus.jar")

def measure(engine,sdk,spi,out):
    out.mkdir(exist_ok=True,parents=True)
    subprocess.run(["java",HERE/"SdkInventory.java",out,engine,*[sdk/name for name in SDK],spi],check=True)
    counts={}
    packages=collections.Counter()
    with (out/"sdk-symbols.tsv").open(encoding="utf8",newline="") as stream:
        for r in csv.DictReader(stream,delimiter="\t"):
            kind="types" if r["declaration"]=="TYPE" else "members"
            platform=counts.setdefault(r["platform"],{})
            count=platform.setdefault(kind,{"checked":0,"matched":0,"unmatched":0})
            count["checked"]+=1
            count["matched" if r["matched"]=="true" else "unmatched"]+=1
            if r["matched"]=="false":packages[(r["platform"],r["owner"].rsplit("/",1)[0],kind)]+=1
    with (out/"sdk-gap-by-package.tsv").open("w",encoding="utf8",newline="") as stream:
        w=csv.writer(stream,delimiter="\t");w.writerow(["platform","package","kind","unmatched"])
        for (platform,package,kind),count in packages.most_common():w.writerow((platform,package,kind,count))
    report={"engine":hashlib.sha256(engine.read_bytes()).hexdigest(),"declarations":counts,
            "scope":"Public/protected JVM declarations under the two platform namespaces in the inputs listed in sdk-inputs.tsv; includes internal implementation packages. Static analysis only.",
            "method":"Match type kind and visibility plus field/method names, JVM descriptors and staticness. Inheritance is traversed within platform namespaces and, on Unity, its private implementation namespace. Generic signatures, substituted game-class members and live behavior require separate tests.",
            "allOfficialBehaviorVerified":False,"releaseTagEligible":False}
    (out/"sdk-coverage.json").write_text(json.dumps(report,indent=2),"utf8")
    return report

if __name__=="__main__":
    p=argparse.ArgumentParser()
    for name in ("engine","sdk","spi","out"):p.add_argument("--"+name,required=True,type=Path)
    a=p.parse_args();print(measure(a.engine,a.sdk,a.spi,a.out)["declarations"])

