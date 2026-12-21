"""Exercise the author's item overlay, recipe GUI and transfer button on two private, rendered clients."""
import argparse,contextlib,hashlib,importlib.util,json,os,re,shutil,socket,sys,time,zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path[:0]=[str(HERE.parent),str(HERE.parents[1])]
import acceptance,beta25,content
from gameplay import eventually
from dual import exited
def dump(p,x):p.write_text(json.dumps(x,ensure_ascii=False,indent=2)+'\n','utf8')
def prepare(o):
    o.out.mkdir();root=o.out/'instance';old=json.loads((o.previous/'result.json').read_bytes())
    engine,=o.dist.glob('unity-loader-*.jar');names=beta25.NAMES;home=o.cache/'client-home'
    verify=acceptance.digest
    neo=getattr(o,'neo_jei',False)
    with zipfile.ZipFile(o.jei) as z:
        if neo:
            record=json.loads((HERE.parent/'review52/authors.json').read_bytes())[o.jei.name]
            assert verify(o.jei)==record['sha256']
            meta=dict(version=record['version'])
            nested,=[n for n in z.namelist() if n.startswith('META-INF/jarjar/') and n.endswith('.jar')]
        else:
            assert verify(o.jei)=='8510fdb58d2eeffb2ff61ba5659ed9d52139426dea9594822032cd4eb997c3d9'
            meta=json.loads(z.read('fabric.mod.json'));assert meta['id']=='jei'
            nested=meta['jars'][0]['file']
        inner=hashlib.sha256(z.read(nested)).hexdigest()
    matrix={}
    for name in ['server',*names]:
        original=o.previous/'instance'/name;target=root/name;target.mkdir(parents=True)
        for key in (('libraries','plugins','config','world','defaultconfigs','ops.json','server.properties','eula.txt','permissions.yml') if name=='server' else ('config','options.txt')):
            f=original/key
            if f.is_dir():shutil.copytree(f,target/key)
            elif f.is_file():shutil.copy2(f,target/key)
        (target/'mods').mkdir()
        selected={**old['matrix'][name],old['original']['file']:old['original']['sha512']}
        matrix[name]={}
        for jar,digest in selected.items():
            src=original/'mods'/jar;assert verify(src,'sha512')==digest
            if jar.startswith('fabric-api-0.') and name!='VolumeB':continue
            shutil.copy2(src,target/'mods'/jar);matrix[name][jar]=digest
        shutil.copy2(o.jei,target/'mods'/o.jei.name);matrix[name][o.jei.name]=verify(o.jei,'sha512')
        if name!='server':
            (target/'unity-mods').mkdir();shutil.copy2(o.dist/'unity-client-witness.jar',target/'unity-mods')
            opts=target/'options.txt';text=opts.read_text('utf8') if opts.exists() else ''
            text=re.sub(r'(?m)^(guiScale|lang):.*\n?','',text);opts.write_text(text.rstrip()+'\nguiScale:2\nlang:en_us\n','utf8')
        else:
            for jar,h in old['plugins'].items():assert verify(target/'plugins'/jar,'sha512')==h
    makerSpec=importlib.util.spec_from_file_location('maker51',HERE.parent/'review30/run.py');maker=importlib.util.module_from_spec(makerSpec);makerSpec.loader.exec_module(maker);maker.HERE=HERE
    cp=[o.jei,engine,home/'versions/26.2/26.2.jar',*sorted((home/'libraries').rglob('*.jar'))]
    if neo:
        maker.fixture(['JeiUi.java','NeoObserver.java'],[o.sdk/'neo-loader.jar',o.sdk/'dist.jar',o.sdk/'neo.jar',o.sdk/'neo-bus.jar',*cp],'META-INF/neoforge.mods.toml','modLoader="javafml"\nloaderVersion="[4,)"\nlicense="MIT"\n[[mods]]\nmodId="unity53jei"\nversion="1"\n',o.out/'ui51.jar')
    else:maker.fixture('JeiUi.java',cp,'fabric.mod.json',json.dumps(dict(schemaVersion=1,id='unity51ui',version='1',environment='client',entrypoints={'jei_mod_plugin':['qa.unity51.JeiUi']})),o.out/'ui51.jar')
    for who in names:shutil.copy2(o.out/'ui51.jar',root/who/'mods')
    maker.fixture('Grid.java',cp,'fabric.mod.json',json.dumps(dict(schemaVersion=1,id='unity51grid',version='1',environment='server',entrypoints={'main':['qa.unity51.Grid']})),root/'server/mods/grid51.jar')
    refs=[o.sdk/n for n in ('neo.jar','neo-loader.jar','neo-bus.jar','dist.jar')];probe=o.out/'review51.jar'
    maker.fixture(['Review.java','NeighborObservation.java'],[*refs,*cp],'META-INF/neoforge.mods.toml','modLoader="javafml"\nloaderVersion="[4,)"\nlicense="MIT"\n[[mods]]\nmodId="unity51review"\nversion="1"\n[[mixins]]\nconfig="unity51-neighbors.json"\n',probe)
    with zipfile.ZipFile(probe,'a') as z:z.writestr('unity51-neighbors.json',json.dumps(dict(required=True,package='qa.unity51.review.mixin',compatibilityLevel='JAVA_25',mixins=['NeighborObservation'],injectors={'defaultRequire':1})))
    for side in ('server',*names):shutil.copy2(probe,root/side/'mods')
    dump(o.out/'inputs.json' ,dict(engine=verify(engine),jei=dict(version=meta['version'],sha256=verify(o.jei),nested=nested,nestedSHA256=inner),matrix=matrix,plugins=old['plugins']))
    return root,engine
