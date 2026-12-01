"""Run Tom's author cable and terminal on a copy of the accepted mixed 26.2 world."""
import argparse, contextlib, importlib.util, json, os, re, shutil, socket, sys, time, zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path[:0]=[str(HERE.parent),str(HERE.parents[1])]
import acceptance, beta25, content
from gameplay import eventually
from dual import exited

def write(path,obj):
    path.write_text(json.dumps(obj,ensure_ascii=False,indent=2),'utf8')

def run(o, extension=None):
    old=json.loads((o.previous/'result.json').read_bytes())
    mod=json.loads((HERE/'original.json').read_bytes())
    assert acceptance.digest(o.original,'sha512')==mod['sha512']
    engine,=o.dist.glob('unity-loader-*-Beta.jar')
    out=o.out;out.mkdir();root=out/'instance'
    names=beta25.NAMES
    for n in ('server',*names):
        source=o.previous/'instance'/n;game=root/n;game.mkdir(parents=True)
        for part in (('mods','plugins','libraries','config','defaultconfigs','world','eula.txt','server.properties','ops.json','permissions.yml') if n=='server' else ('mods','config','options.txt')):
            p=source/part
            if p.is_dir():shutil.copytree(p,game/part)
            elif p.is_file():shutil.copy2(p,game/part)
        shutil.copy2(o.original,game/'mods')
        for file,h in old['matrix'][n].items():assert acceptance.digest(game/'mods'/file,'sha512')==h
        if n=='server':
            for file,h in old['plugins'].items():assert acceptance.digest(game/'plugins'/file,'sha512')==h
        else:
            (game/'unity-mods').mkdir();shutil.copy2(o.dist/'unity-client-witness.jar',game/'unity-mods')
    loader=importlib.util.spec_from_file_location("fixture_build",HERE.parent/"review30/run.py")
    maker=importlib.util.module_from_spec(loader);loader.loader.exec_module(maker);maker.HERE=HERE
    home=o.cache/'client-home'; sdk=o.sdk
    probe=out/'unity45checks.jar'
    fabricSdk=out/'fabric-sdk';fabricSdk.mkdir()
    with zipfile.ZipFile(next((root/'server/mods').glob('fabric-api-0.*.jar'))) as bundleApi:
        for path in bundleApi.namelist():
            if path.startswith(('META-INF/jars/fabric-rendering-v1-','META-INF/jars/fabric-api-base-')):(fabricSdk/Path(path).name).write_bytes(bundleApi.read(path))
    maker.fixture(['ContractMod.java','TooltipContract.java'],[*fabricSdk.glob('*.jar'),sdk/'neo.jar',sdk/'neo-loader.jar',sdk/'neo-bus.jar',sdk/'dist.jar',home/'versions/26.2/26.2.jar',*sorted((home/'libraries').rglob('*.jar'))],
        'META-INF/neoforge.mods.toml','modLoader="javafml"\nloaderVersion="[4,)"\nlicense="MIT"\n[[mods]]\nmodId="unity45checks"\nversion="1"\n',probe)
    for n in ('server',*names):shutil.copy2(probe,root/n/'mods')
    maker.fixture('BukkitChecks.java',sorted((HERE.parents[2]/'vendor/bukkit').glob('*.jar')),'plugin.yml',
        "name: Unity45BukkitChecks\nversion: 1\napi-version: '26.2'\nmain: qa.unity45.bukkit.BukkitChecks\ncommands:\n  unity45bukkit: {}\n",
        root/'server/plugins/unity45-bukkit-checks.jar')
    pack=root/'server/world/datapacks/unity45-contracts'
    folder=pack/'data/unity45checks/recipe';folder.mkdir(parents=True)
    with zipfile.ZipFile(o.cache/'versions/26.2/server-26.2.jar') as jar:
        fmt=json.loads(jar.read('version.json'))['pack_version']
    ver=[fmt['data_major'],fmt['data_minor']]
    write(pack/'pack.mcmeta',{'pack':{'min_format':ver,'max_format':ver,'description':'Unity condition contracts'}})
    tag=pack/'data/unity45checks/tags/item/input.json';tag.parent.mkdir(parents=True);write(tag,{'values':[]})
    cond={'type':'neoforge:tag_empty','tag':'unity45checks:input'}
    for key,clause in [('empty',cond),('filled',{'type':'neoforge:not','value':cond}),('registered',{'type':'unity45checks:enabled'}),('unknown',{'type':'neoforge:not','value':{'type':'unity45checks:unregistered'}})]:
        write(folder/(key+'.json'),{'neoforge:conditions':[clause],'type':'minecraft:crafting_shapeless','ingredients':['minecraft:flint'],'result':{'id':'minecraft:paper'}})
    if extension:extension.setup(root,out,o,engine)
    with socket.socket() as sock:
        sock.bind(('127.0.0.1',0));port=sock.getsockname()[1]
    prop=root/'server/server.properties';s=prop.read_text('utf8');assert 'server-ip=127.0.0.1' in s
    prop.write_text(re.sub(r'(?m)^server-port=\d+$','server-port='+str(port),s),'utf8')
    acceptance.EVIDENCE=content.EVIDENCE=out
    bundle=o.cache/'mojang-server-26.2.jar'
    cmd=['java','-Xmx2304m','-XX:ActiveProcessorCount=4','-Dstdout.encoding=UTF-8','-Dstderr.encoding=UTF-8','-Dmc.unity.contentQA=true','-jar',str(engine),'--server-jar',str(bundle),'--runtime-dir',str(o.cache),'nogui']
    os.environ['PAPER_DEFAULT_CENTRAL_REPOSITORY']='https://repo.maven.apache.org/maven2/'
    runs=[]
    for phase in ('fresh','restart'):
        first=phase=='fresh';sv=acceptance.Server(root/'server',phase,engine,bundle,o.cache,cmd);row={'players':{}}
        obs=lambda pattern,label:content.observed(sv,pattern,'U45_'+label,35)
        try:
            sv.expect('Standalone ready',210)
            with contextlib.ExitStack() as done:
                ws=[]
                for name in names:
                    w=content.Window(o.cache/'client-home',root/name,phase+name,port,engine,name);done.callback(exited,w)
                    status=w.act('status',timeout=200);assert status['remote'] and status['gpu'] and not status['visible']
                    ws.append(w);row['players'][name]={'gpu':status['gpu']}
                if extension:row['review46']=extension.online(sv,ws,first)
                state='true filled=false' if first else 'false filled=true'
                row['conditions']=sv.send('unity45conditions','U45 CONDITIONS empty='+state+' registered=true unknown=false',20).strip()
                sv.send('unity45bukkit','U45 BUKKIT registry ordering and four concurrent async tasks verified',15)
                sv.send('unity doctor','Unity diagnostics: unity-diagnostics.txt',15)
                assert 'toms_storage' in (root/'server/unity-diagnostics.txt').read_text('utf8')
                for who,w in zip(names,ws):row['players'][who]['commands']=w.act('qaCommands45')
                def tp(index,x,z):
                    sv.send(f'tp {names[index]} {x} 82 {z} 0 0','Teleported')
                    eventually(lambda:ws[index].act('qaPlayer'),lambda a:abs(a['x']-x)<.65 and abs(a['z']-z)<.65)
                def stock(count):
                    for w in ws:
                        eventually(lambda:w.act('qaNetwork45',id='minecraft:emerald'),lambda data:data['count']==count,36)
                    obs(f'data block 510 82 100 Items[{{id:"minecraft:emerald",count:{count}}}]','STOCK_'+str(count))
                    row.setdefault('network',[]).append(count)
                sv.send('forceload add 496 96 527 111');obs('loaded 514 82 100','LOADED')
                if first:
                    sv.send('fill 504 81 97 523 89 107 air');sv.send('fill 504 81 97 523 81 107 stone')
                    for x in (506,520):sv.send(f'setblock {x} 82 104 crafting_table')
                    for x,item in [(508,'barrel'),(510,'chest'),(511,'toms_storage:inventory_connector'),(514,'toms_storage:storage_terminal[facing=west,pos=center]')]:
                        sv.send(f'setblock {x} 82 100 {item}')
                    for i,(name,w,bench,col) in enumerate(zip(names,ws,(506,520),(512,513))):
                        tp(i,bench+.5,102.15);sv.send('clear '+name);sv.send('gamemode survival '+name)
                        for slot,item,count in [('inventory.0','stick',4),('inventory.1','oak_planks',2),('inventory.2','oak_trapdoor',2),('inventory.3','chest',1),('hotbar.7','emerald',3+i)]:
                            sv.send(f'item replace entity {name} {slot} with {item} {count}','Replaced')
                        w.act('menuOpen',x=bench,y=82,z=104,handSlot=0)
                        row['players'][name]['craft']=w.act('qaCraft45');w.act('menuClose')
                        eventually(lambda:w.act('qaHotbar44',hot=0,id='toms_storage:inventory_cable'),lambda d:d['count']==6)
                        tp(i,col+.5,98.4);w.act('qaRight',x=col,y=81,z=100,top=True,slot=0)
                        obs(f'block {col} 82 100 toms_storage:inventory_cable','CABLE_'+str(col))
                    payload='{pipes:{com.dannyandson.tinypipes.components.full.ItemPipe:{sideStatus:{WEST:"PULLING",EAST:"ENABLED"},speedUpgrades:0}}}'
                    sv.send("setblock 509 82 100 tinypipes:pipe_block{pipe_data:'"+payload+"'}")
                    sv.send('item replace block 508 82 100 container.0 with emerald 11','Replaced')
                    obs('data block 510 82 100 Items[{id:"minecraft:emerald",count:11}]','PIPE_DELIVERED')
                    obs('block 508 82 100 barrel','SOURCE')
                    sv.send('execute unless data block 508 82 100 Items[0] run say U45_SOURCE_EMPTY',r'\[Server\] U45_SOURCE_EMPTY')
                else:
                    row['restoredBags']=beta25.bags(sv,ws);assert row['restoredBags']==runs[0]['bags']
                    for x,block in [(509,'tinypipes:pipe_block'),(510,'minecraft:chest'),(511,'toms_storage:inventory_connector'),(512,'toms_storage:inventory_cable'),(513,'toms_storage:inventory_cable'),(514,'toms_storage:storage_terminal[facing=west,pos=center]')]:
                        obs(f'block {x} 82 100 {block}',f'SAVED_{x}')
                for i,w in enumerate(ws):
                    tp(i,514.5+i,98.4);w.act('menuOpen',x=514,y=82,z=100,handSlot=8)
                if first:
                    stock(11);ws[0].act('qaDeposit45',id='minecraft:emerald');stock(14)
                    ws[1].act('qaWithdraw45',id='minecraft:emerald');stock(13)
                else:
                    stock(13)
                    sv.send('setblock 513 82 100 air')
                    for w in ws:eventually(lambda:w.act('qaNetwork45',id='minecraft:emerald'),lambda d:d['count']==0,45)
                    obs('data block 510 82 100 Items[{id:"minecraft:emerald",count:13}]','ISOLATED_CHEST')
                    row['disconnected']=[0,0]
                    sv.send('setblock 513 82 100 toms_storage:inventory_cable');stock(13)
                    ws[1].act('qaDeposit45',id='minecraft:emerald')
                    # Select the original player's four-emerald stack by inventory order.
                    eventually(lambda:ws[0].act('qaNetwork45',id='minecraft:emerald'),lambda d:d['count'] in (14,17,18))
                    count=ws[0].act('qaNetwork45',id='minecraft:emerald')['count'];stock(count)
                    ws[0].act('qaWithdraw45',id='minecraft:emerald');stock(count-1)
                for who,w in zip(names,ws):
                    checked=row['players'][who]['tooltip']={}
                    for mode in ('show','cancelPre','cancelGather'):
                        checked[mode]=w.act('qaTooltip45',mode=mode,timeout=35)['events']
                    for mode,counts in checked.items():
                        assert counts[0]>0 and (counts[1]>0)==(mode!='cancelGather') and all((n>0)==(mode=='show') for n in counts[2:]),(mode,counts)
                    w.act('qaShot44',label=phase+'-terminal')
                    shutil.copy2(root/who/'unity-qa'/(phase+'-terminal.png'),out/(phase+'-'+who+'.png'))
                    w.act('menuClose')
                row['bags']=beta25.bags(sv,ws)
                emeralds=sum(int(v.split('*')[1].split('@')[0]) for bag in row['bags'].values() for v in bag.values() if v.startswith('minecraft:emerald*'))
                assert emeralds+row['network'][-1]==18
                if first:
                    if extension:extension.update_tags()
                    write(tag,{'replace':True,'values':['minecraft:stick']})
                    sv.send('reload','Reloading!',40)
                    until=time.monotonic()+75
                    while time.monotonic()<until:
                        line=sv.send('unity45conditions','U45 CONDITIONS empty=',15)
                        if 'empty=false filled=true' in line:break
                        time.sleep(.4)
                    else:raise AssertionError('Tags did not change the recipe selection on reload')
                    row['reloadedConditions']=line.strip()
                    if extension:row['review46']['reloadedTags']=sv.send('unity46tags','U46 DYNAMIC TAGS empty=false',15).strip()
                # The server returns before both render threads handle the recipe subset.
                for who in names:
                    clientLog=out/(phase+who+'-client.log')
                    eventually(lambda:clientLog.read_text('utf8',errors='replace').count('U45 CLIENT RECIPE SUBSET '),
                               lambda count:count>=(2 if first else 1),40)
                for bag in row['bags'].values():assert any(v=='toms_storage:inventory_cable*5@0' for v in bag.values())
            sv.send('save-all flush','Saved the game',130)
        finally:sv.close()
        runs.append(row);write(out/(phase+'-result.json'),row)
    for phase in ('fresh','restart'):
        text=(out/(phase+'.log')).read_text('utf8',errors='replace')
        assert 'U45 PLAYER TICK' in text and ('U45 SYNC reload' in text or phase=='restart')
        assert 'Skipping conditional resource unity45checks:recipe/unknown.json' in text
        for who in names:
            assert 'U45 SYNC '+who in text
            events=re.findall(r'U45 CLIENT RECIPE SUBSET (\d+)',(out/(phase+who+'-client.log')).read_text('utf8',errors='replace'))
            assert len(events)>=(2 if phase=='fresh' else 1) and min(map(int,events))>0,(phase,who,events)
    for file in out.glob('*.log'):
        txt=file.read_text('utf8',errors='replace')
        for err in ['failed handling ','UnsupportedCall:','NoSuchMethodError:','Error executing task on Server','Error loading recipe toms_storage','Exception ticking world','Reported exception thrown!']:
            assert err not in txt,(file,err)
    write(out/'result.json',dict(engine=acceptance.digest(engine),minecraft='26.2',original=mod,matrix=old['matrix'],plugins=old['plugins'],runs=runs,logs={f.name:acceptance.digest(f) for f in out.glob('*.log')}))
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('previous','original','cache','dist','out','sdk'):p.add_argument('--'+k,type=lambda v:Path(v).resolve(),required=True)
    run(p.parse_args())

