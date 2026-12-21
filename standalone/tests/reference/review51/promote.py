"""Verify the release bytes, runtime receipts and corpus before promoting Unity 0.5.1 locally."""
import argparse,hashlib,json,shutil,subprocess,sys,tempfile,zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent;ROOT=HERE.parents[3];VERSION='0.5.1-Beta'
sys.path[:0]=[str(ROOT/'tools'),str(HERE.parent/'review41')]
import package_single
from ranking import rankings
def read(file):return json.loads(file.read_bytes())
def sha(file,alg='sha256'):
    with file.open('rb') as stream:return hashlib.file_digest(stream,alg).hexdigest()
def write(file,data):file.write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n','utf8')
def must(value,reason):
    if not value:raise ValueError(reason)
def run(o):
    engine=o.dist/('unity-loader-'+VERSION+'.jar');h=sha(engine);m=read(o.mixed/'result.json');s=read(o.screens/'result.json');corpus=read(o.survey/'result.json');stock=read(o.ci/'vanilla/result.json')
    must(m['engine']==s['engine']==stock['engine']==corpus['after']==h==sha(o.ci/'dist'/engine.name),'Receipt or independent build mismatch')
    rebuilt=read(o.adapters/'result.json')
    must(rebuilt['loaderSHA256']==h and len(rebuilt['byteIdentical'])==6,'Independent adapter builds')
    for name,value in rebuilt['byteIdentical'].items():must(sha(ROOT/'standalone/lib'/name)==value,name)
    must(all(x['joined'] and x['receivedBeforeAndAfterReload'] for x in stock['cases'].values()) and len(stock['cases'])==4,'Vanilla client cases')
    fixture=read(HERE/'author.json');must(m['jei']['sha256']==fixture['sha256'] and m['jei']['version']==fixture['version'],'JEI author release')
    must(s['chatScales']==[0,0,.5,1] and len(s['foreground'])==5 and sha(o.screens/'screen-client.log')==s['logSHA256'],'Light GUI and matrix')
    limit=s['limitTest']
    must(limit['syntheticHolderCount']==65537 and limit['clientSnapshots'][0]>0 and limit['clientSnapshots'][-2:]==[0,limit['clientSnapshots'][0]],'Oversized snapshot recovery')
    routes=(o.routes/'routes.txt').read_text('utf8')
    must(len(routes.splitlines())==6 and routes.count('damageEntities partChecks=2 parentReads=1')==2,'Combat bytecode contracts')
    for side,jars in m['matrix'].items():
        folder=o.mixed/'instance'/side/'mods'
        must(all(sha(folder/name,'sha512')==v for name,v in jars.items()),'Changed inputs on '+side)
    for name,v in m['plugins'].items():must(sha(o.mixed/'instance/server/plugins'/name,'sha512')==v,name)
    must(len(m['runs'])==2 and m['runs'][0]['bags']==m['runs'][1]['bags']==m['runs'][1]['restoredBags'],'Saved inventories')
    for run in m['runs']:
        must('post=1 dropStats=0' in run['review'],'Event review')
        for row in run['players'].values():
            must(row['gpu'] and row['search']['match']=='minecraft:iron_block' and row['recipe']['inputSlots']==9 and row['chest']['ironBlocks']==1,'UI observations')
    for row in m['runs'][0]['players'].values():
        must(row['crafted']['ingots']==9 and row['transfer']['gridIron']==9 and 'filled=true ingots=9 blocks=0' in row['serverGrid'],'Authoritative transfer')
    for n,v in m['logs'].items():must(sha(o.mixed/n)==v,n)
    after=read(o.survey/'after-fabric.json');before=read(o.survey/'before-fabric.json');name=next(n for n in after if n.startswith('022-jei-'))
    must(len(before[name]['missing'])==13 and not after[name]['missing'] and not after[name]['descriptor'] and after[name]['profile']=='bundled-fabric-api','JEI ABI')
    must(all(g['files']==50 and not g['newUnexplainedGaps'] for g in corpus['groups'].values()),'Fixed cohort')
    with tempfile.TemporaryDirectory(dir=o.dist.parent) as tmp:
        temp=Path(tmp);ev=temp/'evidence';ev.mkdir()
        for source,dest in [(o.mixed/'result.json','mixed-jei.json'),(o.screens/'result.json','light-screens.json'),(o.ci/'vanilla/result.json','vanilla.json'),(o.survey/'result.json','static-comparison.json'),(HERE/'author.json','author.json'),(o.routes/'routes.txt','multipart-routes.txt'),(o.adapters/'result.json','rebuilt-adapters.json')]:shutil.copy2(source,ev/dest)
        write(ev/'jei-preflight.json',dict(jar=name,before=before[name],after=after[name]));write(ev/'top20.json',rankings(o.survey))
        for f in o.mixed.glob('*.png'):shutil.copy2(f,ev/f.name)
        for phase in ('fresh','restart'):
            lines=(o.mixed/(phase+'.log')).read_text('utf8',errors='replace').splitlines()
            (ev/(phase+'-server-checks.txt')).write_text('\n'.join(l for l in lines if any(k in l for k in ['U51 GRID','U51 REVIEW','U51_RESTORED_CHEST','U51_CHEST','Selected bundled Fabric API']))+'\n','utf8')
        lines=(o.screens/'screen-client.log').read_text('utf8',errors='replace').splitlines()
        (ev/'light-render-checks.txt').write_text('\n'.join(l for l in lines if 'U51 FOREGROUND' in l or 'U51 CHAT MATRIX' in l or 'U51 LIMIT RECIPES' in l)+'\n','utf8')
        bundle=temp/f'Unity-{VERSION}-MC26.2-Standalone.zip';archive_hash=package_single.build(engine,o.mixed,bundle)
        subprocess.run([sys.executable,'-X','utf8',HERE.parent/'review34/unpacked.py','--archive',bundle,'--out',o.unpacked,'--bundle',o.bundle,'--eula',o.eula],check=True)
        smoke=read(o.unpacked/'result.json');must(smoke['engineSHA256']==h and smoke['archiveSHA256']==archive_hash and smoke['restartCount']==1,'Extracted release')
        shutil.copy2(o.unpacked/'result.json',ev/'unpacked.json')
        write(ev/'verified.json',dict(version=VERSION,minecraft='26.2',loaderSHA256=h,independentBuildSHA256=sha(o.ci/'dist'/engine.name),standaloneSHA256=archive_hash,files={p.name:sha(p) for p in sorted(ev.iterdir())}))
        artifact=temp/f'Unity-{VERSION}-Evidence.zip'
        with zipfile.ZipFile(artifact,'w') as z:
            for p in sorted(ev.iterdir()):z.writestr(zipfile.ZipInfo(p.name),p.read_bytes(),compress_type=zipfile.ZIP_DEFLATED)
        with zipfile.ZipFile(artifact) as z:
            must(z.testzip() is None and all(hashlib.sha256(z.read(n)).hexdigest()==v for n,v in read(ev/'verified.json')['files'].items()),'Evidence integrity')
        dest=ROOT/'versions'/VERSION;dest.mkdir(parents=True,exist_ok=True)
        for p in (engine,bundle,artifact):shutil.copy2(p,dest/p.name)
        (dest/'SHA256SUMS').write_text(''.join(sha(dest/p.name)+'  '+p.name+'\n' for p in (engine,bundle,artifact)),'utf8')
        with zipfile.ZipFile(bundle) as z:z.extractall(ROOT/'发行版'/VERSION)
        shutil.copytree(ev,ROOT/'evidence'/VERSION,dirs_exist_ok=True)
        print((dest/'SHA256SUMS').read_text('utf8'))
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for key in ('dist','mixed','ci','survey','screens','routes','adapters','bundle','eula','unpacked'):p.add_argument('--'+key,type=lambda v:Path(v).resolve(),required=True)
    run(p.parse_args())
