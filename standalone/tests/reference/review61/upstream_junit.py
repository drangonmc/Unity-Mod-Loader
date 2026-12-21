"""Compile unmodified upstream suites once and run the same test classes on each implementation."""
from pathlib import Path
import argparse,hashlib,json,os,re,subprocess,zipfile
from xml.etree import ElementTree

CLASSES=("CombinedResourceHandlerTest","EmptyResourceHandlerTest","RangedResourceHandlerTest",
         "ResourceHandlerUtilTest","TransactionTests","TransactionalRandomTests","VoidingResourceHandlerTest")
COMMON=("MutableHashedLinkedMapTest","InsertableLinkedOpenCustomHashSetTest","ExtraCodecsTests","JarContentsPackResourcesTest")
HELPERS=("HandlerTestUtil","MockResourceHandler","TestResource")
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()

def run(o):
    out=o.out;out.mkdir()
    sources=out/"src";sources.mkdir()
    classes=out/"classes";classes.mkdir()
    with zipfile.ZipFile(o.source) as archive:
        files={}
        for name in CLASSES+HELPERS+COMMON:
            path,=[p for p in archive.namelist() if p.endswith("/tests/src/junit/java/net/neoforged/neoforge/unittest/"+("" if name in COMMON else "transfer/")+name+".java")]
            dest=sources/(name+".java");dest.write_bytes(archive.read(path));files[name]=sha(dest)
    game=o.cache/"versions/26.2/server-26.2.jar"
    libs=[o.junit,o.assertj,game,*sorted((o.cache/"libraries").rglob("*.jar")),o.annotations]
    upstream=[o.sdk/"neo.jar",o.sdk/"neo-bus.jar",o.sdk/"neo-loader.jar",o.sdk/"dist.jar"]
    cp=lambda files:os.pathsep.join(map(str,files))
    subprocess.run(["javac","--release","25","-proc:none","-cp",cp([*upstream,*libs]),"-d",classes,*sorted(sources.glob("*.java"))],check=True)
    cases={}
    for target,jars in (("official",upstream),("unity",[o.engine])):
        reports=out/target
        args=["java","-cp",cp([classes,*jars,*libs]),"org.junit.platform.console.ConsoleLauncher","execute",
              "--disable-banner","--disable-ansi-colors","--details=summary","--reports-dir",reports]
        for c in CLASSES+COMMON:args+=["--select-class","net.neoforged.neoforge.unittest."+("" if c in COMMON else "transfer.")+c]
        with (out/(target+".log")).open("wb") as log:proc=subprocess.run(args,stdout=log,stderr=subprocess.STDOUT)
        tests={}
        for p in reports.glob("*.xml"):
            for node in ElementTree.parse(p).iter("testcase"):
                key=node.attrib["classname"]+"."+node.attrib["name"]
                tests[key]="failed" if node.find("failure") is not None or node.find("error") is not None else "skipped" if node.find("skipped") is not None else "passed"
        cases[target]=dict(exit=proc.returncode,tests=tests,passed=sum(v=="passed" for v in tests.values()))
    summary=dict(engine=sha(o.engine),reference=sha(o.sdk/"neo.jar"),sourceArchive=sha(o.source),sources=files,
                 dependencies={p.name:sha(p) for p in (o.junit,o.assertj)},cases=cases)
    (out/"result.json").write_text(json.dumps(summary,indent=2),"utf8")
    for target,row in cases.items():
        print(target,len(row["tests"]),row["passed"],"exit",row["exit"])
    if cases["official"]["tests"]!=cases["unity"]["tests"] or not cases["unity"]["tests"] or any(row["exit"]!=0 for row in cases.values()):
        raise ValueError("See the two JUnit XML reports")

if __name__=="__main__":
    parser=argparse.ArgumentParser()
    for key in ("engine","source","cache","sdk","out","junit","assertj","annotations"):parser.add_argument("--"+key,required=True,type=lambda s:Path(s).resolve())
    run(parser.parse_args())

