"""Package 0.4.6 only when the vanilla, mixed, render, peer and independent-build receipts agree."""
import argparse, hashlib, json, shutil, subprocess, sys, zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
ROOT=HERE.parents[3]
V='0.4.6-Beta'
sys.path[:0]=[str(ROOT/'tools'),str(HERE.parent/'review41')]
from package_single import build
from ranking import rankings

def read(file):return json.loads(file.read_bytes())
def write(file,obj):file.write_text(json.dumps(obj,ensure_ascii=False,indent=2)+'\n','utf8')
def digest(file,alg='sha256'):
    with file.open('rb') as stream:return hashlib.file_digest(stream,alg).hexdigest()

def promote(o):
    name=f'unity-loader-{V}.jar';engine=o.dist/name;h=digest(engine)
    assert digest(o.ci/'dist'/name)==h
    full=read(o.mixed/'result.json');light=read(o.light/'result.json');stock=read(o.ci/'vanilla/result.json')
    required=read(o.required/'result.json');peers=read(o.peers/'result.json');old=read(o.old/'result.json');survey=read(o.survey/'result.json')
    assert all(row['engine']==h for row in (full,light,stock,required,peers)) and survey['after']==h and survey['before']==old['engine']
    assert old['cases']['bare']['stockRejected'] and required['cases']['required']['stockRejected']
    assert set(stock['cases'])=={'bare','plugin','servermod','emptyRequest'}
    assert stock['verifiedOfficialClasspathEntries']>1 and stock['clientSHA1']==old['clientSHA1']==peers['officialClientSHA1']
    assert all(row['joined'] and row['receivedBeforeAndAfterReload'] and row['stockMain']=='net.minecraft.client.main.Main' for row in stock['cases'].values())
    assert [(r['stock'],r['unity']) for r in peers['samples']]==[(0,0),(0,1),(0,1)]
    assert full['runs'][0]['bags']==full['runs'][1]['restoredBags'] and full['runs'][1]['disconnected']==[0,0]
    for phase,row in zip(('fresh','restart'),full['runs'],strict=True):
        assert 'U46 CORE verified' in row['review46']['core'] and 'CACHE CLEAN' in row['review46']['cache']
        assert f"empty={str(phase=='fresh').lower()}" in row['review46']['tags']
        for who in ('VolumeA','VolumeB'):
            assert (o.mixed/(phase+who+'-client.log')).read_text('utf8',errors='replace').count('U46 CLIENT STOPPING')==1
    assert 'empty=false' in full['runs'][0]['review46']['reloadedTags']
    mouse=read(HERE/'mouse.json');assert any(r['sha512']==mouse['sha512'] and r['platform']=='forge' for r in light['originals'])
    for who in ('VolumeA','VolumeB'):
        assert digest(o.light/'instance'/who/'mods'/mouse['file'],'sha512')==mouse['sha512']
    assert light['runs'][1]['restoredChest']==light['runs'][0]['chest']==12 and light['runs'][1]['chest']==10 and light['runs'][1]['restoredBags']==light['runs'][0]['bags']
    for row in light['runs']:
        for who in ('VolumeA','VolumeB'):
            color=row['worldTints'][who]
            assert min(color['magentaPixels'],color['greenPixels'])>1400 and set(color['nativeRendererReturns'])=={'ffff0080','ff00ff20'}
            assert 'draws=0, post=0' in row[who]['screenCases']
    for folder,receipt in [(o.mixed,full),(o.light,light)]:
        for n,sha in receipt['logs'].items():assert digest(folder/n)==sha
    for side,members in full['matrix'].items():
        for n,sha in {**members,full['original']['file']:full['original']['sha512']}.items():assert digest(o.mixed/'instance'/side/'mods'/n,'sha512')==sha
    for n,sha in full['plugins'].items():assert digest(o.mixed/'instance/server/plugins'/n,'sha512')==sha
    assert all(g['files']==50 and not g['newUnexplainedGaps'] for g in survey['groups'].values())
    assert 'PASS optional recipe offer' in o.offline.read_text('utf8') and 'stray resource mixin absent' in o.offline.read_text('utf8')
    evidence=ROOT/'evidence'/V;evidence.mkdir(parents=True,exist_ok=True);dest=ROOT/'versions'/V;dest.mkdir(parents=True,exist_ok=True)
    for source,target in [(o.mixed/'result.json','mixed.json'),(o.light/'result.json','light.json'),(o.peers/'result.json','recipient-counts.json'),(o.old/'result.json','vanilla-before.json'),
                          (o.ci/'vanilla/result.json','vanilla-after.json'),(o.required/'result.json','required-content.json'),(o.survey/'result.json','static-comparison.json'),
                          (o.offline,'abi-checks.txt'),(HERE/'mouse.json','forge-mouse-original.json')]:
        shutil.copy2(source,evidence/target)
    for folder in (o.light,o.mixed):
        for png in folder.glob('*.png'):shutil.copy2(png,evidence/png.name)
    write(evidence/'top20.json',rankings(o.survey))
    def selected(name):
        return any(k in name.lower() for k in ('-jei-','-collective-','-balm-','-jade-','-puzzleslib-','-mousetweaks-'))
    projects={}
    for platform in survey['groups']:
        previous=read(o.survey/f'before-{platform}.json');current=read(o.survey/f'after-{platform}.json')
        projects[platform]={n:{'before':len(previous[n]['missing']),'after':len(row['missing']),'remaining':row['missing'],'descriptor':row['descriptor']} for n,row in current.items() if selected(n)}
    write(evidence/'named-samples.json',projects)
    milestone={}
    for family in ('BiomeModifier','RegisterParticleProvidersEvent','MobEffectEvent','PartEntity'):
        grouped={}
        for platform in survey['groups']:
            rows=read(o.survey/f'after-{platform}.json')
            grouped[platform]={name:[sym for sym in row['missing'] if family in sym] for name,row in rows.items() if any(family in sym for sym in row['missing'])}
        milestone[family]=grouped
    write(evidence/'0.5.0-corpus-baseline.json',milestone)
    modeLogs={mode:{'serverSHA256':digest(o.ci/'vanilla'/mode/'dedicated.log'),'stockClientLogSHA256':digest(o.ci/'vanilla'/mode/'client/logs/latest.log')} for mode in stock['cases']}
    write(evidence/'vanilla-log-hashes.json',modeLogs)
    shutil.copy2(engine,dest/name);archive=dest/f'Unity-{V}-MC26.2-Standalone.zip';archive_hash=build(engine,o.mixed,archive)
    subprocess.run([sys.executable,'-X','utf8',HERE.parent/'review34/unpacked.py','--archive',archive,'--out',o.unpacked,'--bundle',o.bundle,'--eula',o.eula],check=True)
    smoke=read(o.unpacked/'result.json');assert smoke['archiveSHA256']==archive_hash and smoke['engineSHA256']==h
    subprocess.run(['cmd.exe','/d','/c','Unity-Diagnostics.cmd'],cwd=o.unpacked/'extracted',check=True)
    assert V in (o.unpacked/'extracted/standalone-instance/unity-diagnostics.txt').read_text('utf8')
    write(evidence/'unpacked.json',smoke)
    write(evidence/'verified.json',dict(version=V,minecraft='26.2',loaderSHA256=h,standaloneSHA256=archive_hash,independentServerSdkSHA256=digest(o.ci/'dist'/name),
            files={f.name:digest(f) for f in sorted(evidence.iterdir()) if f.name!='verified.json'}))
    artifact=dest/f'Unity-{V}-Evidence.zip'
    with zipfile.ZipFile(artifact,'w') as z:
        for f in sorted(evidence.iterdir()):z.writestr(zipfile.ZipInfo(f.name),f.read_bytes(),compress_type=zipfile.ZIP_DEFLATED)
    with zipfile.ZipFile(artifact) as z:
        assert z.testzip() is None
        for n,sha in read(evidence/'verified.json')['files'].items():assert hashlib.sha256(z.read(n)).hexdigest()==sha
    delivery=ROOT/'发行版'/V;delivery.mkdir(parents=True,exist_ok=True)
    with zipfile.ZipFile(archive) as z:
        z.extractall(delivery);assert all(z.read(n)==(delivery/n).read_bytes() for n in z.namelist() if not n.endswith('/'))
    assert list(delivery.rglob('*.jar'))==[delivery/name]
    sums=''.join(digest(f)+'  '+f.name+'\n' for f in (dest/name,archive,artifact));(dest/'SHA256SUMS').write_text(sums,'utf8');print(sums)
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for name in ('dist','ci','old','required','peers','mixed','light','survey','offline','unpacked','bundle','eula'):
        p.add_argument('--'+name,type=lambda v:Path(v).resolve(),required=True)
    promote(p.parse_args())

