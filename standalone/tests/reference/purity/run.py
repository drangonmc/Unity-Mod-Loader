"""Compare foreground events, actual pixels and mixed-channel recipients with author binaries."""
import argparse, importlib.util, json, re, shutil, sys, zipfile
from pathlib import Path

HERE=Path(__file__).resolve().parent
ROOT=HERE.parents[3]
def module(name,path):
    spec=importlib.util.spec_from_file_location(name,path)
    value=importlib.util.module_from_spec(spec)
    spec.loader.exec_module(value)
    return value
base=module('jei_gameplay',HERE.parent/'review51/run.py')
def inputs(o):
    old=o.previous
    recorded=json.loads((old/'result.json').read_bytes())
    stage=o.out.with_name(o.out.name+'-inputs')
    stage.mkdir()
    matrix={}
    for side in ('server','VolumeA','VolumeB'):
        source=old/'instance'/side
        dest=stage/'instance'/side
        (dest/'mods').mkdir(parents=True)
        files=recorded['matrix'][side]
        selected={n:d for n,d in files.items() if n.startswith(('crop-harvest-','copperhopper-','deepslatetweaks-fabric-'))}
        assert len(selected)>=2,(side,selected)
        original=recorded['original']
        for n,d in {**selected,original['file']:original['sha512']}.items():
            f=source/'mods'/n
            assert base.acceptance.digest(f,'sha512')==d
            shutil.copy2(f,dest/'mods'/n)
        matrix[side]=selected
        if side=='server':
            (dest/'plugins').mkdir()
            for n in ('DeathCoords.jar','CommandBlocker-1.1.jar'):
                shutil.copy2(source/'plugins'/n,dest/'plugins'/n)
            for n in ('server.properties','eula.txt','ops.json'):
                if (source/n).is_file():shutil.copy2(source/n,dest/n)
            prop=dest/'server.properties'
            prop.write_text(re.sub(r'(?m)^initial-enabled-packs=.*$','initial-enabled-packs=vanilla',prop.read_text()),'utf8')
        elif (source/'options.txt').is_file():shutil.copy2(source/'options.txt',dest/'options.txt')
    base.dump(stage/'result.json',dict(original=recorded['original'],matrix=matrix,plugins={n:recorded['plugins'][n] for n in ('DeathCoords.jar','CommandBlocker-1.1.jar')}))
    o.previous=stage

