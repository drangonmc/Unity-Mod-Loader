"""Promote the local 0.5.3 build once its original-jar, restart, ABI and independent-build receipts agree."""
import argparse,hashlib,json,re,shutil,subprocess,sys,tempfile,zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent;ROOT=HERE.parents[3];VERSION='0.5.3-Beta'
sys.path[:0]=[str(ROOT/'tools'),str(HERE.parent/'review41')]
import package_single
from ranking import rankings
def read(path):return json.loads(path.read_bytes())
def write(path,data):path.write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n','utf8')
def sha(path,algorithm='sha256'):
    with path.open('rb') as f:return hashlib.file_digest(f,algorithm).hexdigest()
def must(value,reason):
    if not value:raise ValueError(reason)

def check_serializers(logs):
    def read_registry(path):
        text=path.read_text('utf8',errors='replace')
        rows=re.findall(r'\[Unity registry QA\] (minecraft:recipe_serializer [^\r\n]+)',text)
        hashes=re.findall(r'\[Unity\] Registered content [^\r\n]+ registry ([0-9a-f]{64})',text)
        must(rows and len(set(hashes))==1,'Missing or ambiguous registry receipt in '+path.name)
        return rows,hashes[0]
    def extend(digest,rows):
        for row in rows:
            digest=hashlib.sha256(bytes.fromhex(digest)+(row+'\n').encode()).hexdigest()
        return digest
    report={}
    for phase in ('fresh','restart'):
        common,server=read_registry(logs/(phase+'.log'));report[phase]={}
        for who in ('VolumeA','VolumeB'):
            rows,client=read_registry(logs/(phase+who+'-client.log'));tail=rows[len(common):]
            must(rows[:len(common)]==common and [r.split()[-1] for r in tail]==['jei:jei_shaped','jei:jei_smelting'],'JEI client serializer order')
            must(extend(server,tail)==client and extend(server,list(reversed(tail)))!=client and extend(server,tail[:1])!=client,'Serializer digest replay')
            report[phase][who]=dict(server=server,client=client,sharedRows=len(common),localTail=tail)
    return report

