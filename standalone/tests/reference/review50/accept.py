"""Reproduce the 0.5.0 acceptance groups in isolated directories using licensed local game inputs."""
import argparse,subprocess,sys
from pathlib import Path
HERE=Path(__file__).resolve().parent
def main(o):
    root=HERE.parents[3];o.work.mkdir(exist_ok=True,parents=True)
    engine=o.dist/'unity-loader-0.5.0-Beta.jar'
    def test(script,label,args):
        with (o.work/(label+'.log')).open('wb') as log:
            subprocess.run([sys.executable,'-X','utf8',script,*[v for k,value in args.items() for v in ('--'+k,str(value))]],cwd=root,stdout=log,stderr=subprocess.STDOUT,check=True)
    if o.group=='mixed':
        test(HERE/'run.py','mixed',dict(dist=o.dist,cache=o.cache,sdk=o.sdk,previous=o.seed,original=o.storage,out=o.work/'mixed'))
    if o.group=='light':
        test(HERE/'light.py','light',dict(dist=o.dist,cache=o.cache,sdk=o.sdk,previous=o.light_seed,kotlin=o.kotlin,eula=o.eula,corpus=o.corpus,umbrella=o.umbrella,out=o.work/'light'))
    if o.group=='stock':
        test(HERE.parent/'review46/vanilla_ci.py','stock',dict(cache=o.cache,sdk=o.sdk,plugin=o.plugin,eula=o.eula,out=o.work/'ci'))
    if o.group=='ecology':
        test(HERE.parent/'review45/fabric.py','ecology',dict(loader=engine,cache=o.cache,previous=o.light_seed,umbrella=o.umbrella,out=o.work/'ecology'))
    if o.group=='offline':
        test(HERE/'data.py','data',dict(engine=engine,cache=o.cache,out=o.work/'data'))
        test(HERE.parent/'review46/offline.py','abi',dict(engine=engine,cache=o.cache,out=o.work/'abi'))
        test(HERE.parent/'review40/corpus_delta.py','survey',dict(before=o.old,after=engine,cache=o.cache,corpus=o.corpus,out=o.work/'survey'))
if __name__=='__main__':
    p=argparse.ArgumentParser();p.add_argument('group',choices=['mixed','light','stock','ecology','offline'])
    for s in ('work','dist','cache','sdk','eula','plugin','seed','storage','light-seed','kotlin','corpus','old','umbrella'):
        p.add_argument('--'+s,type=lambda v:Path(v).resolve())
    main(p.parse_args())