class Contracts:
    def prepare(self,o,root,engine):
        if getattr(o,'lithium',None):
            inputs=json.loads((o.out/'inputs.json').read_bytes())
            import hashlib
            digest=hashlib.sha512(o.lithium.read_bytes()).hexdigest()
            for side,files in inputs['matrix'].items():
                shutil.copy2(o.lithium,root/side/'mods'/o.lithium.name)
                files[o.lithium.name]=digest
            base.dump(o.out/'inputs.json',inputs)
        maker=module('mod_builder',HERE.parent/'review30/run.py');maker.HERE=HERE
        sdk=[o.sdk/n for n in ('neo.jar','neo-loader.jar','neo-bus.jar','dist.jar','forge.jar','bus.jar','fmlcore.jar','fmlloader.jar','javafmllanguage.jar')]
        home=o.cache/'client-home'
        cp=[*sdk,engine,home/'versions/26.2/26.2.jar',*sorted((home/'libraries').rglob('*.jar'))]
        maker.fixture('ResourcesPlugin.java',[*sorted((ROOT/'standalone/vendor/bukkit').glob('*.jar')),*cp],
            'plugin.yml','name: ResourceLifecycleWitness\nversion: 1.0\nmain: qa.purity.ResourcesPlugin\ncommands: {resourcepaper: {}, resourceentities: {}}\napi-version: "26.2"\n',root/'server/plugins/resource-witness.jar')
        optional=o.out/'optional.jar'
        maker.fixture('OptionalMixin.java',cp,'fabric.mod.json',json.dumps(dict(id='optionalwitness',version='1',schemaVersion=1,mixins=['witness-optional.json'])),optional)
        with zipfile.ZipFile(optional,'a') as z:z.writestr('witness-optional.json',json.dumps(dict(required=True,package='qa.purity.mixin',compatibilityLevel='JAVA_25',mixins=['OptionalMixin'])))
        for side in ('server','VolumeA','VolumeB'):shutil.copy2(optional,root/side/'mods'/optional.name)
        maker.HERE=HERE.parent/'resource-review'
        fluid=o.out/'fluid-witness.jar'
        maker.fixture('FluidWitness.java',cp,'META-INF/mods.toml','modLoader="javafml"\nloaderVersion="[65,)"\nlicense="MIT"\n[[mods]]\nmodId="fluidwitness"\nversion="1"\n',fluid)
        visual=o.out/'camera-witness.jar'
        maker.fixture('VanillaOverlay.java',cp,'fabric.mod.json',json.dumps(dict(id='camerawitness',schemaVersion=1,version='1',environment='client',mixins=['witness-camera.json'])),visual)
        with zipfile.ZipFile(visual,'a') as z:z.writestr('witness-camera.json',json.dumps(dict(required=True,package='qa.resources.client',compatibilityLevel='JAVA_25',client=['VanillaOverlay'])))
        for side in ('server','VolumeA','VolumeB'):shutil.copy2(fluid,root/side/'mods'/fluid.name)
        for side in ('VolumeA','VolumeB'):shutil.copy2(visual,root/side/'mods'/visual.name)
        maker.HERE=HERE.parent/'review54'
        files=o.out/'forge-files.jar'
        maker.fixture('ForgeFiles.java',cp,'META-INF/mods.toml','modLoader="javafml"\nloaderVersion="[65,)"\nlicense="MIT"\n[[mods]]\nmodId="forgefiles"\nversion="1"\n',files)
        with zipfile.ZipFile(files,'a') as z:z.writestr('data/forgefiles/probe/original.txt','author sample')
        for side in ('server','VolumeA','VolumeB'):shutil.copy2(files,root/side/'mods'/files.name)
        directory=root/'server/directory-pack';(directory/'data/witness/probe').mkdir(parents=True)
        pack=json.dumps({'pack':{'description':'fixture','min_format':88,'max_format':999}})
        (directory/'pack.mcmeta').write_text(pack);(directory/'data/witness/probe/sample.txt').write_text('directory')
        with zipfile.ZipFile(root/'server/file-pack.zip','w') as z:z.writestr('pack.mcmeta',pack);z.writestr('data/witness/probe/sample.txt','zip')
        maker.HERE=HERE
        for name,source,descriptor,language,mod in [('wire','Wire.java','neoforge.mods.toml','4','puritywire'),('tool','ForgeProbe.java','mods.toml','65','unity53forge')]:
            jar=o.out/(name+'.jar')
            maker.fixture(source,cp,'META-INF/'+descriptor,'modLoader="javafml"\nloaderVersion="['+language+',)"\nlicense="MIT"\n[[mods]]\nmodId="'+mod+'"\nversion="1"\n',jar)
            if name=='wire':
                with zipfile.ZipFile(jar,'a') as z:
                    z.writestr('data/neoforge/data_maps/item/compostables.json',json.dumps({'values':{'minecraft:stick':{'chance':1.0}}}))
            for side in ('server','VolumeA','VolumeB'):
                dest=root/side/'mods'/jar.name;shutil.copy2(jar,dest)
                if name=='wire' and side=='VolumeB':
                    marker=root/side/'unity-qa';marker.mkdir(exist_ok=True);(marker/'without-optional').touch()
    def world_ready(self,o,server,first):
        if first:
            server.send('forceload add -321 360 -320 360')
            base.content.observed(server,'loaded -321 80 360','U54_LEFT_READY',40)
            base.content.observed(server,'loaded -320 80 360','U54_RIGHT_READY',40)
            for x,num in [('-320.5',1),('-319.5',2)]:
                server.send(f'summon minecraft:armor_stand {x} 80 360.5 {{NoGravity:1b,UUID:[I;0,0,54,{num}]}}','Summoned')
        server.send('resourceentities','U54 CHUNKS left=1 right=1 cross=0 flame/plains/sharpness=ok',40)
        if first:server.send('forceload remove -321 360 -320 360')
    def online(self,o,server,first,clients):
        phase='fresh' if first else 'restart'
        paper=server.send('resourcepaper','RESOURCE PAPER pos=-1/-16 rejected=4',30).strip()
        for i,who in enumerate(base.beta25.NAMES):
            server.send(f'tp {who} {506+i}.5 82 102.5','Teleported')
        def send():return server.send('puritycheck','PURITY (?:sent|waiting)',15)
        base.eventually(send,lambda v:'PURITY sent' in v,35)
        if first and o.neo_jei:
            server.send('effect give @a minecraft:speed 40')
            for who in base.beta25.NAMES:server.send('item replace entity '+who+' weapon.mainhand with minecraft:diamond')
            server.send('effect give @a minecraft:fire_resistance 60 0 true')
            try:
                for index,(block,marker) in enumerate([('minecraft:water','RESOURCE VANILLA underwater'),('fluidwitness:sample','RESOURCE FORGE rendered minecraft:textures/misc/underwater.png'),('minecraft:lava','PURITY EXT eye-fluid')]):
                    x=504+index*7
                    server.send(f'fill {x} 81 107 {x+3} 86 110 glass')
                    server.send(f'fill {x+1} 82 108 {x+2} 85 109 '+block)
                    for i,who in enumerate(base.beta25.NAMES):server.send(f'tp {who} {x+i+1}.5 82 108.5','Teleported')
                    for who in base.beta25.NAMES:
                        def callbacks():return (o.out/(phase+who+'-client.log')).read_text('utf8',errors='replace')
                        base.eventually(callbacks,lambda output:marker in output,30)
                for who in base.beta25.NAMES:
                    output=(o.out/(phase+who+'-client.log')).read_text('utf8',errors='replace')
                    assert all('PURITY EXT '+k in output for k in ('range-property-codec','fov-return','selected-item-font','effect-hud'))
            finally:
                for i,who in enumerate(base.beta25.NAMES):server.send(f'tp {who} {506+i}.5 82 102.5','Teleported')
                server.send('fill 504 81 107 521 86 110 air')
                server.send('effect clear @a')
        server.send('u54files','U54 FORGE directory',25)
        if first:
            for who in base.beta25.NAMES:server.send('item replace entity '+who+' weapon.mainhand with forgefiles:font_item')
            for who in base.beta25.NAMES:
                base.eventually(lambda:(o.out/(phase+who+'-client.log')).read_text('utf8',errors='replace'),lambda text:'U54 FORGE selected-item font' in text,30)
        tool=server.send('unity53forge','U53 FORGE imc=2',25)
        for who,expected in [('VolumeA',[1,2,3,5,6]),('VolumeB',[1,2,3,4,5,6])]:
            def observed():
                text=(o.out/(phase+who+'-client.log')).read_text('utf8',errors='replace')
                return {k:list(map(int,re.findall('PURITY '+k+r' (\d+)',text))) for k in ('BASE','OPT')}
            base.eventually(observed,lambda v:v=={'BASE':expected,'OPT':expected if who=='VolumeA' else []},20)
        return {'paper':paper,'mixedOptionalRecipients':True,'brewingBottleSlots':True,'toolActions':tool.strip()}
