import argparse,os,subprocess
from pathlib import Path
def run(engine,cache,out):
    out.mkdir();sdk=cache/'client-home/versions/26.2/26.2.jar';server=cache/'versions/26.2/server-26.2.jar'
    cp=os.pathsep.join(map(str,[out,engine,sdk,*sorted((cache/'client-home/libraries').rglob('*.jar'))]))
    subprocess.run(['javac','--release','25','-proc:none','-cp',cp,'-d',out,Path(__file__).with_name('MultipartRoutes.java')],check=True)
    result=subprocess.check_output(['java','-cp',cp,'mc.unity.bootstrap.MultipartRoutes',sdk,server],text=True)
    assert len(result.splitlines())==6
    (out/'routes.txt').write_text(result,'utf8');print(result)
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for key in ('engine','cache','out'):p.add_argument('--'+key,type=lambda x:Path(x).resolve(),required=True)
    o=p.parse_args();run(o.engine,o.cache,o.out)
