"""Run original mods and plugins with two hidden Minecraft clients and a persisted world."""
import argparse,contextlib,json,os,re,shutil,socket,sys,time,zipfile,importlib.util
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path[:0]=[str(HERE.parent),str(HERE.parents[1])]
import acceptance,content,beta25
from dual import exited
from gameplay import eventually
NAMES=beta25.NAMES
def read(p):return json.loads(p.read_bytes())
def write(p,x):p.write_text(json.dumps(x,ensure_ascii=False,indent=2)+'\n','utf8')

def setup(o):
    old=read(o.previous/'result.json');root=o.out/'instance';root.mkdir()
    engine=o.dist/'unity-loader-0.4.4-Beta.jar';home=o.cache/'client-home'
    xaero=next(r for r in read(HERE.parent/'review43/candidates.json') if r['project']=='xaeros-minimap')
    dom=read(HERE/'dominion.json');micro=read(HERE/'tinyredstone.json');groups={}
    for n in ('server',*NAMES):
        src=o.previous/'instance'/n;dest=root/n;dest.mkdir()
        for sub in (('mods','config','plugins','world','defaultconfigs') if n=='server' else ('mods','config')):
            if (src/sub).is_dir():shutil.copytree(src/sub,dest/sub)
        for name in (('server.properties','ops.json','permissions.yml') if n=='server' else ('options.txt',)):
            if (src/name).is_file():shutil.copy2(src/name,dest)
        groups[n]={}
        for file in sorted((src/'mods').glob('*.jar')):
            if file.name.startswith('unity'):continue
            h=acceptance.digest(file,'sha512');assert acceptance.digest(dest/'mods'/file.name,'sha512')==h;groups[n][file.name]=h
        extra=[(xaero,o.corpus/'forge'/xaero['corpus'])]
        if o.tiny:extra.append((micro,o.extras/micro['file']))
        for row,file in extra:
            assert acceptance.digest(file,'sha512')==row['sha512'];shutil.copy2(file,dest/'mods'/row['file']);groups[n][row['file']]=row['sha512']
        if n=='server':
            for file,h in old['plugins'].items():assert acceptance.digest(dest/'plugins'/file,'sha512')==h
            assert acceptance.digest(o.extras/dom['file'],'sha512')==dom['sha512'];shutil.copy2(o.extras/dom['file'],dest/'plugins')
            if o.plugin_libraries:
                # Reuse Maven's already downloaded, checksum-verified artifacts across isolated worlds.
                for artifact in o.plugin_libraries.rglob('*.jar'):
                    checksum=artifact.with_name(artifact.name+'.sha1').read_text('ascii').split()[0]
                    assert acceptance.digest(artifact,'sha1')==checksum, artifact
                shutil.copytree(o.plugin_libraries,dest/'libraries')
            if o.schema:
                folder=dest/'plugins/Dominion';folder.mkdir(exist_ok=True);shutil.copy2(o.schema,folder/'dominion.db')
            shutil.copy2(o.eula,dest/'eula.txt')
        else:
            (dest/'unity-mods').mkdir();shutil.copy2(o.dist/'unity-client-witness.jar',dest/'unity-mods')
    module=importlib.util.spec_from_file_location('fixtures44',HERE.parent/'review30/run.py');maker=importlib.util.module_from_spec(module);module.loader.exec_module(maker);maker.HERE=HERE
    libs=sorted((home/'libraries').rglob('*.jar'));client=home/'versions/26.2/26.2.jar';w=o.out/'unity44-observer.jar'
    maker.fixture(['MapObservation.java','FinalMap.java','MapTexture.java','CoreKey.java'],[engine,client,*libs],'fabric.mod.json',json.dumps(dict(schemaVersion=1,id='unity44observer',environment='client',version='1',mixins=['unity44-map.json'])),w)
    with zipfile.ZipFile(w,'a') as z:z.writestr(zipfile.ZipInfo('unity44-map.json'),json.dumps(dict(required=True,package='qa.unity44.mixin',compatibilityLevel='JAVA_25',client=['FinalMap','MapTexture','CoreKey'],injectors={'defaultRequire':1})))
    for n in NAMES:shutil.copy2(w,root/n/'mods')
    plugins=root/'server/plugins'
    maker.fixture(['Claims44.java',str((HERE.parents[3]/'src/plugin/java/mc/unity/plugins/NativeWorldView.java').resolve())],[*sorted((HERE.parents[2]/'vendor/bukkit').glob('*.jar')),*plugins.glob('*.jar'),engine,o.cache/'versions/26.2/server-26.2.jar',*libs],'plugin.yml',"name: Unity44Checks\nversion: 1\napi-version: '26.2'\nmain: qa.unity44.region.Claims44\ndepend: [WorldEdit, Residence, Dominion]\ncommands:\n  unity44: {}\n",plugins/'unity44-checks.jar')
    w=o.out/'unity44drop.jar'
    maker.fixture('DropWatch.java',[o.sdk/'neo.jar',o.sdk/'neo-loader.jar',o.sdk/'neo-bus.jar',o.sdk/'dist.jar',engine,client,*libs],'META-INF/neoforge.mods.toml','modLoader="javafml"\nloaderVersion="[4,)"\nlicense="MIT"\n[[mods]]\nmodId="unity44drop"\nversion="1"\n',w)
    for n in ('server',*NAMES):shutil.copy2(w,root/n/'mods')
    return root,engine,groups,{**old['plugins'],dom['file']:dom['sha512']}

