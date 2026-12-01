"""Self-hosted Windows CI entry point. Uses an existing licensed 26.2 runtime and local test EULA."""
import argparse, json, os, subprocess, sys, zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
ROOT=HERE.parents[3]
def fixture(cache,sdk,engine,work):
    classes=work/'classes';classes.mkdir(parents=True)
    cp=[sdk/'neo.jar',sdk/'neo-loader.jar',sdk/'neo-bus.jar',sdk/'dist.jar',engine,cache/'versions/26.2/server-26.2.jar',*sorted((cache/'libraries').rglob('*.jar'))]
    subprocess.run(['javac','--release','25','-proc:none','-cp',os.pathsep.join(map(str,cp)),'-d',classes,HERE/'VanillaListener.java',HERE/'RecipeWire.java'],check=True)
    dest=work/'unity46server.jar'
    with zipfile.ZipFile(dest,'w') as z:
        z.writestr('META-INF/neoforge.mods.toml','modLoader="javafml"\nloaderVersion="[4,)"\nlicense="MIT"\n[[mods]]\nmodId="unity46server"\nversion="1"\n[[mixins]]\nconfig="qa46-wire.json"\n')
        z.writestr('qa46-wire.json',json.dumps(dict(required=True,package="qa.unity46.wire",compatibilityLevel="JAVA_25",mixins=["RecipeWire"],injectors={"defaultRequire":1})))
        for p in classes.rglob('*.class'):z.write(p,p.relative_to(classes).as_posix())
    return dest
def run(o):
    work=o.out;work.mkdir(parents=True);dist=work/'dist'
    subprocess.run(['java','-Dmc.unity.buildOutput='+str(dist),ROOT/'standalone/Build.java',ROOT,o.cache/'mojang-server-26.2.jar'],cwd=ROOT,check=True)
    engine,=dist.glob("unity-loader-*-Beta.jar")
    servermod=fixture(o.cache,o.sdk,engine,work/'probe')
    subprocess.run([sys.executable,'-X','utf8',HERE/'vanilla.py','--engine',engine,'--home',o.cache/'client-home','--cache',o.cache,'--eula',o.eula,'--plugin',o.plugin,'--servermod',servermod,'--out',work/'vanilla'],check=True)
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('out','cache','sdk','eula','plugin'):p.add_argument('--'+k,type=lambda v:Path(v).resolve(),required=True)
    run(p.parse_args())

