"""Exercise original client mods against the accepted dedicated mixed world and verify a process restart."""
import argparse,contextlib,hashlib,importlib.util,json,os,re,shutil,socket,sys,time,zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path[:0]=[str(HERE.parent),str(HERE.parents[1])]
import acceptance,content,beta25
from dual import exited
from gameplay import eventually

def install(o):
    old=json.loads((o.previous/'result.json').read_bytes());root=o.out/'instance';root.mkdir()
    source=o.previous/'instance'
    original=json.loads((HERE/'originals.json').read_bytes())
    if o.jade:original.append(json.loads((HERE/'jade.json').read_bytes()))
    selected=json.loads((HERE/'candidates.json').read_bytes())
    if o.voice: original.extend(r for r in selected if r['project']=='simple-voice-chat' and r['platform']=='forge')
    if getattr(o,'forgemouse',False):
        original=[r for r in original if r['project']!='mouse-tweaks']+[json.loads((HERE.parent/'review46/mouse.json').read_bytes())]
    if o.fabricmouse:
        original=[r for r in original if r['project']!='mouse-tweaks']+[next(r for r in selected if r['project']=='mouse-tweaks' and r['platform']=='fabric')]
    if o.xaero: original.extend(r for r in selected if r['project']=='xaeros-minimap')
    files={}
    for side in ('server','VolumeA','VolumeB'):
        src=source/side;dest=root/side;dest.mkdir()
        for name in ('mods','config','defaultconfigs','plugins','libraries','world') if side=='server' else ('mods','config'):
            if (src/name).is_dir():shutil.copytree(src/name,dest/name)
        for file in ('server.properties','ops.json','permissions.yml') if side=='server' else ('options.txt',):
            if (src/file).is_file():shutil.copy2(src/file,dest)
        matrix=old.get('matrix',{}).get(side,{})
        for n,h in matrix.items():assert acceptance.digest(dest/'mods'/n,'sha512')==h
        for n,h in old['authors'].items():
            installed=dest/'mods'/n
            if installed.is_file():assert acceptance.digest(installed,'sha512')==h
        if o.kotlin:
            # The original Zoomify Fabric entrypoint declares the Kotlin language adapter.
            shutil.copy2(o.kotlin,dest/'mods'/o.kotlin.name)
        if side=='server':
            for name,h in old['plugins'].items():assert acceptance.digest(dest/'plugins'/name,'sha512')==h
            if o.jade:
                row=next(r for r in original if r['project']=='jade');jar=o.corpus/'fabric'/row['corpus']
                assert acceptance.digest(jar,'sha512')==row['sha512'];shutil.copy2(jar,dest/'mods'/row['file'])
            if o.voice:
                row=next(r for r in original if r['project']=='simple-voice-chat')
                author=o.corpus/row['platform']/row['corpus'];assert acceptance.digest(author,'sha512')==row['sha512']
                shutil.copy2(author,dest/'mods'/row['file']);cfg=dest/'config/voicechat';cfg.mkdir(parents=True,exist_ok=True)
                (cfg/'voicechat-server.properties').write_text('bind_address=127.0.0.1\nport=-1\n','utf8')
            shutil.copy2(o.eula,dest/'eula.txt');continue
        for row in original:
            f=o.corpus/row['platform']/row['corpus'];assert acceptance.digest(f,'sha512')==row['sha512']
            shutil.copy2(f,dest/'mods'/row['file']);files[f.name]=row['sha512']
        if o.voice:
            cfg=dest/'config/voicechat';cfg.mkdir(exist_ok=True,parents=True)
            (cfg/'voicechat-client.properties').write_text('disabled=true\nonboarding=false\nmicrophone_muted=true\n','utf8')
        (dest/'unity-mods').mkdir();shutil.copy2(o.dist/'unity-client-witness.jar',dest/'unity-mods')
    engine,=o.dist.glob('unity-loader-*-Beta.jar');home=o.cache/'client-home'
    fixture=o.out/'unity42-observation.jar'
    loc=importlib.util.spec_from_file_location('build42',HERE.parent/'review30/run.py');builder=importlib.util.module_from_spec(loc);loc.loader.exec_module(builder);builder.HERE=HERE
    builder.fixture(['Observation.java','ItemSubmission.java','HudTrace.java','HudMixin.java','SpectatorMixin.java','AssignMixin.java','VoiceHudMixin.java','EffectsMixin.java'],[engine,home/'versions/26.2/26.2.jar',*sorted((home/'libraries').rglob('*.jar'))],'fabric.mod.json',json.dumps(dict(schemaVersion=1,id='unity42observer',version='1.0',environment='client',mixins=['unity42-observation.json'])),fixture)
    with zipfile.ZipFile(fixture,'a') as jar:jar.writestr(zipfile.ZipInfo('unity42-observation.json'),json.dumps({'required':True,'package':'qa.unity42.mixin','compatibilityLevel':'JAVA_25','client':['ItemSubmission','HudMixin','SpectatorMixin','AssignMixin','EffectsMixin']+(['VoiceHudMixin'] if o.voice else []),'injectors':{'defaultRequire':1}}))
    builder.fixture("CommandCheck.java",[*sorted((HERE.parents[2]/"vendor/bukkit").glob("*.jar"))],"plugin.yml",
        "name: Unity42CommandCheck\nversion: 1.0\napi-version: '26.2'\nmain: qa.unity42.CommandCheck\ncommands:\n  zoomify: {}\n  unity42remote: {}\n",root/"server/plugins/unity42-command-check.jar")
    screens=o.out/'unity42-screens.jar'
    sdk=o.sdk
    builder.fixture(['ScreenWitness.java','ScreenChecks.java'],[fixture,sdk/'neo.jar',sdk/'neo-bus.jar',sdk/'neo-loader.jar',sdk/'dist.jar',home/'versions/26.2/26.2.jar',*sorted((home/'libraries').rglob('*.jar'))],'META-INF/neoforge.mods.toml',
        'modLoader="javafml"\nloaderVersion="[4,)"\nlicense="MIT"\n[[mods]]\nmodId="unity42screens"\nversion="1.0"\n',screens)
    for n in beta25.NAMES:shutil.copy2(screens,root/n/'mods')
    registry=o.out/'unity43-registry.jar'
    builder.fixture('RegistryProbe.java',[sdk/'neo.jar',sdk/'neo-bus.jar',sdk/'neo-loader.jar',home/'versions/26.2/26.2.jar',*sorted((home/'libraries').rglob('*.jar'))],'META-INF/neoforge.mods.toml',
        'modLoader="javafml"\nloaderVersion="[4,)"\nlicense="MIT"\n[[mods]]\nmodId="unity43registry"\nversion="1"\n',registry)
    for n in ('server',*beta25.NAMES):shutil.copy2(registry,root/n/'mods')

    layer=o.out/'unity43-layers.jar'
    builder.fixture('LayerProbe.java',[fixture,sdk/'forge.jar',sdk/'fmlcore.jar',sdk/'javafmllanguage.jar',sdk/'bus.jar',engine,home/'versions/26.2/26.2.jar',*sorted((home/'libraries').rglob('*.jar'))],'META-INF/mods.toml',
        'modLoader="javafml"\nloaderVersion="[65,)"\nlicense="MIT"\n[[mods]]\nmodId="unity43layers"\nversion="1"\n',layer)
    for n in beta25.NAMES:shutil.copy2(layer,root/n/'mods')

    for n in beta25.NAMES:shutil.copy2(fixture,root/n/'mods')
    return root,engine,original,old

