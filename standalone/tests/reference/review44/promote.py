"""Promote the exact 26.2 engine after mixed-client runs, static comparison and a second build."""
import argparse
import hashlib
import json
import re
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path

from PIL import Image, ImageChops

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[3]
VERSION = '0.4.4-Beta'
sys.path[:0] = [str(ROOT/'tools'), str(HERE.parent/'review41')]
from package_single import build
from ranking import rankings

def digest(file):
    with file.open('rb') as stream:
        return hashlib.file_digest(stream,'sha256').hexdigest()

def read(path):
    return json.loads(path.read_bytes())

def write(path, value):
    path.write_text(json.dumps(value, indent=2, ensure_ascii=False)+'\n','utf8')

def compare_images(folder, phase, name, bounds):
    with Image.open(folder/f'{phase}-{name}-visible.png') as left, Image.open(folder/f'{phase}-{name}-hidden.png') as right:
        assert left.size == right.size
        x, y, width, height, scale = [bounds[key] for key in ('x','y','width','height','scale')]
        region = (max(0,x*scale),max(0,y*scale),min(left.width,(x+width)*scale),min(left.height,(y+height)*scale))
        before = left.convert('RGB').crop(region)
        after = right.convert('RGB').crop(region)
        counts = ImageChops.difference(before,after).convert('L').histogram()
        changed = sum(counts[10:])/sum(counts)
        assert changed > .05, (phase,name,region,changed)
        return dict(frame=list(left.size), crop=list(region), changedFraction=round(changed,5))

