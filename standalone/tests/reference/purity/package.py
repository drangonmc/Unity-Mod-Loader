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
    with tempfile.TemporaryDirectory(dir=ROOT/'.work') as tmp:
        stage=Path(tmp);ev=stage/'evidence';ev.mkdir()
        for src,name in [(o.audit,'production-audit.json'),(o.baseline,'old-production-audit.json'),(o.owners,'author-symbols.json'),(o.survey/'result.json','static-comparison.json'),(o.bounds/'result.json','startup-boundaries.json'),(o.adapters/'result.json','adapter-rebuild.json'),(o.stock/'vanilla/result.json','stock-client.json'),(HERE.parents[2]/'PURITY-0.5.3.md','audit.md')]:
            shutil.copy2(src,ev/name)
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
                for tag in ('Omitted inactive mixin qa.purity.mixin.OptionalMixin','PURITY scheduled three independently owned resources','PURITY sent','U53 FORGE imc=2','Standalone stopped'):
                    require(tag in s,tag)
                for who,base in [('VolumeA',[1,2,3,5,6]),('VolumeB',[1,2,3,4,5,6])]:
                    log=(root/(phase+who+'-client.log')).read_text('utf8',errors='replace')
                    import re
                    for k,want in [('BASE',base),('OPT',base if who=='VolumeA' else [])]:
                        require(list(map(int,re.findall('PURITY '+k+r' (\d+)',log)))==want,'route '+who)
                    if family=='neo':
                        for view in ('net.minecraft.client.gui.screens.inventory.CraftingScreen','mezz.jei.gui.recipes.RecipesGui'):
                            require('PURITY FRAME '+view+' completed=3 foreground=3' in log,view)
                        if phase=='fresh':
                            for ext in ('eye-fluid','effect-hud','selected-item-font'):require('PURITY EXT '+ext in log,ext)
                    (ev/f'{family}-{phase}-{who}.txt').write_text('\n'.join(l for l in log.splitlines() if any(k in l for k in ('PURITY ','UNITY FOREGROUND','Omitted inactive mixin qa.purity')))+'\n','utf8')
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
    for k in ('dist','reference','audit','baseline','owners','survey','adapters','stock','bounds','neo','fabric','unpacked','eula','bundle'):p.add_argument('--'+k,required=True,type=lambda v:Path(v).resolve())
    p.add_argument('--concurrent',nargs='*',type=Path)
    package(p.parse_args())
