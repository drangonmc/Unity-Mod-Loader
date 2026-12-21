"""Independent cold-start boundary checks using SHA-verified inputs from the preceding matrix."""
import argparse,hashlib,json,re,shutil,subprocess
from pathlib import Path
def main(o):
    o.out.mkdir()
    previous=json.loads((o.previous/'inputs.json').read_bytes())
    outcomes={}
    for key,patterns in [('prior-mod-set',None),('upstream-library',('puzzleslib-',)),('conditional-data',('tinypipes-','tinyredstone-')),('optional-content-absent',('tinypipes-',)),('edit-and-protect',())]:
        root=o.out/key;mods=root/'mods';mods.mkdir(parents=True)
        for name,digest in previous['matrix']['server'].items():
            if patterns is not None and not name.startswith(patterns):continue
            source=o.previous/'instance/server/mods'/name
            assert hashlib.file_digest(source.open('rb'),'sha512').hexdigest()==digest
            shutil.copy2(source,mods/name)
        if key=='edit-and-protect':
            plugins=root/'plugins';plugins.mkdir()
            for name,digest in previous['plugins'].items():
                if not name.startswith(('007-worldedit','022-worldguard')):continue
                src=o.previous/'instance/server/plugins'/name
                assert hashlib.file_digest(src.open('rb'),'sha512').hexdigest()==digest
                shutil.copy2(src,plugins/name)
        shutil.copy2(o.eula,root/'eula.txt')
        (root/'server.properties').write_text('server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nlevel-type=minecraft:flat\ngenerate-structures=false\nview-distance=2\nsimulation-distance=2\n')
        cmd=['java','-XX:ActiveProcessorCount=4','-Xmx2G','-Dstdout.encoding=UTF-8','-Dstderr.encoding=UTF-8','-jar',o.jar,'--server-jar',o.cache/'mojang-server-26.2.jar','--runtime-dir',o.cache,'nogui']
        with (root/'server.log').open('wb') as log:
            run=subprocess.Popen(cmd,cwd=root,stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=subprocess.STDOUT)
            import threading
            def consume():
                stopped=False
                for line in run.stdout:
                    log.write(line)
                    if not stopped and b'Standalone ready' in line:
                        run.stdin.write(b'stop\n');run.stdin.flush();stopped=True
            reader=threading.Thread(target=consume,daemon=True);reader.start()
            try:run.wait(180)
            finally:
                if run.poll() is None:run.kill();run.wait()
                reader.join()
        lines=(root/'server.log').read_text('utf8',errors='replace').splitlines()
        outcomes[key]=dict(exit=run.returncode,ready=any('Standalone ready' in x for x in lines),
            plugins=[x[:300] for x in lines if any(k in x for k in ('WorldEdit','WorldGuard')) and any(k in x.lower() for k in ('enabl','disabl','adapt','unsupported','fail'))][:16],
            errors=[x[:400] for x in lines if any(s in x for s in ('Caused by:','Exception in thread','Unsupported platform','Failed to parse','Couldn','failed to parse','Error loading','Failed to load'))][:40])
        (o.out/'result.json').write_text(json.dumps(outcomes,ensure_ascii=False,indent=2),'utf8')
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('jar','cache','eula','out','previous'):p.add_argument('--'+k,required=True,type=lambda s:Path(s).resolve())
    main(p.parse_args())
