"""Exercise the official Fabric API on the accepted mixed-world chest."""
import argparse, json, os, re, shutil, subprocess, sys, zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path.insert(0,str(HERE.parents[1]))
import acceptance
def verify(o):
    out=o.out;out.mkdir();game=out/'server';game.mkdir();libs=out/'fabric-sdk';libs.mkdir()
    src=o.previous/'instance/server'
    for part in ('mods','plugins','libraries','config','world','defaultconfigs','eula.txt','server.properties','ops.json','permissions.yml'):
        q=src/part
        if q.is_dir():shutil.copytree(q,game/part)
        elif q.is_file():shutil.copy2(q,game/part)
    if o.umbrella: umbrella=o.umbrella
    else:umbrella,=(game/'mods').glob('fabric-api-0.*.jar')
    with zipfile.ZipFile(umbrella) as pack:
        for name in pack.namelist():
            if name.startswith("META-INF/jars/") and name.endswith(".jar"):(libs/Path(name).name).write_bytes(pack.read(name))
    if o.umbrella:
        assert not list((game/'mods').glob('fabric-api-0.*.jar'))
        modules=json.loads((HERE.parents[2]/'ecology-modules.json').read_bytes())
        for spec in modules:
            original=libs/spec['filename']
            assert acceptance.digest(original,'sha512')==spec['sha512']
            shutil.copy2(original,game/'mods'/original.name)
    classes=out/'classes';classes.mkdir()
    cp=[*libs.glob('*.jar'),o.loader,o.cache/'client-home/versions/26.2/26.2.jar',*sorted((o.cache/'libraries').rglob('*.jar'))]
    subprocess.run(['javac','-proc:none','--release','25','-cp',os.pathsep.join(map(str,cp)),'-d',classes,HERE/'FabricContracts.java'],check=True)
    with zipfile.ZipFile(game/'mods/unity45fabric-test.jar','w') as jar:
        jar.writestr('fabric.mod.json',json.dumps(dict(schemaVersion=1,id='unity45fabric',version='1',entrypoints={'main':['qa.unity45.fabric.FabricContracts']})))
        for file in classes.rglob('*.class'):jar.write(file,file.relative_to(classes).as_posix())
    prop=game/'server.properties';s=prop.read_text('utf8');assert 'server-ip=127.0.0.1' in s;prop.write_text(re.sub(r'(?m)^server-port=\d+$','server-port=0',s),'utf8')
    bundle=o.cache/'mojang-server-26.2.jar';acceptance.EVIDENCE=out
    os.environ['PAPER_DEFAULT_CENTRAL_REPOSITORY']='https://repo.maven.apache.org/maven2/'
    cmd=['java','-Xmx2g','-XX:ActiveProcessorCount=3','-Dstdout.encoding=UTF-8','-Dstderr.encoding=UTF-8','-jar',str(o.loader),'--server-jar',str(bundle),'--runtime-dir',str(o.cache),'nogui']
    server=acceptance.Server(game,'fabric',o.loader,bundle,o.cache,cmd)
    try:
        server.expect('Standalone ready',180)
        if o.umbrella:
            server.send('forceload add 510 100')
            from content import observed
            observed(server,'loaded 510 82 100','U45_LIGHT_LOOKUP_CHUNK',50)
            server.send('setblock 510 82 100 chest')
            server.send('item replace block 510 82 100 container.0 with emerald 13','Replaced')
        first=server.send('unity45fabric verify','U45 FABRIC OK stock=13 loot=',30)
        server.send('reload','Reloading!',40);server.expect('U45 FABRIC LOOT 2',100)
        second=server.send('unity45fabric verify','U45 FABRIC OK stock=13 loot=',30)
        assert int(second.split('loot=')[-1])>int(first.split('loot=')[-1])
    finally:server.close()
    (out/'result.json').write_text(json.dumps(dict(engine=acceptance.digest(o.loader),fabricApi=umbrella.name,mode='light plus four original ecology modules' if o.umbrella else 'complete',initial=first.strip(),reload=second.strip(),logSHA256=acceptance.digest(out/'fabric.log')),indent=2),'utf8')
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('loader','cache','previous','out'):p.add_argument('--'+k,type=lambda v:Path(v).resolve(),required=True)
    p.add_argument("--umbrella",type=lambda v:Path(v).resolve())
    verify(p.parse_args())
