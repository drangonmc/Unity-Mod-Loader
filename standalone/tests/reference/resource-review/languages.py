"""Run independent local FML service checks and the publisher's unmodified language bundle."""
import argparse,hashlib,json,os,shutil,subprocess,threading,zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
def run(o):
    o.out.mkdir()
    classes=o.out/'classes';classes.mkdir()
    cp=os.pathsep.join(map(str,[o.sdk/'neo-loader.jar',o.sdk/'neo-bus.jar',o.sdk/'neo.jar',o.sdk/'dist.jar',o.engine,*sorted((o.cache/'libraries').rglob('*.jar'))]))
    subprocess.run(['javac','--release','25','-proc:none','-cp',cp,'-d',classes,HERE/'WitnessProvider.java',HERE/'Start.java'],check=True)
    base='modLoader="witness-language"\nloaderVersion="{range}"\nlicense="MIT"\n[[mods]]\nmodId="firsttarget"\nversion="1"\n[[mods]]\nmodId="secondtarget"\nversion="1"\n'
    provider=o.out/'provider.jar'
    with zipfile.ZipFile(provider,'w') as z:
        z.writestr('META-INF/services/net.neoforged.neoforgespi.language.IModLanguageLoader','witness.language.WitnessProvider\n')
        for f in (classes/'witness/language').glob('*.class'):z.write(f,f.relative_to(classes).as_posix())
    kotlinc=next(o.gradle_lib.glob('kotlin-stdlib-*.jar'))
    kotlin=o.out/'kotlin-classes';kotlin.mkdir()
    subprocess.run(['java','-cp',str(o.gradle_lib/'*'),'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-jvm-target','21','-no-reflect','-no-stdlib','-classpath',cp+os.pathsep+str(kotlinc),'-d',kotlin,HERE/'KotlinTarget.kt'],check=True)
    target=o.out/'real-kotlin-bytecode.jar'
    with zipfile.ZipFile(target,'w') as z:
        z.writestr('META-INF/neoforge.mods.toml','modLoader="kotlinforforge"\nloaderVersion="[6,7)"\nlicense="MIT"\n[[mods]]\nmodId="kotlinwitness"\nversion="1"\n')
        for f in kotlin.rglob('*'):
            if f.is_file():z.write(f,f.relative_to(kotlin).as_posix())
    results={}
    for case in ('missing','version','duplicate','validation','valid','author'):
        world=o.out/case;mods=world/'mods';mods.mkdir(parents=True)
        if case=='author':
            shutil.copy2(o.author,mods/o.author.name);shutil.copy2(target,mods/target.name)
        else:
            with zipfile.ZipFile(mods/'wholly-unrelated-archive-name.jar','w') as z:
                spec=base.format(range='[3,)' if case=='version' else '[2,3)')
                if case=='validation':spec=spec.split('[[mods]]\nmodId="secondtarget"')[0]
                z.writestr('META-INF/neoforge.mods.toml',spec)
                z.write(classes/'witness/target/Start.class','witness/target/Start.class')
                z.writestr('witness/target/mark.txt','ok')
            if case=='duplicate':
                service='META-INF/services/net.neoforged.neoforgespi.language.IModLanguageLoader'
                with zipfile.ZipFile(provider) as src,zipfile.ZipFile(mods/provider.name,'w') as dst:
                    for info in src.infolist():dst.writestr(info,src.read(info)+(b'witness.language.WitnessProvider$Duplicate\n' if info.filename==service else b''))
            elif case!='missing':shutil.copy2(provider,mods/provider.name)
        shutil.copy2(o.eula,world/'eula.txt')
        (world/'server.properties').write_text('server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nlevel-type=minecraft:flat\ngenerate-structures=false\nview-distance=2\nsimulation-distance=2\n')
        with (world/'server.log').open('wb') as log:
            p=subprocess.Popen(['java','-XX:ActiveProcessorCount=3','-Xmx1500m','-Dstdout.encoding=UTF-8','-Dstderr.encoding=UTF-8','-jar',str(o.engine),'--server-jar',str(o.cache/'mojang-server-26.2.jar'),'--runtime-dir',str(o.cache),'nogui'],cwd=world,stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=subprocess.STDOUT)
            def consume():
                for l in p.stdout:
                    log.write(l)
                    if b'Standalone ready' in l:p.stdin.write(b'stop\n');p.stdin.flush()
            t=threading.Thread(target=consume,daemon=True);t.start()
            try:p.wait(180)
            finally:
                if p.poll() is None:p.kill();p.wait()
                t.join()
        lines=(world/'server.log').read_text('utf8',errors='replace').splitlines()
        ready=any('Standalone ready' in l for l in lines)
        results[case]={'exit':p.returncode,'ready':ready,'messages':[l[:500] for l in lines if any(k in l for k in ('LANG ','KOTLIN ','Exception in thread','Caused by:','Unsupported platform','Undefined language','IllegalAccessError','missing sibling'))][:45]}
        (o.out/'result.json').write_text(json.dumps(dict(engine=hashlib.sha256(o.engine.read_bytes()).hexdigest(),authorSHA256=hashlib.sha256(o.author.read_bytes()).hexdigest(),cases=results),indent=2),'utf8')
    for case,need in [('missing','missing FML language'),('version','found 2.3'),('duplicate','Duplicate or reserved'),('validation','missing sibling')]:
        assert not results[case]['ready'] and any(need in l for l in results[case]['messages']),results[case]
        assert all('Not bootstrapped' not in msg and 'ExceptionInInitializerError' not in msg for msg in results[case]['messages']),results[case]
    messages='\n'.join(results['valid']['messages'])
    assert results['valid']['ready'] and results['valid']['exit']==0,results['valid']
    for want in ('LANG VALIDATE firsttarget 2','LANG CONSTRUCT firsttarget firsttarget','LANG CONSTRUCT secondtarget firsttarget','LANG BUS firsttarget','LANG BUS secondtarget'):assert want in messages,(want,messages)
    author=results['author']
    assert author['ready'] and author['exit']==0,author
    messages='\n'.join(author['messages'])
    assert 'KOTLIN OBJECT constructed with thedarkcolour.kotlinforforge.neoforge.KotlinLanguageLoader in kotlinwitness' in messages and 'KOTLIN SETUP received' in messages,messages
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('out','engine','sdk','author','cache','eula','gradle-lib'):p.add_argument('--'+k,required=True,type=lambda s:Path(s).resolve())
    run(p.parse_args())
