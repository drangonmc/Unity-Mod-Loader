import argparse, hashlib, json, os, subprocess, zipfile
from pathlib import Path

HERE=Path(__file__).resolve().parent
def run(o):
    o.out.mkdir(parents=True)
    cases=o.out/'cases';runner=o.out/'runner';cases.mkdir();runner.mkdir()
    plugin=o.out/'test-plugin.jar'
    with zipfile.ZipFile(o.engine) as z:
        libs=[]
        for n in z.namelist():
            if n.startswith('META-INF/unity/bukkit/') and n.endswith('.jar'):
                f=o.out/Path(n).name;f.write_bytes(z.read(n));libs.append(f)
    cp=os.pathsep.join(map(str,[runner,*libs,o.engine,o.cache/'versions/26.2/server-26.2.jar',*sorted((o.cache/'libraries').rglob('*.jar'))]))
    for src,dest in [('ResourceCases.java',cases),('ResourceCheck.java',runner),('Detached.java',cases),('DetachedCheck.java',runner)]:
        subprocess.run(['javac','--release','25','-proc:none','-cp',cp,'-d',dest,HERE/src],check=True)
    with zipfile.ZipFile(plugin,'w') as z:
        z.writestr('plugin.yml','name: ResourceWitness\nversion: 1.0\napi-version: "26.2"\nmain: qa.resources.ResourceCases\nsoftdepend: [AbsentProvider]\n')
        for f in cases.rglob('*.class'):
            if not any(name in f.name for name in ('OptionalA','OptionalB','MissingBase')):z.write(f,f.relative_to(cases).as_posix())
    with (o.out/'gc.txt').open('wb') as fp:
        subprocess.run(['java','-Xverify:all','-Xmx192m','-cp',cp,'mc.unity.plugins.DetachedCheck',plugin,'baseline' if o.baseline else 'fixed'],stdout=fp,stderr=subprocess.STDOUT,timeout=12,check=True)
    with (o.out/'checks.txt').open('wb') as fp:
        r=subprocess.run(['java','-Xverify:all','-Xmx192m','-cp',cp,'mc.unity.plugins.ResourceCheck',plugin],stdout=fp,stderr=subprocess.STDOUT,timeout=45)
    if o.baseline:
        assert r.returncode!=0 and 'Could not resolve class ResourceCases$OptionalA' in (o.out/'checks.txt').read_text(errors='replace')
    else:r.check_returncode()
    (o.out/'result.json').write_text(json.dumps({'engine':hashlib.sha256(o.engine.read_bytes()).hexdigest(),'gc':(o.out/'gc.txt').read_text().splitlines(),'checks':(o.out/'checks.txt').read_text(errors='replace').splitlines()},indent=2),'utf8')
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('out','engine','cache'):p.add_argument('--'+k,type=lambda s:Path(s).resolve(),required=True)
    p.add_argument('--baseline',action='store_true');run(p.parse_args())
