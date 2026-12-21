"""Verify the audited manifests, license bytes and derived client ABI declarations."""
import argparse,hashlib,io,json,subprocess,zipfile
from pathlib import Path
ROOT=Path(__file__).resolve().parents[4]
def sha(b,alg='sha256'):return hashlib.new(alg,b).hexdigest()
def run(o):
    o.out.mkdir();src=ROOT/'standalone'
    with zipfile.ZipFile(o.engine) as runtime,zipfile.ZipFile(src/'lib/unity-fabric-client-surface-26.2.jar') as surface,zipfile.ZipFile(o.sdk/'fabric-loader.jar') as upstream:
        actual=upstream.read('LICENSE_fabric-loader')
        assert runtime.read('META-INF/licenses/unity-fabric-client-surface-26.2.jar/META-INF/LICENSE_fabric-loader')==actual==surface.read('META-INF/LICENSE_fabric-loader')
        for file in ('GPL-3.0.txt','NightConfig-LGPL-3.0.txt','ASM-LICENSE.txt','NeoForge-COMMON-TAGS-LICENSE.txt'):
            assert runtime.read('META-INF/licenses/'+file)==(src/'src/main/resources/META-INF/licenses'/file).read_bytes()
        abi=o.out/'client-parents.tsv'
        subprocess.run(['java',src/'adapters/client14/ClientParents.java',o.engine,o.cache/'client-home/versions/26.2/26.2.jar',abi],check=True)
        assert runtime.read('META-INF/unity/26.2-client-parents.tsv')==abi.read_bytes()
    entries=json.loads((src/'bytecode-libraries.json').read_bytes())
    hashes={sha(f.read_bytes()) for f in (src/'lib').glob('*.jar')}
    assert all(e['sha256'] in hashes for e in entries)
    pack=json.loads((src/'performance-pack.json').read_bytes());count=0
    with zipfile.ZipFile(o.api) as bundle:
        for row in pack['files']:
            if 'member' not in row:continue
            b=bundle.read(row['member']);assert len(b)==row['size'] and sha(b,'sha512')==row['sha512']
            with zipfile.ZipFile(io.BytesIO(b)) as member:assert row['classes']==sum(n.endswith('.class') and not n.endswith('module-info.class') for n in member.namelist())
            count+=1
    overloads=subprocess.check_output(['java',Path(__file__).with_name('ConfigOverloads.java'),o.sdk/'forge.jar',o.engine],text=True)
    (o.out/'forge-overloads.txt').write_text(overloads,'utf8')
    result=dict(engine=sha(o.engine.read_bytes()),loaderLicenseSHA256=sha(actual),verifiedFabricMembers=count,
                verifiedBytecodeLibraries=len(entries),clientAbiSHA256=sha(abi.read_bytes()))
    (o.out/'result.json').write_text(json.dumps(result,indent=2),'utf8');print(result)
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('out','engine','sdk','cache','api'):p.add_argument('--'+k,type=lambda s:Path(s).resolve(),required=True)
    run(p.parse_args())

