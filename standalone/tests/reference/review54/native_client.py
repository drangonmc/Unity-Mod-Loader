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
    cp=os.pathsep.join(map(str,[o.sdk/n for n in ('neo.jar','neo-loader.jar','neo-bus.jar','dist.jar','forge.jar','fmlcore.jar','bus.jar')]+[engine,home/'versions/26.2/26.2.jar',*sorted((home/'libraries').rglob('*.jar'))]))
    subprocess.run(['javac','--release','25','-proc:none','-cp',cp,'-d',classes,HERE/'ClientLanguage.java',HERE/'ClientMod.java',HERE.parent/'extensions61/NativeExtensions.java',HERE.parent/'review61/CommerceApis.java',HERE.parent/'review60/Gameplay60.java',HERE.parent/'review55/CommonChecks.java',HERE.parent/'review55/PresentationChecks.java'],check=True)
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
                if 'U55 FONT FRAMES COMPLETE' in log:break
                if time.monotonic()>=deadline or w.process.poll() is not None:raise AssertionError([l for l in log.splitlines() if 'U54' in l][-20:])
                time.sleep(.25)
            for word in ('NULL BUS constructed','HUD REGISTER','HUD DRAW','DEBUG REGISTER','DEBUG READ','RELOAD REGISTER','RELOAD APPLY 1','RELOAD APPLY 2','CONDITIONAL DECODE','PARTICLE REGISTER','VANILLA GROUPS REJECTED','PARTICLE FACTORY','PARTICLE EXTRACT','LEVEL EXTRACT'):
                assert 'U54 '+word in log,word
            s.send('execute in minecraft:the_nether run tp EventWitness 0 90 0','Teleported')
            deadline=time.monotonic()+40
            while True:
                log=(o.out/'native-client.log').read_text('utf8',errors='replace')
                if 'U55 CLONE' in log:break
                if time.monotonic()>=deadline:raise AssertionError("No clone event")
                time.sleep(.25)
            client55=[l.split('U55 ',1)[1] for l in log.splitlines() if 'U55 ' in l]
            for tag in ('FONT FORGE ITEM_COUNT','FONT FORGE TOOLTIP','FONT NEO ITEM_COUNT','FONT NEO TOOLTIP','CLIENT STARTED','CLONE','MOVEMENT INPUT','SHADER AND SKULL','SELECT MODEL','BLOCK MODEL EVENT','CREATIVE PARAMETERS'):
                assert tag in client55,tag
            events=[l.split('U54 ',1)[1] for l in log.splitlines() if 'U54 ' in l]
        finally:w.close()
    finally:s.close()
    server55=[l.split('U55 ',1)[1] for l in (o.out/'native.log').read_text('utf8',errors='replace').splitlines() if 'U55 ' in l]
    assert 'COMMON deferred holder add=1 bake=1 maxHealth=29 featherLimit=23' in server55 and 'DATAGEN generated sound definition with world resource context' in server55,server55
    assert 'HOOKS original offhand stack and grief override; ingredient intersection tested' in server55,server55
    server60=[l.split('U60 ',1)[1] for l in (o.out/'native.log').read_text('utf8',errors='replace').splitlines() if 'U60 ' in l]
    assert any(l.startswith('GAME filtered=') for l in server60) and any(l.startswith('TAGS nonempty') for l in server60) and server60.count('BAKE lookup and tags readable')==1,server60
    assert 'ATLAS READY' in client55,client55
    server61=[l.split('U61 ',1)[1] for l in (o.out/'native.log').read_text('utf8',errors='replace').splitlines() if '[STDOUT]: U61 ' in l]
    assert all(any(line.startswith(tag) for line in server61) for tag in ('ABI original','MOB pitcher','STORAGE dual','PLAY roundtrip','EXTENSIONS selected drop veto')),server61
    (o.out/'result.json').write_text(json.dumps(dict(engine=acceptance.digest(engine),gpu=status['gpu'],installed=[p.name for p in (client/'mods').iterdir()],events=events,client55=client55,server55=server55,server60=server60,server61=server61),indent=2),'utf8')
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('out','dist','cache','sdk','eula'):p.add_argument('--'+k,type=lambda x:Path(x).resolve(),required=True)
    execute(p.parse_args())
