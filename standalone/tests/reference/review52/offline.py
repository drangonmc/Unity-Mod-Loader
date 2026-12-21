import argparse,hashlib,io,json,os,shutil,subprocess,zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
def test(o):
    out=o.out;out.mkdir();classes=out/'classes';classes.mkdir()
    profile=out/'profiles';profile.mkdir();fixture=out/'fixture';fixture.mkdir()
    # Only the existing class's missing zero-argument method is referenced in this fixture.
    java=fixture/'Want.java';java.write_text('package check52; public class Want {public static Object received(){return net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.getReceived();}}','utf8')
    libs=[o.cache/'client-home/versions/26.2/26.2.jar',*sorted((o.cache/'client-home/libraries').rglob('*.jar'))]
    originals=[]
    with zipfile.ZipFile(o.api) as z:
        for n in z.namelist():
            if n.startswith('META-INF/jars/') and n.endswith('.jar'):
                f=fixture/Path(n).name;f.write_bytes(z.read(n));originals.append(f)
    def cp(files):return os.pathsep.join(map(str,files))
    subprocess.run(['javac','--release','25','-proc:none','-cp',cp([*originals,o.engine,*libs]),'-d',fixture,java],check=True)
    want=(fixture/'check52/Want.class').read_bytes()
    def archive(id,dep=None,key='depends',code=False,inner=None,version='1'):
        blob=io.BytesIO();doc=dict(schemaVersion=1,id=id,version=version)
        if dep:doc[key]={dep:'*'}
        if inner:doc['jars']=[{'file':'META-INF/jars/child.jar'}]
        with zipfile.ZipFile(blob,'w') as z:
            z.writestr('fabric.mod.json',json.dumps(doc))
            if code:z.writestr('check52/Want.class',want)
            if inner:z.writestr('META-INF/jars/child.jar',inner)
        return blob.getvalue()
    for name in ('member','legacy','suggests','recommends','nested','higher','light','conflict'):
        case=profile/name;case.mkdir()
        if name in ('nested','higher'):
            data=archive('probe52',inner=archive('child52','fabric-api',code=True))
            if name=='higher':(case/'child.jar').write_bytes(archive('child52',version='2'))
        else:data=archive('probe52','fabric' if name=='legacy' else 'fabric-api',name if name in ('suggests','recommends') else 'depends',name!='light')
        (case/'probe.jar').write_bytes(data)
        if name=='conflict':shutil.copy2(next(o.sdk.glob('fabric-api-base-*.jar')),case)
    sdk=[o.sdk/'neo-loader.jar',o.sdk/'neo-bus.jar',o.sdk/'dist.jar']
    paths=cp([classes,o.engine,*libs])
    subprocess.run(['javac','--release','25','-proc:none','-cp',cp([*sdk,o.engine,*libs]),'-d',classes,HERE/'Profiles.java',HERE/'AuthorScan.java'],check=True)
    result=subprocess.run(['java','-cp',paths,'qa.unity52.offline.Profiles',profile],stdout=subprocess.PIPE,stderr=subprocess.STDOUT)
    (out/'profiles.txt').write_bytes(result.stdout);result.check_returncode()
    files=[next((o.corpus/'neoforge').glob(n)) for n in ('019-jei-*.jar','023-voicechat-*.jar','025-Jade-*.jar')]
    scans={}
    for mode,jars in [('upstream',sdk),('unity',[o.engine])]:
        data=subprocess.check_output(['java','-cp',cp([classes,*jars,o.engine,*libs]),'AuthorScan',mode,*files]);scans[mode]=data
        (out/(mode+'-scan.txt')).write_bytes(data)
    assert scans['upstream']==scans['unity']
    jei=files[0];extra=[]
    with zipfile.ZipFile(jei) as z:
        for n in z.namelist():
            if n.startswith('META-INF/jarjar/') and n.endswith('.jar'):
                child=fixture/Path(n).name;child.write_bytes(z.read(n));extra.append(child)
    runtime=cp([classes,jei,*extra,o.engine,*libs])
    subprocess.run(['javac','--release','25','-proc:none','-cp',runtime,'-d',classes,HERE/'JeiDiscovery.java',HERE/'DiscoveryDomain.java'],check=True)
    probe=fixture/'discovery-probe.jar'
    with zipfile.ZipFile(probe,'w') as z:z.write(classes/'JeiDiscovery.class','JeiDiscovery.class')
    discovery=subprocess.run(['java','-cp',cp([classes,o.engine]),'mc.unity.bootstrap.DiscoveryDomain',libs[0],jei,o.engine,probe,jei,*extra,*libs],cwd=out,stdout=subprocess.PIPE,stderr=subprocess.STDOUT)
    (out/'jei-finder.txt').write_bytes(discovery.stdout);discovery.check_returncode()
    (out/'result.json').write_text(json.dumps(dict(engine=hashlib.sha256(o.engine.read_bytes()).hexdigest(),profiles=8,archives={f.name:hashlib.sha256(f.read_bytes()).hexdigest() for f in files},scan=scans['unity'].decode().splitlines()),indent=2),'utf8')
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('engine','cache','sdk','corpus','out','api'):p.add_argument('--'+k,required=True,type=lambda x:Path(x).resolve())
    test(p.parse_args())