def promote(o):
    name=f'unity-loader-{VERSION}.jar'
    engine=o.dist/name
    sha=digest(engine)
    assert sha==digest(o.independent/name)
    comparison=read(o.survey/'result.json')
    assert comparison['after']==sha
    for group in comparison['groups'].values():
        assert group['files']==50 and not group['newUnexplainedGaps']
    evidence=ROOT/'evidence'/VERSION
    target=ROOT/'versions'/VERSION
    receipts, pictures, observed={}, {}, {}
    old_errors=sorted(set(re.findall(r"Couldn't parse data file '([^']+)'", o.oldlog.read_text('utf8',errors='replace'))))
    assert len(old_errors)==8 and all(x.startswith('tinypipes:') for x in old_errors)
    for label,folder in [('base',o.base),('tiny-redstone',o.plus)]:
        receipt=read(folder/'result.json')
        assert receipt['tiny']==(label=='tiny-redstone') and receipt['engine']==sha and len(receipt['plugins'])==18
        for side, entries in receipt['matrix'].items():
            installed=folder/'instance'/side/'mods'
            for filename, expected in entries.items():
                with (installed/filename).open('rb') as stream:
                    assert hashlib.file_digest(stream,'sha512').hexdigest()==expected, filename
        for filename, expected in receipt['plugins'].items():
            with (folder/'instance/server/plugins'/filename).open('rb') as stream:
                assert hashlib.file_digest(stream,'sha512').hexdigest()==expected, filename
        first,second=receipt['runs']
        assert first['bags']==second['restoredBags'] and first['pipeData']==second['pipeData']
        for filename,expected in {**receipt['pictures'],**receipt['logs']}.items():
            assert digest(folder/filename)==expected
        observed[label]=[]
        pictures[label]={}
        for phase,row in zip(('fresh','restart'),receipt['runs']):
            server=(folder/(phase+'.log')).read_text('utf8',errors='replace')
            assert 'U44 REGION VERIFIED' in server and server.count('U44 CLAIM ')==6
            assert not re.search(r"Couldn't parse data file '|failed handling |UnsupportedCall:|U44 region check failed|CMINBTMojang\.<clinit>",server)
            assert 'Standalone stopped' in server
            for who,seen in row['players'].items():
                pictures[label][phase+'-'+who]=compare_images(folder,phase,who,seen['map'])
                cl=(folder/(phase+who+'-client.log')).read_text('utf8',errors='replace')
                assert 'Applied Forge coremod xaero_togglekeymapping_isdown -> net.minecraft.client.ToggleKeyMapping.isDown()Z' in cl
            observed[label]+=list(dict.fromkeys(l.split('U44 ',1)[1].strip() for l in server.splitlines() if any(k in l for k in ('U44 CLAIM ','U44 DROP ','U44 RECIPES VERIFIED','U44 PIPE DATA '))))
        receipts[label]=receipt
    coldlog=(o.cold/'fresh.log').read_text('utf8',errors='replace')
    properties=(o.cold/'instance/server/server.properties').read_text('utf8')
    assert '<< Empty Schema >>' in coldlog and 'Successfully applied 3 migrations' in coldlog
    assert 'Standalone ready' in coldlog and 'Standalone stopped' in coldlog and 'A single server tick took' not in coldlog
    assert re.search(r'(?m)^max-tick-time=60000$',properties)
    regression=read(o.regression/'result.json')
    assert regression['engine']==sha and len(regression['runs'])==2
    old,new=regression['runs']
    assert old['chest']==new['restoredChest']==12 and new['chest']==10 and old['bags']==new['restoredBags']
    for row in regression['runs']:
        for who in ('VolumeA','VolumeB'):
            player=row[who];chord=player['chord']
            assert chord['chordMain'] and not chord['plainMain'] and not chord['chordSecondary'] and chord['plainSecondary']
            assert 'draws=0, post=0' in player['screenCases'] and 'spectator' in player['spectator']
    physical=read(o.physical/'result.json')
    assert physical['engine']==sha and len(physical['cases'])==6
    for entry in physical['cases']:
        expect=entry['x']==412 or (entry['x']==328 and entry['player']=='VolumeA') or (entry['x']==376 and entry['player']=='VolumeB')
        assert entry['allowed']==expect and entry['hand']==(2 if expect else 3)
        assert entry['block']==('tinypipes:pipe_block' if expect else 'minecraft:air')
    assert 'PASS vanilla/virtual reload ordering' in o.contracts.read_text('utf8')
    evidence.mkdir(parents=True,exist_ok=True);target.mkdir(parents=True,exist_ok=True)
    write(evidence/'registry-and-protection.json',dict(previousTinyErrors=old_errors,runs=observed,rendererPictures=pictures,coldDominionDatabase=True,vanillaWatchdogMs=60000,coldBootLogSHA256=digest(o.cold/'fresh.log'),coldBootMarkers=[l for l in coldlog.splitlines() if any(k in l for k in ('[Dominion] Database connected successfully','<< Empty Schema >>','Successfully applied 3 migrations','Standalone ready','Standalone stopped'))]))
    for label,folder in [('base',o.base),('tiny-redstone',o.plus)]:
        write(evidence/(label+'.json'),receipts[label])
        for image in folder.glob('*.png'):
            shutil.copy2(image,evidence/(label+'-'+image.name))
    for src,dst in [(o.survey/'result.json','static-comparison.json'),(o.regression/'result.json','input-regression.json'),(o.contracts,'resource-contracts.txt'),(HERE/'dominion.json','dominion-original.json'),(HERE/'tinyredstone.json','tinyredstone-original.json')]:
        shutil.copy2(src,evidence/dst)
    candidates=read(HERE.parent/'review43/candidates.json')
    write(evidence/'xaero-original.json',next(m for m in candidates if m['project']=='xaeros-minimap'))
    machine_sources=read(HERE.parent/'review29/originals.json')['machines']
    write(evidence/'tiny-pipes-original.json',next(m for m in machine_sources if m['project']=='tiny-pipes'))
    write(evidence/'physical-claims.json',physical)
    write(evidence/'top20.json',rankings(o.survey))
    shutil.copy2(engine,target/name)
    archive=target/f'Unity-{VERSION}-MC26.2-Standalone.zip'
    sha_zip=build(engine,o.plus,archive)
    subprocess.run([sys.executable,'-X','utf8',HERE.parent/'review34/unpacked.py','--archive',archive,'--out',o.unpacked,'--bundle',o.bundle,'--eula',o.eula],check=True)
    assert read(o.unpacked/'result.json')['archiveSHA256']==sha_zip
    subprocess.run(['cmd.exe','/d','/c','Unity-Diagnostics.cmd'],cwd=o.unpacked/'extracted',check=True)
    diagnostic=o.unpacked/'extracted/standalone-instance/unity-diagnostics.txt'
    assert VERSION in diagnostic.read_text('utf8')
    shutil.copy2(o.unpacked/'result.json',evidence/'unpacked.json')
    write(evidence/'verified.json',dict(version=VERSION,minecraft='26.2',loaderSHA256=sha,archiveSHA256=sha_zip,serverSDKBuild=digest(o.independent/name),offlineDiagnosticSHA256=digest(diagnostic),files={f.name:digest(f) for f in sorted(evidence.iterdir()) if f.name!='verified.json'}))
    artifact=target/f'Unity-{VERSION}-Evidence.zip'
    with zipfile.ZipFile(artifact,'w') as z:
        for f in sorted(evidence.iterdir()):
            z.writestr(zipfile.ZipInfo(f.name),f.read_bytes(),compress_type=zipfile.ZIP_DEFLATED)
    with zipfile.ZipFile(artifact) as z:
        assert z.testzip() is None
        for file,expected in read(evidence/'verified.json')['files'].items():
            assert hashlib.sha256(z.read(file)).hexdigest()==expected
    delivery=ROOT/'发行版'/VERSION
    delivery.mkdir(parents=True,exist_ok=True)
    with zipfile.ZipFile(archive) as z:
        z.extractall(delivery)
        assert all(z.read(n)==(delivery/n).read_bytes() for n in z.namelist() if not n.endswith('/'))
    assert list(delivery.rglob('*.jar'))==[delivery/name]
    (target/'SHA256SUMS').write_text(''.join(digest(f)+'  '+f.name+'\n' for f in (target/name,archive,artifact)),'utf8')
    print((target/'SHA256SUMS').read_text('utf8'))

if __name__=='__main__':
    parser=argparse.ArgumentParser()
    for option in ('dist','independent','survey','base','plus','regression','physical','cold','contracts','oldlog','unpacked','bundle','eula'):
        parser.add_argument('--'+option,required=True,type=lambda v:Path(v).resolve())
    promote(parser.parse_args())
