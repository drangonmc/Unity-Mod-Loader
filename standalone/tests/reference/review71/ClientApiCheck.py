"""Offline Brigadier, render exception priority and model checks against the delivered client adapter."""
import argparse, hashlib, json, os, subprocess, zipfile
from pathlib import Path

HERE=Path(__file__).resolve().parent
ADAPTER=HERE.parents[2]/"adapters/client14"
def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()

def run(engine,cache,out):
    out.mkdir(parents=True,exist_ok=True)
    os.environ.update(TEMP=str(out),TMP=str(out),JAVA_TOOL_OPTIONS="-Djava.io.tmpdir="+str(out)+" -XX:-UsePerfData")
    home=cache/"client-home"
    client=home/"versions/26.2/26.2.jar"
    matches={}
    with zipfile.ZipFile(engine) as jar:
        for key in ("net/neoforged/neoforge/client/ClientCommandHandler","net/minecraftforge/client/ClientCommandHandler",
                    "mc/unity/client/CommandNodes","net/neoforged/neoforge/client/ClientHooks"):
            source=ADAPTER/"src"/(key+".java")
            content=jar.read("META-INF/unity-sources/"+key+".java")
            if content!=source.read_bytes() or b"LineNumberTable" not in jar.read(key+".class"):
                raise AssertionError(key)
            matches[key]=digest(source)
    cp=os.pathsep.join(map(str,[out,engine,client,*sorted(
        f for f in (home/"libraries").rglob("*.jar") if "unity" not in f.relative_to(home).parts)]))
    subprocess.run(["javac","--release","25","-proc:none","-encoding","UTF-8","-d",out,"-cp",cp,HERE/"ClientApiCheck.java"],cwd=out,check=True)
    result=subprocess.run(["java","-cp",cp,"mc.unity.bootstrap.ClientApiCheck",engine,client],cwd=out,capture_output=True)
    (out/"client-api.log").write_bytes(result.stdout+result.stderr)
    if result.returncode:
        raise RuntimeError(result.stderr.decode("utf8","replace")[-1500:])
    checks=[line for line in result.stdout.decode("utf8").splitlines() if line.startswith("PASS ")]
    assert len(checks)==4,checks
    report={"engine":digest(engine),"client":digest(client),"checks":checks,"sourceAndLineTables":matches,
            "isolation":"Brigadier is real; only getSource in an isolated class copy returns null in place of the live player."}
    (out/"result.json").write_text(json.dumps(report,indent=2)+"\n","utf8")
    print(*checks,sep="\n")

if __name__=="__main__":
    parser=argparse.ArgumentParser()
    for key in ("engine","cache","out"):
        parser.add_argument("--"+key,type=lambda path:Path(path).resolve(),required=True)
    run(**vars(parser.parse_args()))
