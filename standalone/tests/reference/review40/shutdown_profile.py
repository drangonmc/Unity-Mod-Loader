"""Sample only the current test server, and only while a flush/stop takes several seconds."""
import json,re,struct,subprocess,threading,time
from pathlib import Path
import acceptance

class ProfiledServer(acceptance.Server):
    def __init__(self,*args,**kwargs):
        self.world=Path(args[0])/"world/dimensions/minecraft/overworld/region";self.regions=[];self.pendingStop=None
        self.samples=[];self.workers=[];self.completed=threading.Event()
        super().__init__(*args,**kwargs)
    def headers(self):
        state={};failures=[]
        for path in self.world.glob("*.mca"):
            try:
                with path.open("rb") as stream:data=stream.read(8192)
                if len(data)!=8192:continue
                values=struct.unpack(">2048I",data)
                for i in range(1024):
                    if values[i]:state[path.name+"#"+str(i)]=(values[i],values[i+1024])
            except OSError as exc:failures.append(str(exc))
        return state,failures
    def recorded(self,operation,before):
        after,errors=self.headers();old,earlier=before
        self.regions.append(dict(operation=operation,before=len(old),after=len(after),added=len(after.keys()-old.keys()),removed=len(old.keys()-after.keys()),
                                 changedExisting=sum(old[k]!=after[k] for k in after.keys() & old.keys()),errors=earlier+errors))
    def sample(self,operation,done):
        start=time.monotonic()
        for target in (5,20,40):
            if done.wait(max(0,target-(time.monotonic()-start))) or self.process.poll() is not None:return
            try:
                result=subprocess.run(["jcmd",str(self.process.pid),"Thread.print"],stdout=subprocess.PIPE,stderr=subprocess.STDOUT,timeout=9)
            except (OSError,subprocess.TimeoutExpired):
                continue
            dump=result.stdout.decode("utf8","replace")
            server=re.search(r'(?ms)^"Server thread"[^\n]*\n(.*?)(?=^"|\Z)',dump)
            stack=[line.strip() for line in server[1].splitlines() if line.strip().startswith("at ")][:18] if server else []
            threads=[line.split('"')[1] for line in dump.splitlines() if line.startswith('"') and " #" in line and " daemon " not in line]
            workers={}
            for group in re.finditer(r'(?ms)^"([^"]+)"[^\n]*\n(.*?)(?=^"|\Z)',dump):
                trace=[line.strip() for line in group[2].splitlines() if line.strip().startswith("at ")][:12]
                if group[1]!="Server thread" and any(any(k in line for k in ("RegionFile","FileDispatcher","ChunkSerializer","SerializableChunkData","WindowsFileStore")) for line in trace):
                    workers[group[1]]=trace
                    if len(workers)==8:break
            if result.returncode==0:self.samples.append(dict(operation=operation,seconds=round(time.monotonic()-start,2),serverStack=stack,activeIO=workers,nonDaemon=threads))
    def send(self,command,pattern=None,timeout=60):
        if command not in ("save-all flush","stop"):return super().send(command,pattern,timeout)
        before=self.headers()
        if command=="stop":self.pendingStop=before
        done=self.completed if command=="stop" else threading.Event()
        thread=threading.Thread(target=self.sample,args=(command,done),daemon=True);self.workers.append(thread);thread.start()
        try:return super().send(command,pattern,timeout)
        finally:
            if command!="stop":
                done.set()
                self.recorded(command,before)
    def close(self):
        try:super().close()
        finally:
            self.completed.set()
            for worker in self.workers:worker.join(10)
            if self.pendingStop is not None:self.recorded("stop",self.pendingStop)
            Path(self.log.name).with_suffix(".regions.json").write_text(json.dumps(self.regions,indent=2),"utf8")
            Path(self.log.name).with_suffix(".profile.json").write_text(json.dumps(self.samples,indent=2),"utf8")
