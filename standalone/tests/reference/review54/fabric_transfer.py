"""Exercise an undeclared public member dependency with and without the original optimized-server mod."""
import argparse,hashlib,io,json,os,shutil,subprocess,sys,threading,zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
def run(o):
    o.out.mkdir()
    classes=o.out/'classes';classes.mkdir();api=[]
    with zipfile.ZipFile(o.umbrella) as z:
        for name in z.namelist():
            if name.startswith('META-INF/jars/') and name.endswith('.jar'):
                path=o.out/Path(name).name;path.write_bytes(z.read(name));api.append(path)
    game=o.cache/'versions/26.2/server-26.2.jar'
    cp=os.pathsep.join(map(str,[*api,o.engine,game,*sorted((o.cache/'libraries').rglob('*.jar'))]))
    subprocess.run(['javac','--release','25','-proc:none','-cp',cp,'-d',classes,HERE/'FabricTransfer.java'],check=True)
    test=o.out/'transfer-probe.jar'
    with zipfile.ZipFile(test,'w') as z:
        z.writestr('fabric.mod.json',json.dumps(dict(id='transferwitness',version='1',schemaVersion=1,entrypoints={'main':['qa.fabric54.FabricTransfer'],'callbacks':['qa.fabric54.FabricTransfer$Contributor']},depends={'minecraft':'26.2','fabricloader':'>=0.19.0'},breaks={'fabric-api':'<0.100.0','fabric-api-base':['<1.0','>=99']},conflicts={'fabric-transfer-api-v1':'<8.0.0'})))
        for file in classes.rglob('*.class'):z.write(file,file.relative_to(classes).as_posix())
    results={}
    for case in ('independent','original','together'):
        base=o.out/case;mods=base/'mods';mods.mkdir(parents=True)
        if case!='original':shutil.copy2(test,mods/test.name)
        if case!='independent':shutil.copy2(o.lithium,mods/o.lithium.name)
        shutil.copy2(o.eula,base/'eula.txt')
        (base/'server.properties').write_text('server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nlevel-type=minecraft:flat\ngenerate-structures=false\nview-distance=2\nsimulation-distance=2\n')
        with (base/'server.log').open('wb') as log:
            p=subprocess.Popen(['java','-XX:ActiveProcessorCount=3','-Xmx1500m','-Dstdout.encoding=UTF-8','-jar',o.engine,'--server-jar',o.cache/'mojang-server-26.2.jar','--runtime-dir',o.cache,'nogui'],cwd=base,stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=subprocess.STDOUT)
            def listen():
                for line in p.stdout:
                    log.write(line)
                    if b'Standalone ready' in line:
                        p.stdin.write(b'stop\n' if case=='original' else b'u54transfer\n');p.stdin.flush()
                    if b'U54 FABRIC lookup/transfer' in line:p.stdin.write(b'stop\n');p.stdin.flush()
            t=threading.Thread(target=listen,daemon=True);t.start()
            try:p.wait(160)
            finally:
                if p.poll() is None:p.kill();p.wait()
                t.join()
        lines=(base/'server.log').read_text('utf8',errors='replace').splitlines()
        results[case]=dict(exit=p.returncode,ready=any('Standalone ready' in x for x in lines),messages=[l[:750] for l in lines if 'U61 FABRIC' in l or 'U54 FABRIC' in l or 'U60 FABRIC' in l or 'Exception in thread' in l or 'Caused by:' in l][-10:])
        (o.out/'result.json').write_text(json.dumps(dict(engine=hashlib.sha256(o.engine.read_bytes()).hexdigest(),authorSHA256=hashlib.sha256(o.lithium.read_bytes()).hexdigest(),cases=results),ensure_ascii=False,indent=2),'utf8')
    assert all(any('U60 FABRIC share and callbacks, metadata=5' in l for l in results[c]['messages']) for c in ('independent','together')),results
    assert results['independent']['exit']==0 and any('remaining=5' in l for l in results['independent']['messages']),results
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('engine','out','cache','umbrella','lithium','eula'):p.add_argument('--'+k,required=True,type=lambda s:Path(s).resolve())
    run(p.parse_args())