def promote(o):
    engine=o.dist/f'unity-loader-{VERSION}.jar';h=sha(engine)
    m=read(o.mixed/'result.json');overlay=read(o.mixed/'author-clients.json');stock=read(o.ci/'vanilla/result.json')
    survey=read(o.survey/'result.json');offline=read(o.offline/'result.json');rebuilt=read(o.adapters/'result.json')
    must(h==sha(o.ci/'dist'/engine.name)==m['engine']==stock['engine']==survey['after']==offline['engine']==rebuilt['loaderSHA256'],'Build receipts')
    must(len(stock['cases'])==4 and all(v['joined'] and v['receivedBeforeAndAfterReload'] for v in stock['cases'].values()),'Stock client')
    must(all(sha(ROOT/'standalone/lib'/n)==v for n,v in rebuilt['byteIdentical'].items()) and len(rebuilt['byteIdentical'])>=8,'adapter rebuild')
    neo=read(o.survey/'after-neoforge.json');fabric=read(o.survey/'after-fabric.json')
    jei=next(v for n,v in neo.items() if n.startswith('019-jei'));arch=next(v for n,v in fabric.items() if n.startswith('014-architectury'))
    must(all(not x['missing'] and not x['descriptor'] for x in (jei,arch)),'Static sample evidence')
    must(offline['baseline']=='0.19.5' and '207 -> 207' in offline['upstreamSignatureDelta'],'Loader delta')
    must(len(m['runs'])==2 and m['runs'][0]['bags']==m['runs'][1]['restoredBags']==m['runs'][1]['bags'],'Restored inventories')
    fabricRun=read(o.fabric_mixed/'result.json')
    must(fabricRun['engine']==h and fabricRun['jei']['sha256']=='8510fdb58d2eeffb2ff61ba5659ed9d52139426dea9594822032cd4eb997c3d9','Original Fabric JEI')
    fabricScreens=read(o.fabric_mixed/'author-clients.json')
    must(len(fabricRun['runs'])==2 and set(fabricScreens)=={'fresh','restart'},'Fabric JEI cycles')
    first,second=fabricRun['runs']
    must(first['bags']==second['restoredBags']==second['bags'],'Fabric JEI saved inventory')
    for phase in (first,second):
        for player in ('VolumeA','VolumeB'):
            row=phase['players'][player]
            must(row['search']['match']=='minecraft:iron_block' and row['recipe']['inputSlots']==9 and row['chest']['ironBlocks']==1,'Fabric JEI gameplay')
            if phase is first:must(row['transfer']['gridIron']==9 and row['crafted']['ironBlocks']==1 and 'filled=true ingots=9 blocks=0' in row['serverGrid'],'Fabric JEI transfer')
    for name,value in fabricRun['logs'].items():must(sha(o.fabric_mixed/name)==value,'Fabric JEI log '+name)
    author=read(HERE.parent/'review52/authors.json');jeiFile=next(n for n in neo if n.startswith('019-jei'))
    must(offline['nativeJEI'].endswith(' 0 missing') and offline['jeiSHA256']==m['jei']['sha256']==author[jeiFile]['sha256'],'Unmodified NeoForge JEI input')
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
        result=ext
        must('dedicated=1 defaultPermission=true' in result['server53'] and 'imc=2' in result['forge53'],'Events, permissions and IMC')
        must(result['tracking']=={'VolumeA':[1,2,4,1,2,4],'VolumeB':[1,2,3,4]},'Tracked recipients')
        for who in ('VolumeA','VolumeB'):
            must(len(result[who+'53']['stages'])==8 and result[who+'53']['namesAndPassengers'],'Actual frame and riding')

            must('water=ff12bc61' in ext[who] and ext['jade'][who]['controls']>0 and 'U52 JADE displayed ' in overlay[phase][who],'Client contracts')
    must(all(g['files']==50 and not g['newUnexplainedGaps'] for g in survey['groups'].values()),'Frozen corpus')
    with tempfile.TemporaryDirectory(dir=o.dist.parent) as tmp:
        temp=Path(tmp);ev=temp/'evidence';ev.mkdir()
        for path,name in [(o.mixed/'result.json','mixed.json'),(o.fabric_mixed/'result.json','mixed-jei-fabric.json'),(o.mixed/'author-clients.json','jade-overlay.json'),(o.survey/'result.json','static-comparison.json'),(o.ci/'vanilla/result.json','stock-client.json'),
            (o.offline/'result.json','lifecycle-and-baseline.json'),(o.offline/'checks.txt','offline-checks.txt'),(o.offline/'loader-delta.txt','loader-delta.txt'),
            (o.adapters/'result.json','adapter-rebuild.json'),(HERE.parent/'review52/authors.json','authors.json')]:shutil.copy2(path,ev/name)
        for platform in ('fabric','neoforge','forge'):shutil.copy2(o.survey/('after-'+platform+'.json'),ev/('preflight-'+platform+'.json'))
        write(ev/'recipe-serializer-handshake.json',check_serializers(o.mixed))
        write(ev/'top20.json',rankings(o.survey))
        for image in o.mixed.glob('*.png'):shutil.copy2(image,ev/image.name)
        for image in o.fabric_mixed.glob('*.png'):shutil.copy2(image,ev/('fabric-'+image.name))
        for log in o.mixed.glob('*.log'):
            lines=log.read_text('utf8',errors='replace').splitlines()
            (ev/(log.stem+'-checks.txt')).write_text('\n'.join(l for l in lines if 'U53 ' in l or 'U52 ' in l or 'Sent secret to Volume' in l or 'Omitted inactive mixin qa.unity52' in l)+'\n','utf8')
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
    for k in ('dist','mixed','fabric-mixed','ci','survey','offline','adapters','unpacked','eula','bundle'):p.add_argument('--'+k,type=lambda v:Path(v).resolve(),required=True)
    promote(p.parse_args())

