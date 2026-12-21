"""Independent offline launch tests. Each directory gets exactly one unchanged corpus file."""
from pathlib import Path
import subprocess,os,json,hashlib,shutil,sys,time,queue,threading,re
def digest(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def attempt(engine,cache,eula,file,work):
    dest=work/file.stem
    (dest/"mods").mkdir(parents=True)
    shutil.copyfile(eula,dest/"eula.txt")
    copy=dest/"mods"/file.name
    shutil.copyfile(file,copy)
    assert digest(file)==digest(copy)
    (dest/"server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nenforce-secure-profile=false\nview-distance=2\nsimulation-distance=3\ngenerate-structures=false\n",encoding="ascii")
    args=["java","-XX:ActiveProcessorCount=3","-Xmx1550m","-Dstdout.encoding=UTF-8","-Dstderr.encoding=UTF-8","-jar",engine,
        "--runtime-dir",cache,"--server-jar",cache/"mojang-server-26.2.jar","nogui"]
    p=subprocess.Popen(args,cwd=dest,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,stdin=subprocess.PIPE,
                       creationflags=getattr(subprocess,"CREATE_NO_WINDOW",0))
    path=work/(file.stem+".log")
    received=queue.Queue()
    def read():
        with path.open("wb") as stream:
            for line in p.stdout:
                stream.write(line);stream.flush()
                received.put(line.decode("utf8","replace"))
        received.put(None)
    t=threading.Thread(target=read,daemon=True);t.start()
    ready=False;flushed=False
    try:
        end=time.monotonic()+220
        while time.monotonic()<end:
            try:line=received.get(timeout=1)
            except queue.Empty:continue
            if line is None:break
            if "Standalone ready" in line and not ready:
                ready=True
                p.stdin.write(b"save-all flush\n");p.stdin.flush()
            if "Saved the game" in line:flushed=True;break
    finally:
        if p.poll() is None:
            try:p.stdin.write(b"stop\n");p.stdin.flush()
            except OSError:pass
            try:p.wait(timeout=100)
            except subprocess.TimeoutExpired:p.terminate();p.wait(timeout=20)
        t.join(5)
    text=path.read_text("utf8",errors="replace")
    error=[l[:400] for l in text.splitlines() if ("Caused by:" in l or "Exception in thread" in l or "Unsupported platform" in l or "unexpected exception" in l)]
    observed=[l[:290] for l in text.splitlines() if "[Unity]" in l and (" mod" in l.lower() or "selected" in l.lower()) and file.name.split("-")[1].split("_")[0].lower() in l.lower()]
    receipt=dict(file=file.name,sha256=digest(file),loaded=observed[:4],ready=ready,flushed=flushed,
                 stopped="Standalone stopped" in text,exit=p.returncode,diagnostic=error[-4:])
    print(file.name,ready,flushed,p.returncode,flush=True)
    return receipt

def run(engine,cache,eula,corpus,work):
    work.mkdir(parents=True,exist_ok=True)
    data=dict(engine=digest(engine),runs=[])
    for platform,pattern in (("forge","035-*.jar"),("neoforge","038-*.jar"),("fabric","034-*.jar"),("neoforge","006-*.jar")):
        f,=(corpus/platform).glob(pattern)
        data["runs"].append(attempt(engine,cache,eula,f,work))
        (work/"result.json").write_text(json.dumps(data,indent=2),"utf8")
if __name__=="__main__":run(*(Path(s).resolve() for s in sys.argv[1:]))