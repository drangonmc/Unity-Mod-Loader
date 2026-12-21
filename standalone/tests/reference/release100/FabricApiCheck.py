"""Exercise the exact 1.0.0 build and verify disputed contracts against its bundled 26.2 modules."""
import argparse, hashlib, json, os, subprocess, zipfile
from pathlib import Path

HERE=Path(__file__).resolve().parent
ROOT=HERE.parents[3]

def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()

def check(o):
    dest=o.out
    dest.mkdir(parents=True,exist_ok=True)
    classes=dest/"classes"
    classes.mkdir(exist_ok=True)
    os.environ.update(TEMP=str(dest),TMP=str(dest),JAVA_TOOL_OPTIONS="-XX:-UsePerfData -Djava.io.tmpdir="+str(dest))
    bukkit=dest/"unity-bukkit.jar"
    with zipfile.ZipFile(o.engine) as jar:
        bukkit.write_bytes(jar.read("META-INF/unity/bukkit/unity-bukkit.jar"))
        for suffix in ("ClientPlayNetworking","ServerPlayNetworking"):
            entry,=[f for f in jar.namelist() if f.endswith("/"+suffix+".class") and f.startswith("net/fabricmc/")]
            assert all(m in jar.read(entry) for m in [b"registerReceiver",b"unregisterReceiver",b"getReceived"]),entry
    cp=os.pathsep.join(str(p) for p in [classes,*o.overlay,bukkit,o.engine,o.cache/"versions/26.2/server-26.2.jar",
        *sorted((ROOT/"standalone/vendor/bukkit").glob("*.jar")),*sorted((o.cache/"libraries").rglob("*.jar"))])
    cases={"mc.unity.plugins.FabricHostChecks":"HOST_CHECKS 10","mc.unity.core.FabricNetworkChecks":"NETWORK_CHECKS 27",
           "mc.unity.adapter.forge.FabricFluidChecks":"FLUID_CHECKS 15"}
    subprocess.run(["javac","--release","25","-proc:none","-encoding","UTF-8","-d",classes,"-cp",cp,
                    *[HERE/(cls.split(".")[-1]+".java") for cls in cases]],cwd=dest,check=True)
    for cls,expected in cases.items():
        p=subprocess.run(["java","-cp",cp,cls,dest],cwd=dest,capture_output=True,timeout=120)
        (dest/(cls.split(".")[-1]+".log")).write_bytes(p.stdout+p.stderr)
        if p.returncode or expected not in p.stdout.decode("utf8","replace"):
            raise RuntimeError((cls,p.returncode,(p.stdout+p.stderr).decode("utf8","replace")[:950]))
    official=ROOT/"standalone/vendor/fabric-api-0.161.0+26.2.jar"
    assert digest(official)=="e5b858ceb13290c274e31cb888ff5a1a40cb91067e7ffab0b5b775aec51e216a"
    checks={}
    for module,cls,pattern in [
        ("fabric-data-attachment-api-v1","net.fabricmc.fabric.api.attachment.v1.AttachmentTarget","modifyAttached"),
        ("fabric-networking-api-v1","net.fabricmc.fabric.api.networking.v1.PlayerLookup","around"),
        ("fabric-networking-api-v1","net.fabricmc.fabric.impl.networking.PayloadTypeRegistryImpl","containsKey"),
        ("fabric-events-interaction-v0","net.fabricmc.fabric.mixin.event.interaction.client.MultiPlayerGameModeMixin","AttackEntityCallback")]:
        with zipfile.ZipFile(official) as bundle:
            entry,=[p for p in bundle.namelist() if Path(p).name.startswith(module+"-") and p.endswith(".jar")]
            source=dest/Path(entry).name
            source.write_bytes(bundle.read(entry))
        raw=subprocess.check_output(["javap","-p","-c","-classpath",source,cls],cwd=dest).decode("utf8","replace")
        snippet=raw[raw.index(pattern):].split("return\n")[0]
        if pattern=="modifyAttached":
            assert "setAttached:" in snippet and "areturn" in snippet
        elif pattern=="containsKey":
            assert "java/lang/IllegalArgumentException" in snippet and "athrow" in snippet
        elif pattern=="around":
            assert all(value in raw for value in ["Vec3i.getX","Vec3i.getY","Vec3i.getZ","distanceToSqr:(DDD)D","Collectors.toList","dmul"])
            assert "Vec3.atCenterOf" not in raw
        else:
            assert "InteractionResult.SUCCESS:" in snippet and "if_acmpne" in snippet
        (dest/(pattern+".txt")).write_text(raw,"utf8")
        checks[cls]=digest(source)
    summary=dict(engine=digest(o.engine),overlay=bool(o.overlay),bukkit=digest(bukkit),checks=cases,upstream=checks)
    (dest/"result.json").write_text(json.dumps(summary,indent=2)+"\n","utf8")
    print("PASS",*cases.values(),"official contracts",len(checks))
if __name__=="__main__":
    parser=argparse.ArgumentParser()
    for name in ["engine","cache","out"]:parser.add_argument("--"+name,required=True,type=lambda x:Path(x).resolve())
    parser.add_argument("--overlay",action="append",default=[],type=Path)
    check(parser.parse_args())
