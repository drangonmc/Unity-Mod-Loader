import argparse,hashlib,io,json,os,subprocess,zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
def check(o):
    o.out.mkdir();mods=o.out/'mods';mods.mkdir();classes=o.out/'classes';classes.mkdir()
    def jar(id,version='1',requires=None,child=None):
        buf=io.BytesIO();meta=dict(schemaVersion=1,id=id,version=version)
        if requires:meta['depends']=requires
        with zipfile.ZipFile(buf,'w') as z:
            if child:
                meta['jars']=[{'file':'META-INF/jars/dep.jar'}];z.writestr('META-INF/jars/dep.jar',child)
            z.writestr('fabric.mod.json',json.dumps(meta))
        return buf.getvalue()
    (mods/'root.jar').write_bytes(jar('root53',child=jar('child53',requires={'fabric-api-base':'>=2.0.0'},child=jar('fabric-api-base','1.0.0'))))
    cp=os.pathsep.join(map(str,[classes,o.engine,o.cache/'versions/26.2/server-26.2.jar',*sorted((o.cache/'libraries').rglob('*.jar'))]))
    subprocess.run(['javac','-proc:none','--release','25','-cp',cp,'-d',classes,HERE/'Offline53.java'],check=True)
    result=subprocess.run(['java','-cp',cp,'qa.unity53.Offline53',mods],stdout=subprocess.PIPE,stderr=subprocess.STDOUT,cwd=o.out)
    (o.out/'checks.txt').write_bytes(result.stdout);result.check_returncode()
    delta=subprocess.check_output(['java',HERE/'LoaderDelta.java',o.previous,o.upstream],text=True)
    (o.out/'loader-delta.txt').write_text(delta,'utf8')
    assert '207 -> 207' in delta and len(delta.strip().splitlines())==1
    client=o.cache/'client-home'
    gamecp=os.pathsep.join(map(str,[classes,o.engine,client/'versions/26.2/26.2.jar',*sorted((client/'libraries').rglob('*.jar'))]))
    subprocess.run(['javac','-proc:none','--release','25','-cp',gamecp,'-d',classes,HERE/'NativeLinks.java'],check=True)
    links=subprocess.check_output(['java','-cp',gamecp,'mc.unity.bootstrap.NativeLinks',o.engine,client,o.jei],text=True).strip()
    hashes={p.name:hashlib.sha256(p.read_bytes()).hexdigest() for p in (o.engine,o.upstream,o.previous)}
    (o.out/'result.json').write_text(json.dumps({'engine':hashlib.sha256(o.engine.read_bytes()).hexdigest(),'baseline':'0.19.5','upstreamSignatureDelta':delta.strip(),'nativeJEI':links,'jeiSHA256':hashlib.sha256(o.jei.read_bytes()).hexdigest(),'hashes':hashes},indent=2),'utf8')
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('engine','out','cache','upstream','previous','jei'):p.add_argument('--'+k,type=lambda v:Path(v).resolve(),required=True)
    check(p.parse_args())

