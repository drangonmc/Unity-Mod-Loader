"""Trace matching author calls/overrides and compare block/item extension descriptors at both checkpoints."""
import argparse,csv,hashlib,json,subprocess
from pathlib import Path
HERE=Path(__file__).resolve().parent
TYPES={
    "IForgeBlock","IForgeItem","IBlockExtension","IItemExtension",
    "IForgeBlockState","IForgeItemStack","IBlockStateExtension","IItemStackExtension",
}
def declarations(path):
    with path.open(encoding="utf8",newline="") as lines:
        return {(r["owner"],r["declaration"]):r["matched"]=="true" for r in csv.DictReader(lines,delimiter="\t")
                if r["owner"].rsplit("/",1)[-1] in TYPES and r["declaration"].startswith("M ")}
def run(o):
    before=declarations(o.before/"sdk-symbols.tsv");after=declarations(o.after/"sdk-symbols.tsv")
    assert before.keys()==after.keys()
    results={}
    for owner in sorted({key[0] for key in before}):
        methods=sorted(name for cls,name in before if cls==owner)
        results[owner]={"sdkMembers":len(methods),"matchedBefore":sum(before[owner,m] for m in methods),
            "matchedAfter":sum(after[owner,m] for m in methods),
            "added":[m for m in methods if after[owner,m] and not before[owner,m]],
            "remaining":[m for m in methods if not after[owner,m]]}
    inputs={f.name:f for d in (o.corpus/"forge",o.corpus/"neoforge",o.base) for f in d.glob("*.jar")}
    for p in o.authors:inputs[p.name]=p
    output=o.out/"author-extension-uses.tsv"
    subprocess.run(["java","-Xmx1800m",HERE.parent/"review61/ExtensionUses.java",o.sdk/"forge.jar",o.sdk/"neo.jar",o.client,output,*sorted(inputs.values())],check=True)
    rows=list(csv.DictReader(output.open(encoding="utf8"),delimiter="\t"))
    expected=json.loads((HERE/"originals.json").read_bytes())
    tested={}
    for p in o.authors:
        assert hashlib.sha512(p.read_bytes()).hexdigest()==expected[p.name]["sha512"]
        found=[r for r in rows if r["jar"]==p.name and r["kind"]=="override"]
        assert found,p.name
        tested[p.name]={"methods":found,**expected[p.name]}
    (o.out/"block-item-coverage.json").write_text(json.dumps({"engine":hashlib.sha256(o.engine.read_bytes()).hexdigest(),
        "scope":"Direct public/protected methods of eight pinned extension interfaces. Shared inherited implementations are resolved in both snapshots. Static method matches are not runtime coverage.",
        "interfaces":results,"authorJarsScanned":len(inputs),"testedAuthorOverrides":tested},indent=2),"utf8")
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for key in ("before","after","engine","corpus","base","sdk","client","out"):p.add_argument("--"+key,required=True,type=lambda s:Path(s).resolve())
    p.add_argument("--authors",nargs="+",required=True,type=lambda s:Path(s).resolve())
    run(p.parse_args())