def play(o):
    o.out.mkdir();root,engine,matrix,plugins=setup(o);g=root/'server'
    acceptance.EVIDENCE=content.EVIDENCE=o.out;bundle=o.cache/'mojang-server-26.2.jar'
    with socket.socket() as sock:sock.bind(('127.0.0.1',0));port=sock.getsockname()[1]
    p=g/'server.properties';props=p.read_text('utf8');assert 'server-ip=127.0.0.1' in props
    p.write_text(re.sub(r'(?m)^server-port=\d+$','server-port='+str(port),props),'utf8')
    os.environ['PAPER_DEFAULT_CENTRAL_REPOSITORY']='https://repo.maven.apache.org/maven2/'
    cmd=['java','-Xmx2304m','-XX:ActiveProcessorCount=4','-Dstdout.encoding=UTF-8','-Dstderr.encoding=UTF-8','-Dmc.unity.contentQA=true','-Dmc.unity.machineQA=true','-jar',str(engine),'--server-jar',str(bundle),'--runtime-dir',str(o.cache),'nogui']
    runs=[]
    for phase in ('fresh','restart'):
        first=phase=='fresh';s=acceptance.Server(g,phase,engine,bundle,o.cache,cmd);row={'players':{}}
        try:
            s.expect('Standalone ready',600 if first and not o.schema else 300)
            with contextlib.ExitStack() as done:
                ws=[]
                for n in NAMES:
                    w=content.Window(o.cache/'client-home',root/n,phase+n,port,engine,n);done.callback(exited,w)
                    v=w.act('status',timeout=200);assert v['gpu'] and v['remote'] and not v['visible'];ws.append(w)
                s.send('forceload add 320 80 424 112');content.observed(s,'loaded 376 84 96','U44_REGIONS_LOADED',65)
                if first:s.send('unity44 seed','U44 claims seeded',55)
                s.send('unity44 verify','U44 REGION VERIFIED',30)
                s.send('unity44 recipes',f'U44 RECIPES VERIFIED tiny={str(o.tiny).lower()} rs=false debug=false',20)
                if first:
                    s.send('forceload add 432 96 463 111');content.observed(s,'loaded 443 82 100','U44_PIPES_LOADED',70)
                    s.send('fill 434 80 97 460 90 109 air');s.send('fill 434 81 97 460 81 109 stone')
                    for x in (440,452):s.send(f'setblock {x} 82 101 crafting_table')
                else:
                    row['restoredBags']=beta25.bags(s,ws);assert row['restoredBags']==runs[0]['bags']
                    for x in (440,452):content.observed(s,f'block {x+2} 82 101 tinypipes:pipe_block',f'U44_SAVED_PIPE_{x}',30)
                for i,(n,w,x) in enumerate(zip(NAMES,ws,(440,452))):
                    record=row['players'][n]={}
                    def tp(xp,yp,zp):
                        s.send(f'tp {n} {xp} {yp} {zp} 0 0','Teleported')
                        eventually(lambda:w.act('qaPlayer'),lambda q:abs(q['x']-xp)<.15 and abs(q['z']-zp)<.15)
                    tp(x+.5,82,99.2)
                    tp(x+.5,82,99.2);w.act('qaScreen42',close=True)
                    def visible():return eventually(lambda:w.act('qaMap44'),lambda q:q['submitted']>0 and q['rendered']>0 and q['width']>0 and q['height']>0 and q['hooks']>0,48)
                    record['map']=visible();w.act('qaShot44',label=phase+'-visible')
                    s.send(f'effect give {n} xaerominimap:no_minimap 40 0 true','Applied')
                    record['hidden']=eventually(lambda:w.act('qaMap44'),lambda q:q['submitted']==0 and q['rendered']==0 and q['hooks']>0,30)
                    w.act('qaShot44',label=phase+'-hidden');s.send(f'effect clear {n} xaerominimap:no_minimap','Removed');record['shownAgain']=visible()
                    for suffix in ('visible','hidden'):shutil.copy2(root/n/'unity-qa'/(phase+'-'+suffix+'.png'),o.out/(phase+'-'+n+'-'+suffix+'.png'))
                    if first:
                        s.send('clear '+n);s.send(f'gamemode survival {n}')
                        for slot,item,count in [('inventory.2','iron_ingot',6),('inventory.3','chest',1),('hotbar.1','diamond_pickaxe',1),('hotbar.4','gold_ingot',7+i)]:
                            s.send(f'item replace entity {n} {slot} with {item} {count}','Replaced')
                        w.act('menuOpen',handSlot=0,x=x,y=82,z=101);record['craft']=w.act('qaCraft44',kind='full');w.act('menuClose')
                        eventually(lambda:w.act('qaHotbar44',hot=0,id='tinypipes:full_item_pipe'),lambda q:q['count']==8)
                        for col in (x+1,x+2):
                            tp(col+.5,82,99.6);record.setdefault('placements',[]).append(w.act('qaRight',x=col,y=81,z=101,top=True,slot=0))
                            content.observed(s,f'block {col} 82 101 tinypipes:pipe_block','U44_PIPE_PLACED',25)
                            s.send(f'data get block {col} 82 101', 'has the following block data',12)
                        tp(x+1.5,82,99.6);w.act('qaMine',x=x+1,y=82,z=101,slot=1)
                        s.expect('U44 DROP tinypipes:full_item_pipe count=1',22)
                        content.observed(s,f'block {x+1} 82 101 minecraft:air','U44_PIPE_BROKEN')
                        tp(x+1.5,82,101.5);eventually(lambda:w.act('qaPlayer'),lambda q:any(v.startswith('tinypipes:full_item_pipe*7@') for v in q['bag'].values()),22)
                        if o.tiny:
                            s.send(f'item replace entity {n} inventory.4 with tinyredstone:silicon 1','Replaced')
                            tp(x+.5,82,99.2);w.act('menuOpen',handSlot=1,x=x,y=82,z=101)
                            record['microCraft']=w.act('qaCraft44',kind='tiny',silicon='tinyredstone:silicon');w.act('menuClose')
                row['pipeData']={}
                for col in (442,454):
                    reply=s.send(f'unity44 pipe {col}','U44 PIPE DATA',15)
                    row['pipeData'][str(col)]=json.loads(reply.split('U44 PIPE DATA ',1)[1])
                if not first:assert row['pipeData']==runs[0]['pipeData']
                row['bags']=beta25.bags(s,ws)
            s.send('save-all flush','Saved the game',150)
        finally:s.close()
        log=(o.out/(phase+'.log')).read_text('utf8',errors='replace');assert not re.search(r"Couldn't parse data file 'tinypipes:|failed handling |Views\$UnsupportedCall|U44 region check failed|CMINBTMojang\.<clinit>",log)
        assert log.count('U44 CLAIM ')==6 and 'U44 REGION VERIFIED' in log
        if first:assert log.count('U44 DROP tinypipes:full_item_pipe count=1')==2
        runs.append(row);write(o.out/(phase+'-result.json'),row)
    write(o.out/'result.json',dict(engine=acceptance.digest(engine),runs=runs,matrix=matrix,plugins=plugins,tiny=o.tiny,logs={f.name:acceptance.digest(f) for f in o.out.glob('*.log')},pictures={f.name:acceptance.digest(f) for f in o.out.glob('*.png')}))
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for n in ('previous','corpus','extras','cache','dist','sdk','eula','out'):p.add_argument('--'+n,required=True,type=lambda x:Path(x).resolve())
    p.add_argument('--plugin-libraries',type=lambda x:Path(x).resolve())
    p.add_argument('--tiny',action='store_true');p.add_argument('--schema',type=lambda x:Path(x).resolve());play(p.parse_args())
