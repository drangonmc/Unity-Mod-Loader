import argparse,hashlib,json,os,re,shutil,subprocess,threading,zipfile
from pathlib import Path
def run(o):
    o.out.mkdir()
    with zipfile.ZipFile(o.paper) as z:context=z.read('META-INF/download-context').decode().strip().split()
    code,file=context[0],context[-1]
    assert hashlib.sha256(o.bundle.read_bytes()).hexdigest()==code
    cache=o.out/'cache';cache.mkdir();os.link(o.bundle,cache/file)
    plugins=o.out/'plugins';plugins.mkdir();shutil.copy2(o.plugin,plugins/o.plugin.name)
    shutil.copy2(o.eula,o.out/'eula.txt')
    (o.out/'server.properties').write_text('server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nlevel-type=minecraft:flat\nview-distance=2\nsimulation-distance=2\ngenerate-structures=false\n')
    with (o.out/'server.log').open('wb') as log:
        p=subprocess.Popen(['java','-XX:ActiveProcessorCount=3','-Xmx1700m','-jar',str(o.paper),'nogui'],cwd=o.out,stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=subprocess.STDOUT)
        def listen():
            for l in p.stdout:
                log.write(l)
                if b'Done (' in l:p.stdin.write(b'resourcepaper\n');p.stdin.flush()
                if b'RESOURCE PAPER pos=' in l:p.stdin.write(b'resourcepaper cleanup\nstop\n');p.stdin.flush()
        t=threading.Thread(target=listen,daemon=True);t.start()
        try:p.wait(240)
        finally:
            if p.poll() is None:p.kill();p.wait()
            t.join()
    def response(f):
        hits=re.findall(r'RESOURCE PAPER pos=[^\r\n\x1b]+',f.read_text('utf8',errors='replace'));assert hits,f;return hits[0].strip()
    actual=response(o.out/'server.log')
    unity=response(o.unity/'fresh.log')
    assert actual==unity and p.returncode==0,(actual,unity,p.returncode)
    (o.out/'result.json').write_text(json.dumps(dict(response=actual,unity=unity,engine=json.loads((o.unity/'inputs.json').read_bytes())['engine'],paperSHA256=hashlib.sha256(o.paper.read_bytes()).hexdigest(),pluginSHA256=hashlib.sha256(o.plugin.read_bytes()).hexdigest()),indent=2),'utf8')
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('out','paper','bundle','plugin','unity','eula'):p.add_argument('--'+k,type=lambda x:Path(x).resolve(),required=True)
    run(p.parse_args())
