"""Rebuild every changed, pinned adapter from source or the verified upstream SDK, without editing the shipped copies."""
import argparse,hashlib,json,os,subprocess,sys,tempfile,zipfile
from pathlib import Path
ROOT=Path(__file__).resolve().parents[4]
def test(o):
    lib=ROOT/'standalone/lib';o.out.mkdir();results={}
    with tempfile.TemporaryDirectory(dir=o.out) as tmp:
        cache=Path(tmp)
        for file in [o.cache/'versions/26.2/server-26.2.jar',*sorted((o.cache/'libraries').rglob('*.jar'))]:
            target=cache/file.relative_to(o.cache);target.parent.mkdir(parents=True,exist_ok=True);os.link(file,target)
        samples=cache/'samples';samples.mkdir()
        with zipfile.ZipFile(o.umbrella) as api:
            for row in [*json.loads((ROOT/'standalone/ecology-modules.json').read_bytes()),*json.loads((ROOT/'standalone/beta-gameplay.json').read_bytes())['fabricModules']]:
                data=api.read(row['member']);assert hashlib.sha512(data).hexdigest()==row['sha512'];(samples/row['filename']).write_bytes(data)
        inputs=[('client-command','unity-fabric-client-command-26.2.jar',[o.umbrella]),('client-surface','unity-fabric-client-surface-26.2.jar',[o.umbrella,o.loader_sdk if o.loader_sdk else o.sdk/'fabric-loader.jar']),
                ('neo-transfer','unity-neo-transfer-26.2.0.93.jar',[o.sdk/'neo.jar',o.neo_sources]),
                ('client14','unity-client-api-0.3.1.jar',[o.engine,o.cache/'client-home']),
                ('ecology','unity-biome-adapter-0.2.3.jar',[o.engine,cache]),('transfer','unity-transfer-adapter-0.2.3.jar',[o.engine,cache])]
        if getattr(o,"forge_sources",None):
            inputs.extend([('forge-fluid','unity-forge-fluid-65.1.5.jar',[o.sdk/'forge.jar',o.forge_sources]),
                ('fabric-version','unity-fabric-version-0.19.5.jar',[o.loader_sdk])])
        for module,name,args in inputs:
            dest=cache/name
            subprocess.run([sys.executable,ROOT/'standalone/adapters'/module/'build.py',*args,dest],cwd=ROOT,check=True)
            built=dest.read_bytes();assert built==(lib/name).read_bytes(),name
            results[name]=hashlib.sha256(built).hexdigest()
    (o.out/'result.json').write_text(json.dumps({'loaderSHA256':hashlib.sha256(o.engine.read_bytes()).hexdigest(),'byteIdentical':results},indent=2),'utf8')
if __name__=='__main__':
    p=argparse.ArgumentParser();p.add_argument('--loader-sdk',type=lambda v:Path(v).resolve())
    for key in ('sdk','neo-sources','cache','umbrella','engine','out'):p.add_argument('--'+key,type=lambda v:Path(v).resolve(),required=True)
    p.add_argument('--forge-sources',type=lambda v:Path(v).resolve());test(p.parse_args())
