"""Compile service fixtures against pinned FML, then discover through the real game class loader."""
from pathlib import Path
import argparse,subprocess,hashlib,os,json,zipfile
HERE=Path(__file__).resolve().parent
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def run(engine,sdk,cache,out):
    out.mkdir(parents=True,exist_ok=True)
    target=out/"classes";target.mkdir()
    source=out/"Value.java"
    source.write_text("package qa.fixture; public class Value { public static int value(){return 13;} }\n","utf8")
    jvm=cache/"versions/26.2/server-26.2.jar"
    jars=[jvm,*sorted((cache/"libraries").rglob("*.jar"))]
    spi=sdk/"neo-loader.jar"
    assert sha(spi)=="73a5cc860b452e80cf0a9789f32ae08a43be180221819b7d339b84391e1e5a97"
    asm=sorted((HERE.parents[2]/"lib").glob("asm-*.jar"))
    subprocess.run(["javac","--release","25","-encoding","UTF-8","-proc:none","-g","-cp",
        os.pathsep.join(map(str,[spi,*asm,*jars,HERE.parents[2]/"vendor/bukkit/annotations-26.1.0.jar"])),
        "-d",target,source,HERE/"ProcessorProbe.java"],cwd=out,check=True)
    cp=os.pathsep.join(map(str,[out,engine,*jars]))
    subprocess.run(["javac","--release","25","-encoding","UTF-8","-proc:none","-cp",cp,
        "-d",out,HERE/"ProcessorHarness.java"],cwd=out,check=True)
    checks={}
    for case in ("active","disabled","duplicate","cycle"):
        folder=out/case;mods=folder/"mods";mods.mkdir(parents=True)
        jar=mods/"probe.jar"
        with zipfile.ZipFile(jar,"w")as archive:
            for file in target.rglob("*.class"):archive.write(file,file.relative_to(target).as_posix())
            if case=="disabled":
                archive.writestr("fabric.mod.json",json.dumps({"schemaVersion":1,"id":"probe","version":"1"}))
            else:
                archive.writestr("META-INF/neoforge.mods.toml",'modLoader="javafml"\nloaderVersion="[4,)"\nlicense="MIT"\n[[mods]]\nmodId="probe"\nversion="1"\n')
            api="META-INF/services/net.neoforged.neoforgespi.transformation.ClassProcessor"
            impl="qa.fixture.ProcessorProbe"
            secondary={"duplicate":impl+"$Second","cycle":impl+"$Cycle"}.get(case,"")
            archive.writestr(api,impl+"\n"+secondary+"\n")
            archive.writestr(api+"Provider",impl+"$Provider\n")
        proc=subprocess.run(["java","-Xverify:all","-cp",cp,"mc.unity.bootstrap.ProcessorHarness",engine,cache,folder,case],
            stdout=subprocess.PIPE,stderr=subprocess.STDOUT,cwd=folder,timeout=100)
        text=proc.stdout.decode("utf8",errors="replace")
        (out/(case+".log")).write_text(text,"utf8")
        if proc.returncode:raise RuntimeError(text[-1100:])
        lines=[l for l in text.splitlines() if l.startswith("PASS processor ")]
        assert len(lines)==1,lines
        checks[case]=lines[0]
    report={"engine":sha(engine),"officialCompile":sha(spi),"fixture":sha(HERE/"ProcessorProbe.java"),"cases":checks}
    (out/"result.json").write_text(json.dumps(report,indent=2),"utf8")
    print(checks)

if __name__=="__main__":
    parser=argparse.ArgumentParser()
    for key in ["engine","cache","sdk","out"]:parser.add_argument("--"+key,type=lambda p:Path(p).resolve(),required=True)
    run(**vars(parser.parse_args()))
