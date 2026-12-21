"""Record public SDK method bodies reached by the selected upstream tests. A JaCoCo hit is execution evidence only."""
from pathlib import Path
import argparse,csv,hashlib,json,os,re,subprocess,zipfile
from xml.etree import ElementTree

def run(o):
    o.out.mkdir()
    index={}
    with o.index.open(encoding="utf8") as f:
        for row in csv.DictReader(f,delimiter="\t"):
            if row["declaration"].startswith("M "):
                index[row["owner"],row["declaration"][2:]]=row["platform"]
    results={}
    for key,platform,roots in (("forge","forge",["forge.jar","fmlloader.jar","fmlcore.jar","bus.jar","dist.jar"]),
                               ("neo","neoforge",["neo.jar","neo-bus.jar","neo-loader.jar","dist.jar"])):
        receipts=json.loads((o.junit_runs/(key+"-junit")/"result.json").read_bytes())
        originals=[o.sdk/r for r in roots]+([o.spi] if key=="forge" else [])
        junitClasses=o.junit_runs/(key+"-junit")/"classes"
        classNames=sorted({name.split("(",1)[0].rsplit(".",1)[0].split("$")[0] for name in receipts["cases"]["unity"]["tests"]})
        cases=o.out/platform;cases.mkdir();observations={}
        for impl,apis in (("official",originals),("unity",[o.engine])):
            dest=cases/impl;dest.mkdir()
            coverage=dest/"coverage.exec"
            args=["java","-javaagent:"+str(o.agent)+"=destfile=coverage.exec,append=false,includes=net/minecraftforge/*:net/neoforged/*",
                  "-cp",os.pathsep.join(map(str,[junitClasses,*apis,o.junit,o.assertj,o.cache/"versions/26.2/server-26.2.jar",
                                                 *sorted((o.cache/"libraries").rglob("*.jar")),o.annotations])),
                  "org.junit.platform.console.ConsoleLauncher","execute","--disable-banner","--details=summary"]
            # Test classes have simple Java names. Parameterized display names don't enter the selectors.
            for name in classNames:args+=["--select-class",name]
            with (dest/"tests.log").open("wb") as stdout:subprocess.run(args,stdout=stdout,stderr=subprocess.STDOUT,check=True,cwd=dest)
            info=subprocess.check_output(["java","-jar",o.cli,"execinfo",coverage],text=True,encoding="utf8",errors="replace")
            classes=set()
            for line in info.splitlines():
                name=line.rsplit(None,1)[-1] if line.strip() else ""
                if re.fullmatch(r"net/(?:minecraftforge|neoforged)/[\w$/]+",name) and "/unittest/" not in name and "/test/" not in name:
                    classes.add(name+".class")
            files=dest/"loaded.jar";included=set()
            with zipfile.ZipFile(files,"w") as out:
                for artifact in apis:
                    with zipfile.ZipFile(artifact) as sdk:
                        for name in (classes & set(sdk.namelist()))-included:
                            out.writestr(name,sdk.read(name));included.add(name)
            xml=dest/"coverage.xml"
            subprocess.run(["java","-jar",o.cli,"report",coverage,"--classfiles",files,"--xml",xml,"--quiet"],check=True)
            hits=set()
            for c in ElementTree.parse(xml).iter("class"):
                for m in c.findall("method"):
                    method=m.find("counter[@type='METHOD']")
                    sig=(c.get("name"),m.get("name")+m.get("desc"))
                    if method is not None and int(method.get("covered")) and index.get(sig)==platform:hits.add(sig)
            if not hits:raise AssertionError("No SDK method hits in "+platform+"/"+impl)
            observations[impl]=hits
        union=observations["unity"]|observations["official"]
        with (cases/"methods.tsv").open("w",encoding="utf8",newline="") as out:
            rows=csv.writer(out,delimiter="\t");rows.writerow(["owner","methodDescriptor","referenceExecuted","unityExecuted"])
            for owner,method in sorted(union):rows.writerow([owner,method,(owner,method) in observations["official"],(owner,method) in observations["unity"]])
        results[platform]={k:len(v) for k,v in observations.items()}
        results[platform]["inBoth"]=len(observations["unity"]&observations["official"])
    (o.out/"result.json").write_text(json.dumps({"engine":hashlib.sha256(o.engine.read_bytes()).hexdigest(),"selectedUpstreamSuites":results,
        "interpretation":"Direct public/protected SDK method bodies reached in separate JaCoCo runs. A hit is not a semantic assertion or complete behavior coverage."},indent=2),"utf8")
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for name in ("engine","sdk","spi","index","junit-runs","junit","assertj","cache","agent","cli","out","annotations"):
        p.add_argument("--"+name,type=lambda s:Path(s).resolve(),required=True)
    run(p.parse_args())

