import argparse,hashlib,json,os,re,shutil,sys,zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path.insert(0,str(HERE.parents[1]))
import acceptance,content
PATTERN='U54 CHUNKS left=1 right=1 cross=0 flame/plains/sharpness=ok'
def run(o):
    base=o.out/'server';base.mkdir(parents=True)
    cache=base/'cache';cache.mkdir()
    with zipfile.ZipFile(o.paper) as z:digest,url,name=z.read('META-INF/download-context').decode().strip().split()
    assert acceptance.digest(o.bundle)==digest
    if o.bundle.drive.lower()==cache.drive.lower():os.link(o.bundle,cache/name)
    else:shutil.copy2(o.bundle,cache/name)
    plugins=base/'plugins';plugins.mkdir();shutil.copy2(o.plugin,plugins/o.plugin.name)
    shutil.copy2(o.eula,base/'eula.txt')
    (base/'server.properties').write_text('server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nlevel-type=minecraft:flat\ngenerate-structures=false\nview-distance=2\nsimulation-distance=2\n')
    acceptance.EVIDENCE=o.out
    phases={}
    attributes=None
    for phase in ('fresh','restart'):
        s=acceptance.Server(base,phase,o.paper,o.bundle,cache,['java','-XX:ActiveProcessorCount=3','-Xmx1800m','-Dstdout.encoding=UTF-8','-jar',str(o.paper),'nogui'])
        try:
            s.expect(r'Done \(',180)
            if phase=='fresh':
                s.send('forceload add -321 360 -320 360')
                for x,num in [('-320.5',1),('-319.5',2)]:
                    content.observed(s,'loaded '+str(-322+num)+' 80 360','READY54_'+str(num),45)
                    s.send(f'summon minecraft:armor_stand {x} 80 360.5 {{NoGravity:1b,UUID:[I;0,0,54,{num}]}}','Summoned')
            line=s.send('resourceentities',PATTERN,40)
            control=(o.unity/(phase+'.log')).read_text('utf8',errors='replace')
            assert PATTERN in line and PATTERN in control
            phases[phase]={'paper':re.search(PATTERN+r' loadedBefore=(true|false)',line)[0],'unity':re.search(PATTERN+r' loadedBefore=(true|false)',control)[0]}
            if phase=='fresh':
                s.send('forceload remove -321 360 -320 360')
                line=s.send('resourcepaper','RESOURCE PAPER pos=',40)
                attributes=re.search(r'RESOURCE PAPER pos=[^\r\n\x1b]+',line)[0].strip()
                assert attributes in control
            s.send('resourcepaper cleanup')
        finally:s.close()
    report=dict(engine=json.loads((o.unity/'inputs.json').read_bytes())['engine'],paperSHA256=acceptance.digest(o.paper),pluginSHA256=acceptance.digest(o.plugin),response=attributes,unity=attributes,chunks=phases)
    (o.out/'result.json').write_text(json.dumps(report,indent=2),'utf8')
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('out','paper','bundle','plugin','unity','eula'):p.add_argument('--'+k,type=lambda s:Path(s).resolve(),required=True)
    run(p.parse_args())
