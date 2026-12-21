"""Recreate the original hashed 98/106/106 input set on a new world; no mod transformations in this fixture."""
import argparse,contextlib,hashlib,json,shutil,socket,sys,time
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path[:0]=[str(HERE.parent),str(HERE.parents[1])]
import acceptance,content,beta_gameplay,beta25,gameplay
from dual import exited
NAMES=('VolumeA','VolumeB')
def dump(path,value):path.write_text(json.dumps(value,ensure_ascii=False,indent=2)+'\n','utf8')
def run(o):
    o.out.mkdir();engine,=o.dist.glob('unity-loader-*.jar');bundle=o.cache/'mojang-server-26.2.jar'
    inp=json.loads((o.previous/'inputs.json').read_bytes())
    extra=o.extension_original or []
    if extra:
        expected=json.loads((HERE.parent/'extensions61/originals.json').read_bytes())
        assert {p.name:acceptance.digest(p,'sha512') for p in extra}=={n:v['sha512'] for n,v in expected.items()}
    manifest={}
    root=o.out/'instance'
    for role,files in inp['matrix'].items():
        dest=root/role;mods=dest/'mods';mods.mkdir(parents=True)
        src=o.previous/'instance'/role;manifest[role]={}
        for name,digest in files.items():
            if o.pair and not name.lower().startswith(('puzzleslib-','blockrunner-')):continue
            jar=src/'mods'/name
            assert acceptance.digest(jar,'sha512')==digest
            shutil.copy2(jar,mods/name);manifest[role][name]=digest
        if getattr(o,'map_jar',None):
            name=o.map_jar.name
            assert acceptance.digest(o.map_jar)=='3680814f232ec7b09138d187ee3526781e7d0515268835b03d3b1c8d46316e60'
            shutil.copy2(o.map_jar,mods/name);manifest[role][name]=acceptance.digest(o.map_jar,'sha512')
        for p in extra:
            if p.name in manifest[role]:raise ValueError("Duplicate author test input "+p.name)
            shutil.copy2(p,mods/p.name);manifest[role][p.name]=acceptance.digest(p,'sha512')
        if role=='server':
            (dest/'plugins').mkdir()
            if not o.pair:
                for name,digest in inp['plugins'].items():
                    assert acceptance.digest(src/'plugins'/name,'sha512')==digest
                    shutil.copy2(src/'plugins'/name,dest/'plugins'/name)
                if (src/'libraries').exists():shutil.copytree(src/'libraries',dest/'libraries')
                for d in (src/'plugins').iterdir():
                    if d.is_dir():shutil.copytree(d,dest/'plugins'/d.name,ignore=shutil.ignore_patterns('*.log','*.lck','*.lock'))
            shutil.copy2(o.eula,dest/'eula.txt')
        else:
            (dest/'unity-mods').mkdir();shutil.copy2(o.dist/'unity-client-witness.jar',dest/'unity-mods')
            (dest/'options.txt').write_text('onboardAccessibility:false\ntutorialStep:none\njoinedFirstServer:true\nguiScale:2\nlang:en_us\n')
            if getattr(o,"map_jar",None):
                import zipfile
                with zipfile.ZipFile(o.cache/'client-home/versions/26.2/26.2.jar') as vanilla:
                    version=json.loads(vanilla.read('version.json'))['world_version']
                with (dest/'options.txt').open('a',encoding='utf8') as settings:
                    settings.write(f'version:{version}\nkey_gui.xaero_open_map:key.keyboard.f8\n')
    if getattr(o,"operational",False):
        sys.path.insert(0,str(HERE.parent/'review60'))
        import operations
        operations.configure(root/'server/plugins')
    if not o.pair:assert [len(manifest[n]) for n in ('server',*NAMES)]==[n+len(extra)+int(bool(o.map_jar)) for n in (98,106,106)] and len(inp['plugins'])==18
    evidence=dict(engine=acceptance.digest(engine),matrix=manifest,plugins={} if o.pair else inp['plugins'],runs=[])
    dump(o.out/'inputs.json',evidence)
    accept=acceptance;accept.EVIDENCE=content.EVIDENCE=o.out
    server=root/'server';beta_gameplay.PLAYERS=NAMES
    with socket.socket() as sock:sock.bind(('127.0.0.1',0));port=sock.getsockname()[1]
    if extra:
        # Separate loopback instances can coexist. Voice Chat uses the game server's port on UDP.
        voice=server/'config/voicechat/voicechat-server.properties'
        voice.parent.mkdir(parents=True,exist_ok=True)
        voice.write_text('port=-1\nbind_address=127.0.0.1\n','utf8')
    (server/'server.properties').write_text(f'server-ip=127.0.0.1\ndifficulty=peaceful\nserver-port={port}\nonline-mode=false\nenforce-secure-profile=false\nlevel-type=minecraft:flat\nlevel-seed=5511\ngenerate-structures=false\nview-distance=3\nsimulation-distance=3\npause-when-empty-seconds=-1\n')
    for phase in ('fresh','restart'):
        first=phase=='fresh';row={'clients':{}};sv=accept.Server(server,phase,engine,bundle,o.cache,
             ['java','-XX:ActiveProcessorCount=4','-Xmx2600m','-Dmc.unity.contentQA=true','-Dmc.unity.pluginsDir='+str(server/'plugins'),'-Dstdout.encoding=UTF-8','-Dstderr.encoding=UTF-8','-jar',str(engine),'--server-jar',str(bundle),'--runtime-dir',str(o.cache),'nogui'])
        try:
            sv.expect('Standalone ready',320)
            sv.send('forceload add 32 32 47 57')
            content.observed(sv,'loaded 35 200 35','U55_CHUNK',40)
            with contextlib.ExitStack() as stack:
                windows=[]
                for who in NAMES:
                    window=content.Window(o.cache/'client-home',root/who,phase+who,port,engine,who)
                    stack.callback(exited,window);windows.append(window)
                    status=window.act('status',timeout=190)
                    assert status['gpu'] and not status['visible'] and status['remote']
                    row['clients'][who]=dict(gpu=status['gpu'])
                if first:
                    sv.send('setblock 47 200 45 chest')
                    sv.send('item replace block 47 200 45 container.0 with emerald 13','Replaced')
                    for i,who in enumerate(NAMES):
                        sv.send('gamemode survival '+who);sv.send('clear '+who)
                        sv.send(f'item replace entity {who} inventory.0 with minecraft:diamond {i+6}','Replaced')
                else:
                    row['restoredBags']=beta25.bags(sv,windows)
                    assert row['restoredBags']==evidence['runs'][0]['bags']
                row['speeds']=beta_gameplay.path_speeds(sv,windows,first)
                for who,window in zip(NAMES,windows):
                    window.act('qaShot44',label=phase+'-path')
                    shutil.copy2(root/who/'unity-qa'/(phase+'-path.png'),o.out/(phase+'-'+who+'-path.png'))
                    row['clients'][who]['config']=window.act('qaConfigOpen42',id='blockrunner',timeout=35)
                if getattr(o,"operational",False):
                    sys.path.insert(0,str(HERE.parent/'review29'))
                    from services import homes
                    if first:
                        sv.send('lp user VolumeA permission set griefprevention.spam true')
                        sv.send('fill 22 79 2 32 79 8 stone')
                        sv.send('fill 22 80 2 32 82 8 air')
                    row['home']=homes(sv,windows[0],first)
                    row['social']=operations.verify(windows)
                if getattr(o,"map_jar",None):
                    for who,window in zip(NAMES,windows):
                        if extra:
                            # Compare surface-mode screenshots away from the elevated redstone test floor.
                            gameplay.teleport(sv,window,who,24.5+NAMES.index(who),80,5.5)
                        key=window.act('qaOpenBinding61',name='gui.xaero_open_map')
                        state=gameplay.eventually(lambda:window.act('qaScreen61'),lambda s:s['screen'].startswith('xaero.map.gui.GuiMap'),18)
                        time.sleep(4)
                        capture=root/who/'unity-qa'/(phase+'-worldmap.png')
                        for attempt in range(12):
                            window.act('qaShot44',label=phase+'-worldmap')
                            if not extra:break
                            from PIL import Image
                            import numpy as np
                            with Image.open(capture) as img:
                                red,green,blue=np.moveaxis(np.asarray(img.convert('RGB'),dtype=int),-1,0)
                            if ((green>red+14)&(red>blue+8)).sum()>10000:break
                            time.sleep(1)
                        else:raise AssertionError((who,phase,'Surface map terrain did not appear'))
                        dest=o.out/(phase+'-'+who+'-worldmap.png')
                        shutil.copy2(capture,dest)
                        row['clients'][who]['map']={'key':key,'screen':state['screen'],'imageSHA256':acceptance.digest(dest)}
                        window.act('qaClose61')
                if extra:
                    sys.path.insert(0,str(HERE.parent/'extensions61'))
                    from author_gameplay import verify as verify_extensions
                    row['extensionActions']=verify_extensions(sv,windows,first)
                row['bags']=beta25.bags(sv,windows)
                content.observed(sv,'data block 47 200 45 Items[{id:"minecraft:emerald",count:13}]','U55_CHEST',40)
                row['chestEmeralds']=13
                for i,who in enumerate(NAMES):assert any(v.startswith('minecraft:diamond*'+str(i+6)+'@') for v in row['bags'][who].values())
                if not first:assert row['bags']==row['restoredBags']
            sv.send('save-all flush','Saved the game',145)
        finally:sv.close()
        evidence['runs'].append(row);dump(o.out/(phase+'-result.json'),row)
    for role,files in manifest.items():
        installed=root/role/'mods'
        if set(files)!={p.name for p in installed.glob('*.jar')}:raise AssertionError("Mod inventory changed for "+role)
        for name,sha in files.items():assert acceptance.digest(installed/name,'sha512')==sha
    for name,sha in evidence['plugins'].items():assert acceptance.digest(server/'plugins'/name,'sha512')==sha
    import re
    evidence['enabledPluginMessages']={}
    for phase in ('fresh','restart'):
        lines=(o.out/(phase+'.log')).read_text('utf8',errors='replace').splitlines()
        evidence['enabledPluginMessages'][phase]=[l for l in lines if re.search(r'(?:信息: |INFO\]: )Enabled ',l)]
    evidence['hashesRecheckedAfterRestart']=True
    evidence['logs']={p.name:acceptance.digest(p) for p in o.out.glob('*.log')}
    dump(o.out/'result.json',evidence)
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('out','dist','previous','cache','eula'):p.add_argument('--'+k,required=True,type=lambda x:Path(x).resolve())
    p.add_argument('--pair',action='store_true')
    p.add_argument('--extension-original',action='append',type=lambda s:Path(s).resolve())
    p.add_argument('--map-jar',type=lambda s:Path(s).resolve())
    p.add_argument('--operational',action='store_true')
    run(p.parse_args())
