"""Promote the local 0.5.2 build once its original-jar, restart, ABI and independent-build receipts agree."""
import argparse,hashlib,json,shutil,subprocess,sys,tempfile,zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent;ROOT=HERE.parents[3];VERSION='0.5.2-Beta'
sys.path[:0]=[str(ROOT/'tools'),str(HERE.parent/'review41')]
import package_single
from ranking import rankings
def read(path):return json.loads(path.read_bytes())
def write(path,data):path.write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n','utf8')
def sha(path,algorithm='sha256'):
    with path.open('rb') as f:return hashlib.file_digest(f,algorithm).hexdigest()
def must(value,reason):
    if not value:raise ValueError(reason)

def promote(o):
    engine=o.dist/f'unity-loader-{VERSION}.jar';h=sha(engine)
    m=read(o.mixed/'result.json');overlay=read(o.mixed/'author-clients.json');stock=read(o.ci/'vanilla/result.json')
    scan=read(o.scans/'result.json');survey=read(o.survey/'result.json');bounds=read(o.bounds/'result.json');rebuilt=read(o.adapters/'result.json')
    must(h==sha(o.ci/'dist'/engine.name)==m['engine']==stock['engine']==scan['engine']==survey['after']==bounds['engine']==rebuilt['loaderSHA256'],'Receipt mismatch')
    must(len(rebuilt['byteIdentical'])==6 and all(sha(ROOT/'standalone/lib'/n)==digest for n,digest in rebuilt['byteIdentical'].items()),'Adapter rebuild')
    inputs=read(o.inputs/'result.json');preview=read(o.preview/'result.json')
    must(inputs['engine']==preview['engine']==h and inputs['verifiedFabricMembers']==7 and 'U52 PREVIEW' in preview['observation'],'Review and input receipts')
    must('72/72' in (o.inputs/'forge-overloads.txt').read_text('utf8'),'Forge Builder SDK')
    must(len(stock['cases'])==4 and all(v['joined'] and v['receivedBeforeAndAfterReload'] for v in stock['cases'].values()),'Vanilla connection')
    must((o.scans/'upstream-scan.txt').read_bytes()==(o.scans/'unity-scan.txt').read_bytes() and len(scan['archives'])==3,'FML scan data')
    must(scan['profiles']==8 and len([l for l in (o.scans/'profiles.txt').read_text().splitlines() if l.startswith('PASS ')])==8,'Profile cases')
    must(len(m['runs'])==2 and m['runs'][0]['bags']==m['runs'][1]['restoredBags']==m['runs'][1]['bags'],'Restored inventories')
    author=read(HERE/'authors.json')
    for k in ['originalNeoVoice','originalNeoJade']:
        spec=m[k];must(author[spec['file']]['sha256']==spec['sha256'],'Author binary '+k)
    for role,files in m['matrix'].items():
        for name,digest in files.items():must(sha(o.mixed/'instance'/role/'mods'/name,'sha512')==digest,name)
    for name,digest in m['plugins'].items():must(sha(o.mixed/'instance/server/plugins'/name,'sha512')==digest,name)
    for name,digest in m['logs'].items():must(sha(o.mixed/name)==digest,name)
    for phase,row in zip(('fresh','restart'),m['runs'],strict=True):
        ext=row['extension']
        must('scan=file/type/field/method tick=2/1/1 water=ff12bc61' in ext['server'] and 'voicechat.' in ext['server'],'Server contracts')
        must(('FIRST 7 red' if phase=='fresh' else 'SECOND 41 blue') in ext['forgeConfig'],'Forge TOML')
        for who in ('VolumeA','VolumeB'):
            must('water=ff12bc61' in ext[who] and ext['jade'][who]['controls']>0 and 'U52 JADE displayed ' in overlay[phase][who],'Client contracts')
    must(all(g['files']==50 and not g['newUnexplainedGaps'] for g in survey['groups'].values()),'Frozen corpus')
    with tempfile.TemporaryDirectory(dir=o.dist.parent) as tmp:
        temp=Path(tmp);ev=temp/'evidence';ev.mkdir()
        for path,name in [(o.mixed/'result.json','mixed.json'),(o.mixed/'author-clients.json','jade-overlay.json'),(o.survey/'result.json','static-comparison.json'),
            (o.scans/'result.json','author-scan.json'),(o.scans/'upstream-scan.txt','upstream-scan.txt'),(o.scans/'unity-scan.txt','unity-scan.txt'),
            (o.scans/'profiles.txt','fabric-profiles.txt'),(o.scans/'jei-finder.txt','jei-neo-discovery.txt'),(o.bounds/'result.json','original-startup.json'),
            (o.ci/'vanilla/result.json','stock-client.json'),(o.adapters/'result.json','rebuilt-adapters.json'),(HERE/'authors.json','authors.json'),(o.inputs/'result.json','pack-inputs.json'),(o.inputs/'forge-overloads.txt','forge-overloads.txt'),(o.preview/'result.json','preview-level.json')]:shutil.copy2(path,ev/name)
        for platform in ('fabric','neoforge','forge'):shutil.copy2(o.survey/('after-'+platform+'.json'),ev/('preflight-'+platform+'.json'))
        write(ev/'top20.json',rankings(o.survey))
        for image in o.mixed.glob('*.png'):shutil.copy2(image,ev/image.name)
        for log in o.mixed.glob('*.log'):
            lines=log.read_text('utf8',errors='replace').splitlines()
            (ev/(log.stem+'-checks.txt')).write_text('\n'.join(l for l in lines if 'U52 ' in l or 'Sent secret to Volume' in l or 'Omitted inactive mixin qa.unity52' in l)+'\n','utf8')
        archive=temp/f'Unity-{VERSION}-MC26.2-Standalone.zip';archivehash=package_single.build(engine,o.mixed,archive)
        subprocess.run([sys.executable,'-X','utf8',HERE.parent/'review34/unpacked.py','--archive',archive,'--out',o.unpacked,'--bundle',o.bundle,'--eula',o.eula],check=True)
        smoke=read(o.unpacked/'result.json');must(smoke['engineSHA256']==h and smoke['archiveSHA256']==archivehash and smoke['restartCount']==1,'Unpacked release')
        shutil.copy2(o.unpacked/'result.json',ev/'unpacked.json')
        write(ev/'verified.json',dict(version=VERSION,minecraft='26.2',loaderSHA256=h,independentBuildSHA256=sha(o.ci/'dist'/engine.name),standaloneSHA256=archivehash,files={p.name:sha(p) for p in sorted(ev.iterdir())}))
        art=temp/f'Unity-{VERSION}-Evidence.zip'
        with zipfile.ZipFile(art,'w') as z:
            for f in sorted(ev.iterdir()):z.writestr(zipfile.ZipInfo(f.name),f.read_bytes(),compress_type=zipfile.ZIP_DEFLATED)
        with zipfile.ZipFile(art) as z:must(z.testzip() is None and all(hashlib.sha256(z.read(n)).hexdigest()==v for n,v in read(ev/'verified.json')['files'].items()),'Evidence integrity')
        dest=ROOT/'versions'/VERSION;dest.mkdir(parents=True,exist_ok=True)
        for f in (engine,archive,art):shutil.copy2(f,dest/f.name)
        (dest/'SHA256SUMS').write_text(''.join(sha(dest/f.name)+'  '+f.name+'\n' for f in (engine,archive,art)),'utf8')
        with zipfile.ZipFile(archive) as z:z.extractall(ROOT/'发行版'/VERSION)
        shutil.copytree(ev,ROOT/'evidence'/VERSION,dirs_exist_ok=True)
        print((dest/'SHA256SUMS').read_text('utf8'))
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('dist','mixed','ci','survey','scans','bounds','adapters','inputs','preview','unpacked','eula','bundle'):p.add_argument('--'+k,type=lambda v:Path(v).resolve(),required=True)
    promote(p.parse_args())

