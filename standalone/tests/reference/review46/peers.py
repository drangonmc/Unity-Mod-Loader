"""Measure recipe-content packet recipients with vanilla and Unity clients in one world."""
import argparse,contextlib,json,os,re,shutil,socket,sys,time,uuid
from pathlib import Path
import vanilla
sys.path.insert(0,str(Path(__file__).resolve().parents[2]))
import acceptance,content
from dual import exited

def run(o):
    d=o.out;d.mkdir();game=d/'server';game.mkdir()
    shutil.copy2(o.eula,game/'eula.txt');assert 'eula=true' in (game/'eula.txt').read_text().lower()
    (game/'mods').mkdir();shutil.copy2(o.fixture,game/'mods')
    with socket.socket() as sock:sock.bind(('127.0.0.1',0));port=sock.getsockname()[1]
    (game/'server.properties').write_text(f'server-ip=127.0.0.1\nserver-port={port}\nonline-mode=false\nenforce-secure-profile=false\nlevel-type=minecraft:flat\ngenerate-structures=false\nview-distance=3\nsimulation-distance=3\n')
    acceptance.EVIDENCE=content.EVIDENCE=d;bundle=o.cache/'mojang-server-26.2.jar';home=o.cache/'client-home'
    desc,paths=vanilla.profile(home);u=d/'unity';u.mkdir();(u/'unity-mods').mkdir();shutil.copy2(o.engine.with_name('unity-client-witness.jar'),u/'unity-mods')
    (u/'options.txt').write_text('onboardAccessibility:false\nskipMultiplayerWarning:true\npauseOnLostFocus:false\n')
    logs=[]
    s=acceptance.Server(game,'server',o.engine,bundle,o.cache,['java','-Xmx1500m','-XX:ActiveProcessorCount=3','-Dstdout.encoding=UTF-8','-Dstderr.encoding=UTF-8','-jar',str(o.engine),'--server-jar',str(bundle),'--runtime-dir',str(o.cache),'nogui'])
    try:
        s.expect('Standalone ready',150)
        with vanilla.client(home,d/'stock',port,'Vanilla46',desc,paths) as dead,contextlib.ExitStack() as clean:
            s.expect('U46 RECIPE join requested=false',100)
            w=content.Window(home,u,'unity',port,o.engine,'Unity46');clean.callback(exited,w)
            state=w.act('status',timeout=200);assert state['remote'] and not state['visible']
            for request,expected in [(None,0),(True,1),(False,1)]:
                if request is not None:
                    flag=str(request).lower()
                    s.send('unity46wire '+flag,'U46 REQUEST '+flag)
                    s.send('reload','Reloading!',30);s.expect('U46 RECIPE reload requested='+flag,75)
                label='PAIR_'+uuid.uuid4().hex[:16];s.send('say '+label)
                for _ in range(250):
                    texts=[p.read_text('utf8',errors='replace') if p.exists() else '' for p in (d/'stock/logs/latest.log',d/'unity-client.log')]
                    if all(label in t for t in texts) and texts[1].count('play CLIENTBOUND neoforge:recipe_content')==expected:break
                    if dead() or w.process.poll() is not None:raise RuntimeError("Peer disconnected before the barrier")
                    time.sleep(.1)
                else:raise AssertionError('Two-client recipe or chat barrier failed')
                line=s.send('unity46wire',r'U46 WIRE stock=\d+ unity=\d+')
                assert f'U46 WIRE stock=0 unity={expected}' in line,line
                logs.append(dict(request=request,stock=0,unity=expected))
            s.send('kick Vanilla46 complete','Kicked|lost connection')
    finally:s.close()
    print(logs)
    (d/'result.json').write_text(json.dumps(dict(engine=acceptance.digest(o.engine),officialClientSHA1=vanilla.digest(paths[-1],'sha1'),samples=logs),indent=2),'utf8')
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for key in ('engine','fixture','cache','out','eula'):p.add_argument('--'+key,type=lambda v:Path(v).resolve(),required=True)
    run(p.parse_args())

