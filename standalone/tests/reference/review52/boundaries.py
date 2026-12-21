"""Record how far the unmodified ecosystem samples get on a stock dedicated instance."""
import argparse,json,shutil,subprocess,sys,zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent;sys.path.insert(0,str(HERE.parents[1]))
import acceptance
def run(o):
    o.out.mkdir();results={}
    for group,glob in [('neoforge','019-jei-*.jar'),('neoforge','028-ForgeConfigAPIPort-*.jar'),('fabric','014-architectury-*.jar'),('fabric','033-ForgeConfigAPIPort-*.jar')]:
        jar=next((o.corpus/group).glob(glob));instance=o.out/jar.stem;instance.mkdir();(instance/'mods').mkdir()
        shutil.copy2(jar,instance/'mods'/jar.name);shutil.copy2(o.eula,instance/'eula.txt')
        (instance/'server.properties').write_text('server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nlevel-type=minecraft:flat\nview-distance=2\nsimulation-distance=2\ngenerate-structures=false\n')
        acceptance.EVIDENCE=instance;bundle=o.cache/'mojang-server-26.2.jar'
        server=acceptance.Server(instance,'boot',o.engine,bundle,o.cache,['java','-Xmx1200m','-XX:ActiveProcessorCount=2','-Dstdout.encoding=UTF-8','-Dstderr.encoding=UTF-8','-jar',str(o.engine),'--server-jar',str(bundle),'--runtime-dir',str(o.cache),'nogui'])
        server.allowed_exit_codes={0,1}
        try:
            try:server.expect('Standalone ready',130);ready=True
            except RuntimeError:ready=False
        finally:server.close()
        log=(instance/'boot.log').read_text('utf8',errors='replace');reason=[l.strip() for l in log.splitlines() if any(k in l for k in ('Unsupported platform type:', 'Unsupported platform member:', 'Duplicate or reserved mod class','does not satisfy Fabric constraint','Caused by:'))]
        if not ready and not reason:raise AssertionError('Unclassified startup failure: '+jar.name)
        results[jar.name]=dict(ready=ready,sha256=acceptance.digest(jar),detail=reason[:15],logSHA256=acceptance.digest(instance/'boot.log'))
    (o.out/'result.json').write_text(json.dumps(dict(engine=acceptance.digest(o.engine),cases=results),indent=2),'utf8')
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('engine','corpus','cache','eula','out'):p.add_argument('--'+k,type=lambda v:Path(v).resolve(),required=True)
    run(p.parse_args())
