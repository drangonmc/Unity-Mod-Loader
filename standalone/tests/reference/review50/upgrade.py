"""Stage the new Fabric baseline while preserving and verifying every unrelated author JAR."""
import argparse, hashlib, io, json, shutil, zipfile
from pathlib import Path

def digest(f):return hashlib.sha512(f.read_bytes()).hexdigest()

def stage(previous,umbrella,out):
    raw=umbrella.read_bytes()
    assert hashlib.sha256(raw).hexdigest()=='e5b858ceb13290c274e31cb888ff5a1a40cb91067e7ffab0b5b775aec51e216a'
    replacements={'fabric-api':(umbrella.name,raw)}
    with zipfile.ZipFile(io.BytesIO(raw)) as bundle:
        for member in json.loads(bundle.read('fabric.mod.json'))['jars']:
            path=member['file'];data=bundle.read(path)
            with zipfile.ZipFile(io.BytesIO(data)) as module:
                meta=json.loads(module.read('fabric.mod.json'));replacements[meta['id']]=(Path(path).name,data)
    old=json.loads((previous/'result.json').read_bytes())
    out.mkdir();matrix={};changes={}
    for side,expected in old['matrix'].items():
        src=previous/'instance'/side;dest=out/'instance'/side;dest.mkdir(parents=True)
        for part in ('config','libraries','defaultconfigs','world','plugins','eula.txt','server.properties','ops.json','permissions.yml') if side=='server' else ('config','options.txt'):
            data=src/part
            if data.is_dir():shutil.copytree(data,dest/part)
            elif data.is_file():shutil.copy2(data,dest/part)
        mods=dest/'mods';mods.mkdir();matrix[side]={};changes[side]={}
        for jar in (src/'mods').glob('*.jar'):
            if jar.name in expected:assert digest(jar)==expected[jar.name]
            with zipfile.ZipFile(jar) as z:
                id=json.loads(z.read('fabric.mod.json'))['id'] if 'fabric.mod.json' in z.namelist() else None
            name=jar.name
            if id in replacements:
                name,data=replacements[id];(mods/name).write_bytes(data);changes[side][jar.name]=name
            else:shutil.copy2(jar,mods/name)
            if jar.name in expected:matrix[side][name]=digest(mods/name)
        assert len(expected)==len(matrix[side]) and umbrella.name in matrix[side]
    old['matrix']=matrix
    (out/'result.json').write_text(json.dumps(old,indent=2),'utf8')
    (out/'upgrade.json').write_text(json.dumps(changes,indent=2),'utf8')

if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('previous','umbrella','out'):p.add_argument('--'+k,type=lambda v:Path(v).resolve(),required=True)
    o=p.parse_args();stage(o.previous,o.umbrella,o.out)