def test(o,extension=None):
    o.out.mkdir();root,engine,original,old=install(o);server=root/'server'
    if extension:extension.setup(o,root,engine)
    acceptance.EVIDENCE=content.EVIDENCE=o.out
    with socket.socket() as sock:sock.bind(('127.0.0.1',0));port=sock.getsockname()[1]
    prop=server/'server.properties';s=prop.read_text('utf8');assert 'server-ip=127.0.0.1' in s
    prop.write_text(re.sub(r'(?m)^server-port=\d+$','server-port='+str(port),s),'utf8')
    bundle=o.cache/'mojang-server-26.2.jar'
    os.environ['PAPER_DEFAULT_CENTRAL_REPOSITORY']='https://repo.maven.apache.org/maven2/'
    cmd=['java','-Xmx2g','-XX:ActiveProcessorCount=4','-Dstdout.encoding=UTF-8','-Dstderr.encoding=UTF-8','-Dmc.unity.contentQA=true','-Dmc.unity.machineQA=true','-jar',str(engine),'--server-jar',str(bundle),'--runtime-dir',str(o.cache),'nogui']
    runs=[]
    for phase in ('fresh','restart'):
        first=phase=='fresh';sv=acceptance.Server(server,phase,engine,bundle,o.cache,cmd);row={}
        try:
            sv.expect('Standalone ready',180)
            with contextlib.ExitStack() as close:
                clients=[]
                for n in beta25.NAMES:
                    w=content.Window(o.cache/'client-home',root/n,phase+n,port,engine,n)
                    close.callback(exited,w);status=w.act('status',timeout=210)
                    assert status['gpu'] and status['remote'] and not status['visible']
                    clients.append(w)
                if extension:row["worldTints"]=extension.observe(o,root,sv,clients,phase)
                sv.send("unity41claims verify","U41 CLAIMS PASS",30)
                for n,w in zip(beta25.NAMES,clients):
                    w.act("qaCommand",cmd="unity41net")
                    sv.expect("U41 NET acknowledged "+n,18)
                def chest_count(count):
                    content.observed(sv,f'data block 120 80 70 {{Items:[{{Slot:0b,id:"minecraft:emerald",count:{count}}}]}}','U42_CHEST_'+str(count),12)
                if first:
                    sv.send('forceload add 120 70');content.observed(sv,'loaded 120 80 70','U42_LOADED')
                    sv.send('item replace block 120 80 70 container.0 with emerald 14','Replaced')
                else:
                    row['restoredBags']=beta25.bags(sv,clients);assert row['restoredBags']==runs[0]['bags']
                    chest_count(runs[0]['chest']);row['restoredChest']=runs[0]['chest']
                for i,(n,w) in enumerate(zip(beta25.NAMES,clients)):
                    if first:
                        sv.send(f'item replace entity {n} inventory.3 with diamond {i+2}','Replaced')
                        sv.send(f'item replace entity {n} inventory.4 with emerald 4','Replaced')
                    sv.send(f'tp {n} {119.5+2*i} 80 68.2 0 0','Teleported')
                    eventually(lambda:w.act('qaPlayer'),lambda v:abs(v['z']-68.2)<.12)
                    view=row[n]={}
                    observed=w.act('qaHud42');assert observed['drawn'].get('minecraft:diamond',0)>0,observed
                    view['hud']=observed['drawn']
                    # Compare two native frame windows after an authoritative change to a non-hotbar slot.
                    sv.send(f'item replace entity {n} inventory.3 with lapis_lazuli {i+2}','Replaced')
                    tracked=eventually(lambda:w.act('qaHud42'),lambda v:v['drawn'].get('minecraft:lapis_lazuli',0)>0 and not v['drawn'].get('minecraft:diamond'))
                    view['changedHud']=tracked['drawn'];sv.send(f'item replace entity {n} inventory.3 with diamond {i+2}','Replaced')
                    w.act('qaCommand',cmd='unity42remote');sv.expect('U42 SERVER COMMAND unity42remote '+n,12)
                    w.act('qaCommand',cmd='zoomify');screen=eventually(lambda:w.act('qaScreen42'),lambda v:'yacl' in v['class'].lower() or 'yet_another_config_lib' in v['class'].lower())
                    assert screen['controls']>0;view['zoomify']=screen;w.act('qaScreen42',close=True)
                    if o.jade:
                        w.act('qaCommand',cmd='jadec config')
                        page=eventually(lambda:w.act('qaScreen42'),lambda v:'jade' in v['class'].lower())
                        assert page['controls']>0;view['jade']=page;w.act('qaScreen42',close=True)
                    keys=w.act('qaScreen42',openKeys=True);assert keys['class']=='com.blamejared.controlling.client.NewKeyBindsScreen',keys
                    counters=w.act('qaKey42')
                    assert counters['blocked']==1 and counters['released']==1 and counters['initPre']>=1 and counters['initPost']==counters['initPre'] and counters['renderPre']>=1 and counters['renderPre']==counters['renderPost'] and counters['background']>=1,counters
                    view['events']=counters
                    allkeys=w.act('qaSearch42',query='');filtered=w.act('qaSearch42',query='inventory')
                    assert 0<filtered['entries']<allkeys['entries'] and 'searchables' in filtered['widget'],(allkeys,filtered)
                    view['bindings']=[allkeys,filtered];w.act('qaScreen42',close=True)
                for idx,(n,w) in enumerate(zip(beta25.NAMES,clients)):
                    chord=w.act('qaChord43',configure=first,modifier=('SHIFT','CONTROL')[idx])
                    assert chord['chordMain'] and chord['plainSecondary'] and not chord['plainMain'] and not chord['chordSecondary'],chord
                    assert chord['matchesChord'] and chord['mouseChord'] and not chord['matchesPlain'] and not chord['mousePlain'] and not chord['otherModifierConflict'] and chord['clashWithPlain'],chord
                    options=(root/n/'options.txt').read_text('utf8')
                    assert 'key_zoomify.key.zoom:key.keyboard.p:'+chord['modifier'] in options,options[-350:]
                    row[n]['chord']=chord
                    w.act('qaCommand',cmd='unity43local')
                    row[n]['neoClient']=eventually(lambda:w.act('qaLocal43'),lambda q:q['commands']==1 and q['rawKeys']>0 and q['hud']>0)
                    row[n]['screenCases']=w.act('qaScreen43')['checked']
                    sv.send(f'gamemode survival {n}');time.sleep(.3)
                    sv.send(f'effect give {n} minecraft:speed 90 0 true','Applied')
                    fx=w.act('qaEffects43',veto=False);veto=w.act('qaEffects43',veto=True)
                    assert fx['effectDraws']>0 and fx['effectWidth']==32 and fx['effectX']==21 and veto['effectPre']>0 and veto['effectDraws']==0,(fx,veto)
                    row[n]['effects']=[fx,veto];sv.send(f'effect clear {n} minecraft:speed')
                    for mode in ('survival','spectator'):
                        sv.send(f'gamemode {mode} {n}');time.sleep(.5)
                        def valid(v):
                            steps=v['order'][1:-1].split(', ')
                            if not all(k in steps for k in ('C','B','A','neo-cross')):return False
                            if not (steps.index('C')<steps.index('B')<steps.index('A')):return False
                            if mode=='spectator':return 'spectator' in steps and 'item' not in steps and steps.index('A')<steps.index('spectator')
                            return 'neo-hearts' in steps and 'health' in steps and 'item' in steps and steps.index('A')<steps.index('health')<steps.index('item')
                        row[n][mode]=eventually(lambda:w.act('qaLayers43'),valid)['order']
                        if o.voice:assert 'voice' in row[n][mode],row[n][mode]
                    sv.send(f'gamemode creative {n}');time.sleep(.3)
                for w in clients:
                    w.act('menuOpen',handSlot=0,x=120,y=80,z=70)
                count=14 if first else runs[0]['chest']
                for n,w in zip(beta25.NAMES,clients):
                    old_count=count
                    wheel=w.act('qaWheel42',menuSlot=0,delta=-1)
                    count=wheel['count'];assert abs(count-old_count)==1,(wheel,old_count)
                    chest_count(count)
                    for peer in clients:
                        eventually(lambda:peer.act('menuInfo'),lambda m:m['slots'][0]['count']==count)
                    row[n]['wheel']=[old_count,count]
                for w in clients:w.act('menuClose')
                row['chest']=count;row['bags']=beta25.bags(sv,clients)
            sv.send('save-all flush','Saved the game',120)
        finally:sv.close()
        assert 'U42 SERVER COMMAND zoomify ' not in (o.out/(phase+'.log')).read_text('utf8',errors='replace')
        runs.append(row);(o.out/(phase+'-result.json')).write_text(json.dumps(row,indent=2),'utf8')
    for name in beta25.NAMES:
        for r in original:assert acceptance.digest(root/name/'mods'/r['file'],'sha512')==r['sha512']
    result=dict(engine=acceptance.digest(engine),runs=runs,previousEngine=old['engine'],matrix=old.get('matrix',{}),previousAdditions=old['authors'],plugins=old['plugins'],originals=original,logs={f.name:acceptance.digest(f) for f in o.out.glob('*.log')})
    (o.out/'result.json').write_text(json.dumps(result,indent=2),'utf8')
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for key in ('out','previous','dist','cache','eula','corpus','sdk'):p.add_argument('--'+key,required=True,type=lambda s:Path(s).resolve())
    p.add_argument("--fabricmouse",action="store_true")
    p.add_argument("--voice",action="store_true")
    p.add_argument("--xaero",action="store_true")
    p.add_argument("--jade",action="store_true")
    p.add_argument("--kotlin",type=lambda s:Path(s).resolve())
    test(p.parse_args())
