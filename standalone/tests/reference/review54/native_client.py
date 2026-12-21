"""One real client, one provider-owned native event bus and a sibling without a bus."""
import argparse, json, os, pathlib, shutil, socket, subprocess, sys, time, zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path.insert(0,str(HERE.parents[1]))
import acceptance,content

def execute(o):
    o.out.mkdir()
    classes=o.out/'classes';classes.mkdir()
    engine,=o.dist.glob('unity-loader-*.jar')
    home=o.cache/'client-home';bundle=o.cache/'mojang-server-26.2.jar'
    cp=os.pathsep.join(map(str,[o.sdk/n for n in ('neo.jar','neo-loader.jar','neo-bus.jar','dist.jar')]+[engine,home/'versions/26.2/26.2.jar',*sorted((home/'libraries').rglob('*.jar'))]))
    subprocess.run(['javac','--release','25','-proc:none','-cp',cp,'-d',classes,HERE/'ClientLanguage.java',HERE/'ClientMod.java'],check=True)
    server=o.out/'server';client=o.out/'client'
    for instance in (server,client):
        mods=instance/'mods';mods.mkdir(parents=True)
        with zipfile.ZipFile(mods/'provider.jar','w') as z:
            z.writestr('META-INF/services/net.neoforged.neoforgespi.language.IModLanguageLoader','qa.language54.ClientLanguage\n')
            for c in (classes/'qa/language54').glob('*.class'):z.write(c,c.relative_to(classes).as_posix())
        with zipfile.ZipFile(mods/'target.jar','w') as z:
            z.writestr('META-INF/neoforge.mods.toml','modLoader="client-events-witness"\nloaderVersion="[1,2)"\nlicense="MIT"\n[[mods]]\nmodId="nativeevents"\nversion="1"\n[[mods]]\nmodId="dataonly"\nversion="1"\n')
            for c in (classes/'qa/target54').glob('*.class'):z.write(c,c.relative_to(classes).as_posix())
    (client/'options.txt').write_text('onboardAccessibility:false\ntutorialStep:none\njoinedFirstServer:true\nguiScale:2\nlang:en_us\n','utf8')
    (client/'unity-mods').mkdir();shutil.copy2(o.dist/'unity-client-witness.jar',client/'unity-mods')
    shutil.copy2(o.eula,server/'eula.txt')
    with socket.socket() as sock:sock.bind(('127.0.0.1',0));port=sock.getsockname()[1]
    (server/'server.properties').write_text(f'server-ip=127.0.0.1\nserver-port={port}\nonline-mode=false\nenforce-secure-profile=false\nview-distance=2\nsimulation-distance=2\nlevel-type=minecraft:flat\ngenerate-structures=false\n')
    content.EVIDENCE=acceptance.EVIDENCE=o.out
    s=acceptance.Server(server,'native',engine,bundle,o.cache,['java','-XX:ActiveProcessorCount=3','-Xmx1500m','-Dstdout.encoding=UTF-8','-jar',str(engine),'--server-jar',str(bundle),'--runtime-dir',str(o.cache),'nogui'])
    try:
        s.expect('Standalone ready',180)
        w=content.Window(home,client,'native',port,engine,'EventWitness')
        try:
            status=w.act('status',timeout=200);assert status['remote'] and not status['visible'] and status['gpu']
            deadline=time.monotonic()+45
            while True:
                log=(o.out/'native-client.log').read_text('utf8',errors='replace')
                if 'U54 RELOAD COMPLETE' in log:break
                if time.monotonic()>=deadline or w.process.poll() is not None:raise AssertionError([l for l in log.splitlines() if 'U54' in l][-20:])
                time.sleep(.25)
            for word in ('NULL BUS constructed','HUD REGISTER','HUD DRAW','DEBUG REGISTER','DEBUG READ','RELOAD REGISTER','RELOAD APPLY 1','RELOAD APPLY 2','CONDITIONAL DECODE','PARTICLE REGISTER','PARTICLE FACTORY','PARTICLE EXTRACT','LEVEL EXTRACT'):
                assert 'U54 '+word in log,word
            events=[l.split('U54 ',1)[1] for l in log.splitlines() if 'U54 ' in l]
        finally:w.close()
    finally:s.close()
    (o.out/'result.json').write_text(json.dumps(dict(engine=acceptance.digest(engine),gpu=status['gpu'],installed=[p.name for p in (client/'mods').iterdir()],events=events),indent=2),'utf8')
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('out','dist','cache','sdk','eula'):p.add_argument('--'+k,type=lambda x:Path(x).resolve(),required=True)
    execute(p.parse_args())