def main():
    p=argparse.ArgumentParser()
    for n in ('out','dist','cache','previous','jei','sdk'):p.add_argument('--'+n,type=lambda x:Path(x).resolve(),required=True)
    p.add_argument('--lithium',type=lambda x:Path(x).resolve());p.add_argument('--fabric',action='store_true');o=p.parse_args();o.neo_jei=not o.fabric
    inputs(o);base.run(o,Contracts())
    for phase in ('fresh','restart'):
        serverlog=(o.out/(phase+'.log')).read_text('utf8',errors='replace')
        assert 'PURITY scheduled three independently owned resources' in serverlog
        assert 'Omitted inactive mixin qa.purity.mixin.OptionalMixin' in serverlog
        for who in base.beta25.NAMES:
            log=(o.out/(phase+who+'-client.log')).read_text('utf8',errors='replace')
            if o.neo_jei:
                assert 'UNITY FOREGROUND net.minecraft.client.gui.screens.inventory.CraftingScreen' in log
                assert 'UNITY FOREGROUND mezz.jei.gui.recipes.RecipesGui' in log
                for name in ('net.minecraft.client.gui.screens.inventory.CraftingScreen','mezz.jei.gui.recipes.RecipesGui'):
                    assert 'PURITY FRAME '+name+' completed=3 foreground=3' in log
            for bad in ('NoSuchMethodError','NoSuchFieldError','VerifyError','AbstractMethodError','AssertionError'):
                assert bad not in log,(who,phase,bad)
if __name__=='__main__':main()
