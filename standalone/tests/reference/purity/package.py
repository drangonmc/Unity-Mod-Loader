"""Publish the local candidate only after the same binary passes review, mixed clients and ZIP smoke tests."""
import argparse, hashlib, json, shutil, subprocess, sys, tempfile, zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
ROOT=HERE.parents[3]
sys.path.insert(0,str(ROOT/'tools'))
import package_single
from pixels import check

def read(p):return json.loads(p.read_bytes())
def write(p,v):p.write_text(json.dumps(v,ensure_ascii=False,indent=2)+'\n','utf8')
def hashfile(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def require(value,message):
    if not value:raise ValueError(message)
def package(o):
    ver=package_single.VERSION
    engine=o.dist/('unity-loader-'+ver+'.jar')
    digest=hashfile(engine)
    old=o.reference
    template=old/'fabric-fresh-VolumeA-recipe.png'
    audit=read(o.audit)
    require(not any(audit['matches'].values()) and audit['forgeBlockSource'] and audit['sha256']==digest,'production fingerprint scan')
    require(all(read(o.baseline)['matches'].values()),'baseline fingerprints')
    owners=read(o.owners)
    require(all(r[1] in ('org/jspecify/annotations/Nullable','org/jspecify/annotations/NullMarked') for r in owners['typeReferences']),'unreviewed type reference')
    require(all(r[1] in ('fabric-api','fabric-transfer-api-v1','fabric-biome-api-v1','clumps') for r in owners['exactIdLiterals']),'unreviewed ID')
    require(read(o.survey/'result.json')['after']==digest,'static corpus')
    rebuild=read(o.adapters/'result.json');require(rebuild['loaderSHA256']==digest and len(rebuild['byteIdentical'])==8,'adapter build')
    stock=read(o.stock/'vanilla/result.json');require(stock['engine']==digest==hashfile(o.stock/'dist'/engine.name) and len(stock['cases'])==4 and all(a['joined'] and a['receivedBeforeAndAfterReload'] for a in stock['cases'].values()),'independent build and stock clients')
    language=read(o.language/'result.json');resources=read(o.gc/'result.json');previous=read(o.old_gc/'result.json');paper=read(o.paper/'result.json')
    require(all(r['engine']==digest for r in (language,resources,paper)),'review results belong to different binaries')
    require(resources['gc']==['timerRetained=true poolRetained=true','closed timerAlive=false poolWorkerAlive=false'],'resource retention')
    require(previous['gc']==['timerRetained=false poolRetained=false','closed timerAlive=true poolWorkerAlive=true'] and any('Could not resolve class' in line for line in previous['checks']),'baseline failure controls')
    require(len(resources['checks'])==2 and all(row.startswith('PASS ') for row in resources['checks']),'verification and class-loader lifecycle')
    cases=language['cases']
    require(all(not cases[n]['ready'] and cases[n]['exit']!=0 for n in ('missing','version','duplicate','validation')),'invalid language declarations')
    require(all(cases[n]['ready'] and cases[n]['exit']==0 for n in ('valid','author')) and any('KOTLIN SETUP received' in l for l in cases['author']['messages']),'language containers')
    require(hashfile(o.neo/'instance/server/plugins/resource-witness.jar')==paper['pluginSHA256'],'Paper and Unity plugin hash')
    require(hashfile(o.bounds/'prior-mod-set/mods/kotlinforforge-6.5.0-all.jar')==language['authorSHA256'],'KFF original bundle hash')
    require(paper['response']==paper['unity'] and 'rejected=4 minecraft:max_health 20.0 POSITIVE' in paper['response'],'Paper comparison')
    foreign=read(o.native_client/'result.json')
    require(foreign['engine']==digest and set(foreign['installed'])=={'provider.jar','target.jar'},'isolated native bus')
    for tag in ('NULL BUS constructed','CONDITIONAL DECODE','DEBUG REGISTER','DEBUG READ','RELOAD REGISTER','RELOAD APPLY 1','RELOAD APPLY 2','RELOAD COMPLETE','LEVEL EXTRACT','PARTICLE REGISTER','PARTICLE FACTORY','PARTICLE EXTRACT','HUD REGISTER','HUD DRAW'):
        require(foreign['events'].count(tag)==1,'native client '+tag)
    require([e for e in foreign['events'] if e.startswith('RELOAD APPLY ')]==['RELOAD APPLY 1','RELOAD APPLY 2'],'one application per resource reload')
    transfers=read(o.transfer/'result.json');require(transfers['engine']==digest,'transaction binary')
    require(all(transfers['cases'][k]['ready'] and transfers['cases'][k]['exit']==0 for k in ('independent','original','together')),'Fabric original and inferred dependencies')
    require(all(any('rollback=0 inserted=9 extracted=4 remaining=5' in line for line in transfers['cases'][k]['messages']) for k in ('independent','together')),'committed storage')
    require(len(paper['chunks'])==2 and paper['chunks']['restart']['unity'].endswith('loadedBefore=false'),'cold chunk entity lookup')
    require(audit['checkedLesserGPL']>0 and audit['checkedAdapterSources']>0 and not audit['missingOrChangedSources'],'corresponding source byte comparison')
    relative='net/neoforged/neoforgespi/language/IModLanguageLoader.java'
    member='META-INF/unity-sources/'+relative
    with zipfile.ZipFile(o.previous_engine) as previous,zipfile.ZipFile(engine) as current:
        require(member not in previous.namelist() and current.read(member)==(ROOT/'standalone/src/main/java'/relative).read_bytes(),'old vs new SPI source')
        sourceReceipt=dict(oldLoaderSHA256=hashfile(o.previous_engine),newLoaderSHA256=digest,oldPresent=False,newPresent=True,
            sourceSHA256=hashlib.sha256(current.read(member)).hexdigest(),reviewedFiles=audit['checkedLesserGPL'],adapterSources=audit['checkedAdapterSources'])
    with tempfile.TemporaryDirectory(dir=ROOT/'.work') as tmp:
        stage=Path(tmp);ev=stage/'evidence';ev.mkdir()
        for src,name in [(o.audit,'production-audit.json'),(o.baseline,'old-production-audit.json'),(o.owners,'author-symbols.json'),(o.survey/'result.json','static-comparison.json'),(o.bounds/'result.json','startup-boundaries.json'),(o.adapters/'result.json','adapter-rebuild.json'),(o.stock/'vanilla/result.json','stock-client.json'),(HERE.parents[3]/'README.md','compatibility.md')]:
            shutil.copy2(src,ev/name)
        for src,name in [(o.language/'result.json','fml-language-spi.json'),(o.gc/'result.json','resource-lifecycle.json'),(o.old_gc/'result.json','resource-lifecycle-baseline.json'),(o.paper/'result.json','paper-26.2-comparison.json'),(HERE.parent/'resource-review/upstream.json','upstream-source-hashes.json'),(o.paper_usage,'paper-symbol-usage.tsv')]:
            shutil.copy2(src,ev/name)
        sys.path.insert(0, str(HERE.parent/'review55'))
        from evidence55 import verify
        verify(o, ev, digest)
        if ver=="0.6.0-Beta":
            require(o.plugin_comparison and o.prior_release,"0.6.0 needs previous baseline and Paper/Unity plugin results")
            plugins=read(o.plugin_comparison)
            require(plugins["engine"]==digest and set(plugins["cases"])=={"unity-write","unity-read","paper-write","paper-read"},"plugin runs")
            for run in plugins["cases"].values():
                require(run["profile"]==["73457f40-b49a-4522-8b73-000000000060","UnityCacheProbe"],"durable SQLite profile")
            matrix=read(o.original_matrix/"result.json")
            for phase in matrix["runs"]:
                require(phase["home"]["xyz"]==[24.5,80.0,5.5] and phase["home"]["client"]==phase["home"]["xyz"],"permission and home persistence")
                require(phase["social"]=={"filtered":"u60public ###","mutedReceived":False,"blockedPrivateReceived":False,"deliveryBarrier":"u60afteractions"},"chat and blocked command")
            require("ATLAS READY" in foreign["client55"] and any("TAGS nonempty" in s for s in foreign["server60"]) and
                    any("filtered=1/0,0/1 broken=1 grief=deny,allow command=cancel,replace" in s for s in foreign["server60"]),"native events and registry state")
            require(all(any("U60 FABRIC share and callbacks" in line for line in transfers["cases"][case]["messages"]) for case in ("independent","together")),"Fabric entrypoints and metadata")
            shutil.copy2(o.plugin_comparison,ev/"worldedit-worldguard-paper-unity.json")
        write(ev/'corresponding-source.json',sourceReceipt)
        write(ev/'native-client-mod-events.json',foreign)
        write(ev/'inferred-fabric-api.json',transfers)
        sys.path.insert(0,str(HERE.parent/'review41'))
        from ranking import rankings
        write(ev/'top20.json',rankings(o.survey))
        if o.concurrent:
            for f in o.concurrent:shutil.copy2(f,ev/f.name)
        oldrows={p.name:check(p,template) for p in old.glob('*.png') if p.name.startswith(('fresh-','restart-')) and p.stem.endswith(('-search','-recipe'))}
        require(len(oldrows)==8 and all(r['searchTextIoU']<.94 for r in oldrows.values()),'old invisible search')
        write(ev/'old-neo-pixels.json',oldrows)
        shutil.copy2(template,ev/'reference-fabric-0.5.3.png')
        shutil.copy2(old/'fresh-VolumeA-recipe.png',ev/'before-neo-0.5.3.png')
        for family,root in [('neo',o.neo),('fabric',o.fabric)]:
            result=read(root/'result.json')
            require(result['engine']==digest,'mixed binary')
            # Reuse the same gameplay and persistence checks as the standalone packager.
            package_single.build(engine,root,stage/(family+'-test.zip'))
            require(all(hashfile(root/n)==v for n,v in result['logs'].items()),'log hash')
            for phase in ('fresh','restart'):
                s=(root/(phase+'.log')).read_text('utf8',errors='replace')
                for tag in ('U54 CHUNKS left=1 right=1 cross=0','U54 FORGE directory+zip+mod generated=true stack=2','Omitted inactive mixin qa.purity.mixin.OptionalMixin','PURITY scheduled three independently owned resources','PURITY sent','U53 FORGE imc=2','Standalone stopped'):
                    require(tag in s,tag)
                (ev/f'{family}-{phase}-server.txt').write_text('\n'.join(line for line in s.splitlines()
                    if any(term in line for term in ('U54 ','RESOURCE PAPER','PURITY scheduled','PURITY sent','shutdown callbacks and vanilla save','Standalone stopped')))+'\n','utf8')
                for who,base in [('VolumeA',[1,2,3,5,6]),('VolumeB',[1,2,3,4,5,6])]:
                    log=(root/(phase+who+'-client.log')).read_text('utf8',errors='replace')
                    import re
                    for k,want in [('BASE',base),('OPT',base if who=='VolumeA' else [])]:
                        require(list(map(int,re.findall('PURITY '+k+r' (\d+)',log)))==want,'route '+who)
                    if phase=='fresh':require('U54 FORGE selected-item font' in log,'Forge font')
                    if family=='neo':
                        for view in ('net.minecraft.client.gui.screens.inventory.CraftingScreen','mezz.jei.gui.recipes.RecipesGui'):
                            require('PURITY FRAME '+view+' completed=3 foreground=3' in log,view)
                        if phase=='fresh':
                            for ext in ('eye-fluid','effect-hud','selected-item-font','range-property-codec','fov-return'):require('PURITY EXT '+ext in log,ext)
                            for marker in ('RESOURCE VANILLA underwater','RESOURCE FORGE overlay','RESOURCE FORGE rendered minecraft:textures/misc/underwater.png'):
                                require(marker in log,marker)
                    (ev/f'{family}-{phase}-{who}.txt').write_text('\n'.join(l for l in log.splitlines() if any(k in l for k in ('U54 ','RESOURCE ','PURITY ','UNITY FOREGROUND','Omitted inactive mixin qa.purity')))+'\n','utf8')
            shutil.copy2(root/'result.json',ev/(family+'-mixed.json'))
            images=[p for p in root.glob('*.png') if p.stem.endswith(('-search','-recipe'))]
            pixel={p.name:check(p,template) for p in images}
            require(len(pixel)==8 and all(r['searchTextIoU']>.94 and r['ironIconMatch']>.94 for r in pixel.values()),'rendered overlay '+family)
            write(ev/(family+'-pixels.json'),pixel)
            for image in images:shutil.copy2(image,ev/(family+'-'+image.name))
        archive=stage/f'Unity-{ver}-MC26.2-Standalone.zip'
        package_single.build(engine,o.neo,archive)
        subprocess.run([sys.executable,'-X','utf8',HERE.parent/'review34/unpacked.py','--archive',archive,'--out',o.unpacked,'--eula',o.eula,'--bundle',o.bundle],check=True)
        smoke=read(o.unpacked/'result.json')
        require(smoke['engineSHA256']==digest and smoke['archiveSHA256']==hashfile(archive) and smoke['restartCount']==1,'extracted ZIP')
        shutil.copy2(o.unpacked/'result.json',ev/'unpacked.json')
        write(ev/'verified.json',dict(version=ver,loaderSHA256=digest,distributionSHA256=hashfile(archive),files={p.name:hashfile(p) for p in sorted(ev.iterdir())}))
        evidence=stage/f'Unity-{ver}-Evidence.zip'
        with zipfile.ZipFile(evidence,'w') as z:
            for f in sorted(ev.iterdir()):z.writestr(zipfile.ZipInfo(f.name),f.read_bytes(),compress_type=zipfile.ZIP_DEFLATED)
        with zipfile.ZipFile(evidence) as z:require(z.testzip() is None,'evidence archive')
        dest=ROOT/'versions'/ver;dest.mkdir(parents=True,exist_ok=True)
        for p in (engine,archive,evidence):shutil.copy2(p,dest/p.name)
        (dest/'SHA256SUMS').write_text(''.join(hashfile(dest/p.name)+'  '+p.name+'\n' for p in (engine,archive,evidence)),'utf8')
        shutil.copytree(ev,ROOT/'evidence'/ver,dirs_exist_ok=True)
        print((dest/'SHA256SUMS').read_text())
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('dist','reference','audit','baseline','owners','survey','adapters','stock','bounds','neo','fabric','language','gc','old-gc','paper','paper-usage','native-client','transfer','previous-engine','unpacked','eula','bundle','original-matrix','original-inputs','triage','predicates'):p.add_argument('--'+k,required=True,type=lambda v:Path(v).resolve())
    p.add_argument('--prior-release',type=Path)
    p.add_argument('--plugin-comparison',type=Path)
    p.add_argument('--concurrent',nargs='*',type=Path)
    package(p.parse_args())
