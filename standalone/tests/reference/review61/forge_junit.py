"""Compare Forge's matching source-tree JUnit fixtures without changing their assertions."""
from pathlib import Path
import argparse,hashlib,json,os,subprocess,zipfile
from xml.etree import ElementTree

def digest(p):return hashlib.sha256(p.read_bytes()).hexdigest()

def run(o):
    o.out.mkdir()
    src=o.out/"sources";src.mkdir()
    classes=o.out/"classes";classes.mkdir()
    libs=[o.junit,o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar")),o.annotations]
    original=[o.sdk/n for n in ("forge.jar","fmlloader.jar","fmlcore.jar","bus.jar","dist.jar")]+[o.spi]
    cp=lambda lst:os.pathsep.join(map(str,lst))
    selected=[];hashes={}
    with zipfile.ZipFile(o.source) as z:
        for name in ("MutableHashedLinkedMapTest","LazyOptionalTest","TextTableTest"):
            member,=[p for p in z.namelist() if p.endswith("/src/test_old/java/net/minecraftforge/test/"+name+".java")]
            file=src/(name+".java");file.write_bytes(z.read(member))
            hashes[name]=digest(file);selected.append("net.minecraftforge.test."+name)
    subprocess.run(["javac","--release","25","-proc:none","-cp",cp(original+libs),"-d",classes,*sorted(src.glob("*.java"))],check=True)
    result={"engine":digest(o.engine),"sdk":digest(o.sdk/"forge.jar"),"testRevision":"c3289120741132293b2b924155e95f43cb0227b0",
            "sourceSet":"src/test_old; tests compiled unchanged against the 65.1.5 distribution","sourceArchive":digest(o.source),"sources":hashes,"cases":{}}
    for who,jars in (("official",original),("unity",[o.engine])):
        out=o.out/who
        args=["java","-cp",cp([classes,*jars,*libs]),"org.junit.platform.console.ConsoleLauncher","execute",
              "--disable-banner","--disable-ansi-colors","--details=summary","--reports-dir",out]
        for name in selected:args+=["--select-class",name]
        with (o.out/(who+".log")).open("wb") as log:proc=subprocess.run(args,cwd=o.out,stdout=log,stderr=subprocess.STDOUT)
        tests={}
        for xml in out.glob("*.xml"):
            for case in ElementTree.parse(xml).iter("testcase"):
                key=case.attrib["classname"]+"."+case.attrib["name"]
                tests[key]="failed" if case.find("failure") is not None or case.find("error") is not None else "skipped" if case.find("skipped") is not None else "passed"
        result["cases"][who]={"exit":proc.returncode,"tests":tests,"passed":sum(v=="passed" for v in tests.values())}
        print(who,len(tests),result["cases"][who]["passed"],proc.returncode)
    (o.out/"result.json").write_text(json.dumps(result,indent=2),"utf8")
    a,b=result["cases"].values()
    assert a["tests"] and a["tests"]==b["tests"] and a["exit"]==b["exit"]==0,"See JUnit XML or runner logs"
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for name in ("engine","source","sdk","spi","cache","annotations","junit","out"):p.add_argument("--"+name,type=lambda v:Path(v).resolve(),required=True)
    run(p.parse_args())

