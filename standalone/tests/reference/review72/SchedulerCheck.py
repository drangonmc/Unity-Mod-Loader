"""Exercise the scheduler from the exact Bukkit JAR shipped in the runtime."""
import hashlib,json,os,subprocess,tempfile
from pathlib import Path

def run(runtime,cache,work):
    host=runtime/"libraries/bukkit/unity-bukkit.jar"
    source=Path(__file__).with_name("Scheduler71.java")
    with tempfile.TemporaryDirectory(dir=work) as temp:
        cp=os.pathsep.join(map(str,[temp,next(runtime.glob("unity-loader-*.jar")),
            *sorted((runtime/"libraries/bukkit").glob("*.jar")),cache/"versions/26.2/server-26.2.jar",
            *sorted((cache/"libraries").rglob("*.jar"))]))
        subprocess.run(["javac","-proc:none","-d",temp,"-cp",cp,source],cwd=temp,check=True)
        r=subprocess.run(["java","-cp",cp,"mc.unity.plugins.Scheduler71"],cwd=temp,capture_output=True,timeout=45)
        if r.returncode or not r.stdout.startswith(b"PASS"):raise ValueError((r.stdout,r.stderr))
        return dict(pluginHost=hashlib.sha256(host.read_bytes()).hexdigest(),source=hashlib.sha256(source.read_bytes()).hexdigest(),
                    checks=r.stdout.decode().strip())
