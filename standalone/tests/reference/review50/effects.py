import argparse,importlib.util,json,shutil,sys
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path.insert(0,str(HERE.parents[1]))
import acceptance
def test(o):
    o.out.mkdir();game=o.out/'server';game.mkdir();(game/'mods').mkdir()
    spec=importlib.util.spec_from_file_location('fixture',HERE.parent/'review30/run.py');maker=importlib.util.module_from_spec(spec);spec.loader.exec_module(maker);maker.HERE=HERE
    cp=[o.sdk/n for n in ('neo.jar','neo-loader.jar','neo-bus.jar','dist.jar')]+[o.cache/'versions/26.2/server-26.2.jar',*sorted((o.cache/'libraries').rglob('*.jar'))]
    maker.fixture('EffectChecks.java',cp,'META-INF/neoforge.mods.toml','modLoader="javafml"\nloaderVersion="[4,)"\nlicense="MIT"\n[[mods]]\nmodId="unity50effects"\nversion="1"\n',game/'mods/effect-check.jar')
    shutil.copy2(o.eula,game/'eula.txt')
    (game/'server.properties').write_text('server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nlevel-type=minecraft:flat\nview-distance=2\nsimulation-distance=2\ngenerate-structures=false\n')
    bundle=o.cache/'mojang-server-26.2.jar';acceptance.EVIDENCE=o.out
    cmd=['java','-Xmx1400m','-XX:ActiveProcessorCount=2','-Dstdout.encoding=UTF-8','-Dstderr.encoding=UTF-8','-jar',str(o.engine),'--server-jar',str(bundle),'--runtime-dir',str(o.cache),'nogui']
    sv=acceptance.Server(game,'effects',o.engine,bundle,o.cache,cmd)
    try:
        sv.expect('Standalone ready',180)
        line=sv.send('unity50effects','U50 EFFECTS application denied; expiry cancelled then resumed',20)
    finally:sv.close()
    (o.out/'result.json').write_text(json.dumps({'engine':acceptance.digest(o.engine),'observation':line.strip(),'logSHA256':acceptance.digest(o.out/'effects.log')},indent=2),'utf8')
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('out','sdk','eula','cache','engine'):p.add_argument('--'+k,type=lambda v:Path(v).resolve(),required=True)
    test(p.parse_args())
