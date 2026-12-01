"""Package the exact independently rebuilt engine after network, restart and regression checks."""
import argparse, hashlib, json, shutil, subprocess, sys, zipfile
from pathlib import Path
from PIL import Image
HERE=Path(__file__).resolve().parent
ROOT=HERE.parents[3]
V='0.4.5-Beta'
sys.path[:0]=[str(ROOT/'tools'),str(HERE.parent/'review41')]
from package_single import build
from ranking import rankings

def read(p):return json.loads(p.read_bytes())
def write(p,v):p.write_text(json.dumps(v,ensure_ascii=False,indent=2)+'\n','utf8')
def digest(p,algorithm='sha256'):
    with p.open('rb') as s:return hashlib.file_digest(s,algorithm).hexdigest()

def promote(o):
    engine=o.dist/f'unity-loader-{V}.jar';h=digest(engine)
    assert h==digest(o.second/engine.name)
    full=read(o.mixed/'result.json');light=read(o.light/'result.json')
    fabric=read(o.fabric/'result.json');survey=read(o.survey/'result.json')
    assert h==full['engine']==light['engine']==fabric['engine']==survey['after']
    assert len(full['plugins'])==18
    regions=read(o.regions/'result.json');light_fabric=read(o.lightfabric/'result.json')
    assert regions['engine']==light_fabric['engine']==h and len(regions['cases'])==6
    for case in regions['cases']:
        assert case['hand']==(2 if case['allowed'] else 3)
        expected=case['x']==412 or (case['x']==328 and case['player']=='VolumeA') or (case['x']==376 and case['player']=='VolumeB')
        assert case['allowed']==expected
    assert light_fabric['mode'].startswith('light') and 'stock=13' in light_fabric['reload']
    first,second=full['runs']
    assert first['network']==[11,14,13] and second['network'][:2]==[13,13] and second['disconnected']==[0,0]
    assert first['bags']==second['restoredBags']
    originals={}
    for side,old in full['matrix'].items():
        members={**old,full['original']['file']:full['original']['sha512']}
        for name,sha in members.items():assert digest(o.mixed/'instance'/side/'mods'/name,'sha512')==sha
        originals[side]=sum(not n.startswith('fabric-api-0.') for n in members)
    for name,sha in full['plugins'].items():assert digest(o.mixed/'instance/server/plugins'/name,'sha512')==sha
    for folder,row in [(o.mixed,full),(o.light,light)]:
        for name,sha in row['logs'].items():assert digest(folder/name)==sha
    for phase,row in zip(('fresh','restart'),full['runs']):
        server=(o.mixed/(phase+'.log')).read_text('utf8',errors='replace')
        assert all(key in server for key in ['U45 BUKKIT','U45 PLAYER TICK','U45 SYNC VolumeA','U45 SYNC VolumeB','Standalone stopped'])
        assert not any(key in server for key in ['failed handling ','UnsupportedCall:',"Couldn't parse data file 'toms_storage:"])
        for who,data in row['players'].items():
            assert data['commands']['net.minecraftforge.client.ClientCommandHandler'] and data['commands']['net.neoforged.neoforge.client.ClientCommandHandler']
            for mode,counts in data['tooltip'].items():
                assert counts[0]>0 and (counts[1]>0)==(mode!='cancelGather') and all((n>0)==(mode=='show') for n in counts[2:])
            client=(o.mixed/(phase+who+'-client.log')).read_text('utf8',errors='replace')
            assert 'U45 CLIENT RECIPE SUBSET ' in client
            with Image.open(o.mixed/f'{phase}-{who}.png') as im:assert im.width>=640 and im.height>=360 and im.convert('L').getextrema()[1]>120
    assert light['runs'][0]['bags']==light['runs'][1]['restoredBags'] and light['runs'][1]['restoredChest']==12
    for row in light['runs']:
        for who in ('VolumeA','VolumeB'):
            player=row[who];key=player['chord']
            assert 'draws=0, post=0' in player['screenCases'] and 'spectator' in player['spectator']
            assert key['chordMain'] and not key['plainMain'] and key['plainSecondary'] and not key['chordSecondary']
    assert '23 shifted draw sites' in o.hud.read_text('utf8')
    assert 'stock=13' in fabric['initial'] and 'stock=13' in fabric['reload']
    for g in survey['groups'].values():assert g['files']==50 and not g['newUnexplainedGaps']
    original=full['original']['file'];before=read(o.before)[original];after=read(o.after)[original]
    assert before['missing'] and not after['missing'] and not after['descriptor']
    proof=ROOT/'evidence'/V;proof.mkdir(parents=True,exist_ok=True)
    dist=ROOT/'versions'/V;dist.mkdir(parents=True,exist_ok=True)
    for src,dst in [(o.mixed/'result.json','mixed.json'),(o.light/'result.json','input-regression.json'),(o.fabric/'result.json','fabric-contracts.json'),
                    (o.hud,'hud-contracts.txt'),(o.survey/'result.json','static-comparison.json'),(HERE/'original.json','tom-original.json'),(o.fawe,'fawe-result.json')]:
        shutil.copy2(src,proof/dst)
    for f in o.mixed.glob('*.png'):shutil.copy2(f,proof/f.name)
    write(proof/'tom-abi.json',dict(file=original,originalSHA512=full['original']['sha512'],before=before,after=after))
    write(proof/'top20.json',rankings(o.survey))
    write(proof/'fabric-light-contracts.json',light_fabric);write(proof/'residence-dominion.json',regions)
    detail=['U45 PLAYER TICK','U45 SYNC','U45 CONDITIONS','U45 BUKKIT','Skipping conditional resource unity45checks:recipe/unknown.json']
    write(proof/'observations.json',{phase: [s.strip() for s in (o.mixed/(phase+'.log')).read_text('utf8',errors='replace').splitlines() if any(t in s for t in detail)] for phase in ('fresh','restart')})
    shutil.copy2(engine,dist/engine.name)
    archive=dist/f'Unity-{V}-MC26.2-Standalone.zip';zsha=build(engine,o.mixed,archive)
    subprocess.run([sys.executable,'-X','utf8',HERE.parent/'review34/unpacked.py','--archive',archive,'--out',o.unpacked,'--bundle',o.bundle,'--eula',o.eula],check=True)
    smoke=read(o.unpacked/'result.json');assert smoke['archiveSHA256']==zsha and smoke['engineSHA256']==h
    subprocess.run(['cmd.exe','/d','/c','Unity-Diagnostics.cmd'],cwd=o.unpacked/'extracted',check=True)
    assert V in (o.unpacked/'extracted/standalone-instance/unity-diagnostics.txt').read_text('utf8')
    write(proof/'unpacked.json',smoke)
    write(proof/'verified.json',dict(version=V,minecraft='26.2',loaderSHA256=h,independentServerSdkSHA256=digest(o.second/engine.name),archiveSHA256=zsha,
        originalMods=originals,plugins=len(full['plugins']),files={f.name:digest(f) for f in sorted(proof.iterdir()) if f.name!='verified.json'}))
    archive_evidence=dist/f'Unity-{V}-Evidence.zip'
    with zipfile.ZipFile(archive_evidence,'w') as z:
        for f in sorted(proof.iterdir()):z.writestr(zipfile.ZipInfo(f.name),f.read_bytes(),compress_type=zipfile.ZIP_DEFLATED)
    with zipfile.ZipFile(archive_evidence) as z:
        assert z.testzip() is None
        for f,sha in read(proof/'verified.json')['files'].items():assert hashlib.sha256(z.read(f)).hexdigest()==sha
    install=ROOT/'发行版'/V;install.mkdir(parents=True,exist_ok=True)
    with zipfile.ZipFile(archive) as z:
        z.extractall(install)
        assert all(z.read(n)==(install/n).read_bytes() for n in z.namelist() if not n.endswith('/'))
    assert list(install.rglob('*.jar'))==[install/engine.name]
    (dist/'SHA256SUMS').write_text(''.join(digest(f)+'  '+f.name+'\n' for f in (dist/engine.name,archive,archive_evidence)),'utf8')
    print((dist/'SHA256SUMS').read_text('utf8'))
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for key in ('dist','second','mixed','light','fabric','survey','hud','before','after','lightfabric','regions','fawe','unpacked','bundle','eula'):
        p.add_argument('--'+key,required=True,type=lambda v:Path(v).resolve())
    promote(p.parse_args())

