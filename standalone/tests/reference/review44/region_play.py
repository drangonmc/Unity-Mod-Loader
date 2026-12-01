"""Place the original PASS-returning Tiny Pipes item in saved Residence and Dominion claims."""
import argparse, contextlib, json, os, re, shutil, socket, sys
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path[:0]=[str(HERE.parents[1]), str(HERE.parent)]
import acceptance, content, beta25
from gameplay import eventually
from dual import exited

def check(o):
    src=o.source/'instance'; root=o.out/'instance'; root.mkdir(parents=True)
    for name in ('server',*beta25.NAMES):
        game=root/name; game.mkdir()
        for part in ('mods','config','defaultconfigs','plugins','libraries','world','unity-mods'):
            if not (src/name/part).is_dir():continue
            if name=='server' and part=='plugins' and o.fawe:
                ignore=lambda directory,files: [f for f in files if Path(directory)==src/name/part and f.endswith('.jar') and 'worldedit-bukkit' in f]
                shutil.copytree(src/name/part,game/part,ignore=ignore)
                shutil.copy2(o.fawe,game/part)
            else:shutil.copytree(src/name/part,game/part)
        for part in ('server.properties','eula.txt','options.txt','ops.json','permissions.yml'):
            if (src/name/part).is_file(): shutil.copy2(src/name/part,game/part)
    with socket.socket() as sock: sock.bind(('127.0.0.1',0));port=sock.getsockname()[1]
    prop=root/'server/server.properties'; text=prop.read_text('utf8');assert 'server-ip=127.0.0.1' in text
    prop.write_text(re.sub(r'(?m)^server-port=\d+$','server-port='+str(port),text),'utf8')
    bundle=o.cache/'mojang-server-26.2.jar'
    acceptance.EVIDENCE=content.EVIDENCE=o.out
    os.environ['PAPER_DEFAULT_CENTRAL_REPOSITORY']='https://repo.maven.apache.org/maven2/'
    cmd=['java','-Xmx2g','-XX:ActiveProcessorCount=4','-Dstdout.encoding=UTF-8','-Dstderr.encoding=UTF-8','-Dmc.unity.contentQA=true','-Dmc.unity.machineQA=true','-jar',str(o.engine),'--server-jar',str(bundle),'--runtime-dir',str(o.cache),'nogui']
    s=acceptance.Server(root/'server','region',o.engine,bundle,o.cache,cmd);rows=[]
    try:
        s.expect('Standalone ready',240)
        with contextlib.ExitStack() as stack:
            clients=[]
            for name in beta25.NAMES:
                w=content.Window(o.cache/'client-home',root/name,'region'+name,port,o.engine,name);stack.callback(exited,w)
                status=w.act('status',timeout=180); assert status['remote'] and not status['visible'];clients.append(w)
            s.send('unity44 verify','U44 REGION VERIFIED',45)
            for n in beta25.NAMES: s.send('deop '+n);s.send('gamemode survival '+n)
            for x in (328,376,412):
                target=x+{328:4,376:6,412:0}[x]
                for player,w in zip(beta25.NAMES,clients):
                    allowed=x==412 or x==328 and player=='VolumeA' or x==376 and player=='VolumeB'
                    s.send(f'fill {target-1} 83 93 {target+4} 87 98 air');s.send(f'fill {target-1} 83 93 {target+4} 83 98 stone')
                    s.send(f'tp {player} {target+2.5} 84 94.6 0 0','Teleported')
                    eventually(lambda:w.act('qaPlayer'),lambda v:abs(v['x']-target-2.5)<.15 and abs(v['z']-94.6)<.15)
                    s.send(f'item replace entity {player} hotbar.0 with tinypipes:full_item_pipe 3','Replaced')
                    eventually(lambda:w.act('qaPlayer'),lambda v:v['bag'].get('0')=='tinypipes:full_item_pipe*3@0')
                    w.act('qaRight',x=target,y=83,z=96,top=True,slot=0)
                    expected='tinypipes:pipe_block' if allowed else 'minecraft:air';count=2 if allowed else 3
                    content.observed(s,f'block {target} 84 96 {expected}','U44_REAL_BLOCK',12)
                    content.observed(s,f'data entity {player} Inventory[{{Slot:0b,id:"tinypipes:full_item_pipe",count:{count}}}]','U44_REAL_HAND',12)
                    for peer in clients:
                        # Move the observer into tracking range before comparing its world view.
                        other=beta25.NAMES[clients.index(peer)]
                        if peer is not w:
                            s.send(f'tp {other} {target+3.5} 84 97.5','Teleported')
                            eventually(lambda:peer.act('qaPlayer'),lambda v:abs(v['x']-target-3.5)<.75 and abs(v['z']-97.5)<.75)
                        eventually(lambda:peer.act('qaBlock',x=target,y=84,z=96),lambda val:val['id']==expected,12)
                    rows.append(dict(x=x,placedX=target,player=player,allowed=allowed,block=expected,hand=count))
    finally: s.close()
    log=(o.out/'region.log').read_text('utf8',errors='replace')
    assert not re.search(r'failed handling |UnsupportedCall:|U44 region check failed|NoSuchMethodException: org.bukkit.craftbukkit',log)
    (o.out/'result.json').write_text(json.dumps(dict(engine=acceptance.digest(o.engine),cases=rows),indent=2),'utf8')

if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('source','out','engine','cache'):p.add_argument('--'+k,required=True,type=lambda s:Path(s).resolve())
    p.add_argument('--fawe',type=lambda s:Path(s).resolve())
    check(p.parse_args())
