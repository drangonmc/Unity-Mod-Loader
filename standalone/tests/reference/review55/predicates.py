import argparse,hashlib,json,os,subprocess,zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
def run(o):
    o.out.mkdir();cp=os.pathsep.join(map(str,[o.out,o.engine,o.cache/'versions/26.2/server-26.2.jar',*sorted((o.cache/'libraries').rglob('*.jar'))]))
    subprocess.run(['javac','--release','25','-proc:none','-cp',cp,'-d',o.out,HERE/'PredicateCheck.java'],check=True)
    fixtures=[]
    # Use a test module with genuine missing light-profile member references, independently of any author name.
    with zipfile.ZipFile(o.probe) as src:
        for idx,condition in enumerate(['<0.100.0','>=0.161.0']):
            target=o.out/f'range{idx}.jar'
            with zipfile.ZipFile(target,'w') as dst:
                for name in src.namelist():
                    data=src.read(name)
                    if name=='fabric.mod.json':
                        doc=json.loads(data);doc['breaks']={'fabric-api':condition};data=json.dumps(doc).encode()
                    dst.writestr(name,data)
            fixtures.append(target)
    log=subprocess.check_output(['java','-cp',cp,'mc.unity.adapter.fabric.PredicateCheck',*map(str,fixtures)],text=True)
    (o.out/'result.json').write_text(json.dumps(dict(engine=hashlib.sha256(o.engine.read_bytes()).hexdigest(),cases=14,output=log.strip()),indent=2),'utf8')
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('engine','cache','out','probe'):p.add_argument('--'+k,required=True,type=lambda v:Path(v).resolve())
    run(p.parse_args())
