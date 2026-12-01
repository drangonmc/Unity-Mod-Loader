"""Promote only the artifact whose complete, light and stock client runs and independent build agree."""
import argparse,hashlib,json,re,shutil,subprocess,sys,tempfile,zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
ROOT=HERE.parents[3]
VERSION='0.5.0-Beta'
sys.path[:0]=[str(ROOT/'tools'),str(HERE.parent/'review41')]
import package_single
from ranking import rankings

def sha(path,algorithm='sha256'):
    with path.open('rb') as f:return hashlib.file_digest(f,algorithm).hexdigest()
def read(path):return json.loads(path.read_bytes())
def write(path,data):path.write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n','utf8')
def require(condition,message):
    if not condition:raise ValueError(message)

def run(o):
    engine,=o.dist.glob('unity-loader-*-Beta.jar')
    require(engine.name==f'unity-loader-{VERSION}.jar','Wrong engine file')
    h=sha(engine);mixed=read(o.mixed/'result.json');light=read(o.light/'result.json');stock=read(o.ci/'vanilla/result.json');eco=read(o.ecology/'result.json');survey=read(o.survey/'result.json')
    require(h==sha(o.ci/'dist'/engine.name) and all(d['engine']==h for d in [mixed,light,stock,eco]) and survey['after']==h,'Different builds in evidence')
    require(mixed['runs'][0]['bags']==mixed['runs'][1]['restoredBags'] and mixed['runs'][1]['disconnected']==[0,0],'Mixed inventory persistence')
    require(light['runs'][0]['bags']==light['runs'][1]['restoredBags'] and light['runs'][1]['restoredChest']==12 and light['runs'][1]['chest']==10,'Light inventory persistence')
    require(mixed['runs'][0]['review46']['selfSaveAndExternalReload']=={'commonReloads':3,'localSaveExtraReloads':0,'remoteValueOnBothClients':38},'TOML reload/save')
    require(set(stock['cases'])=={'bare','plugin','servermod','emptyRequest'} and all(row['joined'] and row['receivedBeforeAndAfterReload'] for row in stock['cases'].values()),'Stock Mojang client')
    require('U45 FABRIC OK stock=13' in eco['initial'] and 'loot=2' in eco['reload'] and sha(o.ecology/'fabric.log')==eco['logSHA256'],'Light transactions and loot reload')
    require(all(g['files']==50 and not g['newUnexplainedGaps'] for g in survey['groups'].values()),'Fixed corpus changes')
    require(read(o.adapters/'result.json')['loaderSHA256']==h and len(read(o.adapters/'result.json')['byteIdentical'])==6,'Rebuilt adapters')
    require(read(o.effects/'result.json')['engine']==h and read(o.effects/'result.json')['logSHA256']==sha(o.effects/'effects.log'),'Effect lifecycle run')
    require('PASS both registered' in (o.data/'verification.log').read_text('utf8',errors='replace'),'Conditional source versions')
    require('PASS optional recipe offer' in (o.abi/'checks.txt').read_text('utf8'),'Optional login service')
    detailed=read(o.mixed/'recipe-client.json')
    for phase,row,lightrow in zip(('fresh','restart'),mixed['runs'],light['runs'],strict=True):
        require('U50 WORLD' in row['review46']['world50'] and 'config=7' in row['review46']['forge'] and row['review46']['overlaysAndParticleOnBothClients'],'World events')
        for who in ('VolumeA','VolumeB'):
            text=(o.mixed/(phase+who+'-client.log')).read_text('utf8',errors='replace')
            for marker in ('U46 CLIENT STOPPING (parent listener)','U50 BOSS cancelled increment=23','U50 PARTICLE provider invoked','U50 WATER baked model ARGB ff3f76e4','U50 CHAT overlay'):
                require(marker in text,phase+who+marker)
            require(min(detailed[phase+who])>0 and min(lightrow['worldTints'][who]['smeltingCounts'])>0,'Recipe snapshots')
    require('U50 MENUS' in (o.mixed/'fresh.log').read_text('utf8',errors='replace'),'Menu events')
    for folder,receipt in [(o.mixed,mixed),(o.light,light)]:
        for filename,expected in receipt['logs'].items():require(sha(folder/filename)==expected,filename)
    for side,files in mixed['matrix'].items():
        for name,expected in {**files,mixed['original']['file']:mixed['original']['sha512']}.items():
            require(sha(o.mixed/'instance'/side/'mods'/name,'sha512')==expected,name)
    for name,expected in mixed['plugins'].items():require(sha(o.mixed/'instance/server/plugins'/name,'sha512')==expected,name)
    require(sha(o.umbrella)=='e5b858ceb13290c274e31cb888ff5a1a40cb91067e7ffab0b5b775aec51e216a','Fabric umbrella')
    with tempfile.TemporaryDirectory(dir=o.dist.parent) as td:
        tmp=Path(td);e=tmp/'evidence';e.mkdir()
        for src,name in [(o.mixed/'result.json','mixed.json'),(o.light/'result.json','light.json'),(o.mixed/'recipe-client.json','recipe-client.json'),(o.ci/'vanilla/result.json','vanilla.json'),(o.ecology/'result.json','fabric-ecology.json'),(o.survey/'result.json','static-comparison.json'),(o.abi/'checks.txt','abi.txt'),(o.data/'verification.log','conditional-data.txt'),(o.data/'comment-only.log','comment-only.txt'),(o.effects/'result.json','effects.json'),(o.adapters/'result.json','rebuilt-adapters.json')]:
            shutil.copy2(src,e/name)
        for folder in (o.mixed,o.light):
            for image in folder.glob('*.png'):shutil.copy2(image,e/image.name)
        write(e/'top20.json',rankings(o.survey))
        for platform in ('forge','neoforge','fabric'):
            shutil.copy2(o.survey/('after-'+platform+'.json'),e/('preflight-'+platform+'.json'))
        selected={}
        for platform in ('forge','neoforge','fabric'):
            before=read(o.survey/('before-'+platform+'.json'))
            after=read(o.survey/('after-'+platform+'.json'))
            selected[platform]={jar:{'sha256':survey['groups'][platform]['jars'][jar],
                'before':len(before[jar]['missing']),'remainingCount':len(row['missing']),
                'descriptorBefore':before[jar]['descriptor'],'descriptorAfter':row['descriptor'],
                'remainingSymbols':row['missing']}
                for jar,row in after.items() if any(t in jar.lower() for t in ('-jei-','-puzzleslib-','-jade-','-collective-','-architectury-','-fancymenu_','-konkrete_','-melody_'))}
        write(e/'selected-author-preflight.json',selected)
        for phase in ('fresh','restart'):
            for who in ('VolumeA','VolumeB'):
                log=(o.mixed/(phase+who+'-client.log')).read_text('utf8',errors='replace')
                (e/(phase+'-'+who+'-checks.txt')).write_text('\n'.join(line for line in log.splitlines() if 'U50 ' in line or 'U46 CLIENT STOPPING' in line)+'\n','utf8')
        with zipfile.ZipFile(o.umbrella) as bundle:
            metadata=json.loads(bundle.read('fabric.mod.json'))
            write(e/'fabric-baseline.json',{'version':metadata['version'],'sha256':sha(o.umbrella),'modules':{v['file']:hashlib.sha256(bundle.read(v['file'])).hexdigest() for v in metadata['jars']}})
        shutdown={}
        for mode,folder in [('mixed',o.mixed),('light',o.light)]:
            shutdown[mode]={}
            for phase in ('fresh','restart'):
                content=(folder/(phase+'.log')).read_text('utf8',errors='replace').splitlines()
                def timestamp(marker):
                    line=next(line for line in reversed(content) if marker in line and re.match(r'^\[\d\d:\d\d:\d\d\]',line))
                    hh,mm,ss=map(int,line[1:9].split(':'))
                    return hh*3600+mm*60+ss
                shutdown[mode][phase]=(timestamp('Standalone stopped')-timestamp('Stopping server'))%86400
        write(e/'shutdown-seconds.json',shutdown)
        for phase in ('fresh','restart'):
            lines=(o.mixed/(phase+'.log')).read_text('utf8',errors='replace').splitlines()
            (e/(phase+'-world-checks.txt')).write_text('\n'.join(dict.fromkeys(l for l in lines if 'U50 ' in l and 'CONFIG' not in l))+'\n','utf8')
        archive=tmp/f'Unity-{VERSION}-MC26.2-Standalone.zip'
        archivehash=package_single.build(engine,o.mixed,archive)
        subprocess.run([sys.executable,'-X','utf8',HERE.parent/'review34/unpacked.py','--archive',archive,'--out',o.unpacked,'--bundle',o.bundle,'--eula',o.eula],check=True)
        smoke=read(o.unpacked/'result.json')
        require(smoke['archiveSHA256']==archivehash and smoke['engineSHA256']==h,'Unpacked release')
        shutil.copy2(o.unpacked/'result.json',e/'unpacked.json')
        write(e/'verified.json',{'version':VERSION,'minecraft':'26.2','loaderSHA256':h,'standaloneSHA256':archivehash,'independentBuildSHA256':sha(o.ci/'dist'/engine.name),'files':{p.name:sha(p) for p in sorted(e.iterdir())}})
        evidence=tmp/f'Unity-{VERSION}-Evidence.zip'
        with zipfile.ZipFile(evidence,'w') as z:
            for p in sorted(e.iterdir()):z.writestr(zipfile.ZipInfo(p.name),p.read_bytes(),compress_type=zipfile.ZIP_DEFLATED)
        with zipfile.ZipFile(evidence) as z:
            require(z.testzip() is None and all(hashlib.sha256(z.read(n)).hexdigest()==v for n,v in read(e/'verified.json')['files'].items()),'Evidence checksum')
        dest=ROOT/'versions'/VERSION;dest.mkdir(parents=True,exist_ok=True)
        for p in (engine,archive,evidence):shutil.copy2(p,dest/p.name)
        (dest/'SHA256SUMS').write_text(''.join(sha(dest/p.name)+'  '+p.name+'\n' for p in (engine,archive,evidence)),'utf8')
        output=ROOT/'发行版'/VERSION;output.mkdir(parents=True,exist_ok=True)
        with zipfile.ZipFile(archive) as z:z.extractall(output)
        shutil.copytree(e,ROOT/'evidence'/VERSION,dirs_exist_ok=True)
        print((dest/'SHA256SUMS').read_text('utf8'))
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for key in ('dist','mixed','light','ci','ecology','survey','data','abi','umbrella','unpacked','bundle','eula','effects','adapters'):p.add_argument('--'+key,type=lambda v:Path(v).resolve(),required=True)
    run(p.parse_args())