def run(o,extension=None):
    root,engine=prepare(o);names=beta25.NAMES;bundle=o.cache/'mojang-server-26.2.jar'
    if extension:extension.prepare(o,root,engine)
    with socket.socket() as sock:sock.bind(('127.0.0.1',0));port=sock.getsockname()[1]
    prop=root/'server/server.properties';text=prop.read_text('utf8');assert 'server-ip=127.0.0.1' in text;prop.write_text(re.sub(r'(?m)^server-port=\d+$','server-port='+str(port),text),'utf8')
    acceptance.EVIDENCE=content.EVIDENCE=o.out
    os.environ['PAPER_DEFAULT_CENTRAL_REPOSITORY']='https://repo.maven.apache.org/maven2/'
    cmd=['java','-Xmx2600m','-XX:ActiveProcessorCount=4','-Dstdout.encoding=UTF-8','-Dstderr.encoding=UTF-8','-Dmc.unity.contentQA=true','-jar',str(engine),'--server-jar',str(bundle),'--runtime-dir',str(o.cache),'nogui']
    cmd.insert(1,'-Dmc.unity.shutdownDiagnostics=true');cmd.insert(1,'-Dmc.unity.registryQA='+os.environ.get('UNITY_FIXTURE_REGISTRY_QA','false'));cmd.insert(1,'-Dmc.unity.neoforgePermissionHandler='+getattr(o,'handler','neoforge:default_handler'))
    runs=[]
    for phase in ('fresh','restart'):
        first=phase=='fresh';row={'players':{}};sv=acceptance.Server(root/'server',phase,engine,bundle,o.cache,cmd)
        try:
            sv.expect('Standalone ready',200)
            if extension and hasattr(extension,'world_ready'):extension.world_ready(o,sv,first)
            def obs(condition,k):content.observed(sv,condition,'U51_'+k,40)
            sv.send('forceload add 496 96 527 111');obs('loaded 506 82 104','CHUNK')
            if first:
                sv.send('fill 504 81 102 523 85 106 air');sv.send('fill 504 81 102 523 81 106 stone')
                for x in (506,520):sv.send(f'setblock {x} 82 104 crafting_table')
                sv.send('setblock 508 82 104 chest')
            with contextlib.ExitStack() as clean:
                ws=[]
                for name in names:
                    w=content.Window(o.cache/'client-home',root/name,phase+name,port,engine,name);clean.callback(exited,w)
                    st=w.act('status',timeout=200);assert st['remote'] and not st['visible'] and st['gpu'];ws.append(w)
                    row['players'][name]={'gpu':st['gpu']}
                sv.send('gamemode survival '+names[0])
                if extension:row['extension']=extension.online(o,sv,first,ws)
                row['review']=sv.send('unity51review','U51 REVIEW pickup=4 remaining=6 post=1',25).strip()
                if not first:
                    row['restoredBags']=beta25.bags(sv,ws);assert row['restoredBags']==runs[0]['bags']
                    obs('data block 508 82 104 Items[{id:"minecraft:iron_block",count:1}]','RESTORED_CHEST')
                def openAt(w,name,x):
                    sv.send(f'tp {name} {x+.5} 82 102.1 0 0','Teleported')
                    eventually(lambda:w.act('qaPlayer'),lambda a:abs(a['x']-x-.5)<.65 and abs(a['z']-102.1)<.65)
                    w.act('menuOpen',x=x,y=82,z=104,handSlot=8)
                for index,(name,w,x) in enumerate(zip(names,ws,(506,520))):
                    rec=row['players'][name]
                    if first:
                        sv.send('gamemode survival '+name);sv.send('clear '+name)
                        sv.send(f'item replace entity {name} inventory.0 with iron_ingot 18','Replaced')
                    openAt(w,name,x)
                    rec['search']=w.act('qaJeiSearch51',timeout=85)
                    w.act('qaShot44',label=phase+'-search');shutil.copy2(root/name/'unity-qa'/(phase+'-search.png'),o.out/(phase+'-'+name+'-search.png'))
                    rec['recipe']=w.act('qaJeiRecipe51',timeout=45)
                    w.act('qaShot44',label=phase+'-recipe');shutil.copy2(root/name/'unity-qa'/(phase+'-recipe.png'),o.out/(phase+'-'+name+'-recipe.png'))
                    if first:
                        rec['transfer']=w.act('qaJeiTransfer51',timeout=25)
                        rec['serverGrid']=sv.send('unity51grid '+name,'U51 GRID '+name+' filled=true ingots=9 blocks=0',15).strip()
                        rec['crafted']=w.act('qaJeiTake51',timeout=20)
                        assert rec['crafted']['ingots']==9
                        sv.send('unity51grid '+name,'U51 GRID '+name+' filled=false ingots=9 blocks=1',15)
                        w.act('menuClose')
                    else:w.act('qaJeiClose51')
                for index,(name,w) in enumerate(zip(names,ws)):
                    openAt(w,name,508)
                    if index==0 and first:w.act('qaJeiStore51')
                    row['players'][name]['chest']=w.act('qaJeiChest51');w.act('menuClose')
                obs('data block 508 82 104 Items[{id:"minecraft:iron_block",count:1}]','CHEST')
                row['bags']=beta25.bags(sv,ws)
                if not first:assert row['bags']==runs[0]['bags']
            sv.send('save-all flush','Saved the game',145)
        finally:sv.close()
        runs.append(row);dump(o.out/(phase+'-result.json'),row)
    data=json.loads((o.out/'inputs.json').read_bytes());data.update(minecraft='26.2',runs=runs,logs={f.name:acceptance.digest(f) for f in o.out.glob('*.log')})
    dump(o.out/'result.json',data)
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('out','dist','cache','previous','jei','sdk'):p.add_argument('--'+k,type=lambda x:Path(x).resolve(),required=True)
    run(p.parse_args())
