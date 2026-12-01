"""Verify actual tinted world quads and the original Forge Mouse Tweaks in light Fabric mode."""
import argparse,importlib.util,json,re,shutil,sys,time,zipfile
from pathlib import Path
from PIL import Image
HERE=Path(__file__).resolve().parent
def load(name,path):
    spec=importlib.util.spec_from_file_location(name,path);module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module);return module
base=load('input43',HERE.parent/'review43/run.py')
class WorldTint:
    def setup(self,o,root,engine):
        maker=load('tint_builder',HERE.parent/'review30/run.py');maker.HERE=HERE
        home=o.cache/'client-home';vanilla=home/'versions/26.2/26.2.jar';probe=o.out/'unity46-tints.jar'
        maker.fixture(['TintInit.java','TintWitness.java'],[engine,vanilla,*sorted((home/'libraries').rglob('*.jar'))],'fabric.mod.json',
            json.dumps(dict(schemaVersion=1,id='unity46tint',version='1',environment='client',entrypoints={'client':['qa.unity46.tint.TintInit']},mixins=['unity46-tints.mixins.json'])),probe)
        with zipfile.ZipFile(probe,'a') as archive:
            archive.writestr(zipfile.ZipInfo('unity46-tints.mixins.json'),json.dumps(dict(required=True,package='qa.unity46.tint.mixin',compatibilityLevel='JAVA_25',client=['TintWitness'],injectors={'defaultRequire':1})))
        with zipfile.ZipFile(vanilla) as z:version=json.loads(z.read('version.json'))['pack_version']
        fmt=[version['resource_major'],version['resource_minor']]
        for who in base.beta25.NAMES:
            game=root/who;shutil.copy2(probe,game/'mods')
            assert not list((game/'mods').glob('fabric-api-0.*.jar'))
            pack=game/'resourcepacks/unity46-tints';models=pack/'assets/minecraft/models/block';models.mkdir(parents=True)
            (pack/'pack.mcmeta').write_text(json.dumps({'pack':{'description':'Tinted world quads','min_format':fmt,'max_format':fmt}}))
            model={'textures':{'all':'minecraft:block/white_concrete','particle':'#all'},'elements':[{'from':[0,0,0],'to':[16,16,16],'faces':{k:{'texture':'#all','tintindex':0,'cullface':k} for k in ('north','south','east','west','up','down')}}]}
            for name in ('yellow_concrete','purple_concrete'):(models/(name+'.json')).write_text(json.dumps(model))
            f=game/'options.txt';text=f.read_text('utf8')
            match=re.search(r'(?m)^resourcePacks:(.*)$',text);packs=json.loads(match[1]) if match else ['vanilla']
            packs.append('file/unity46-tints')
            line='resourcePacks:'+json.dumps(packs,separators=(',',':'))
            f.write_text(text[:match.start()]+line+text[match.end():] if match else text+'\n'+line+'\n','utf8')
    def observe(self,o,root,sv,clients,phase):
        sv.send('forceload add 832 48 847 63');base.content.observed(sv,'loaded 839 101 55','U46_TINT_CHUNK',45)
        sv.send('fill 833 98 47 844 108 58 air');sv.send('fill 833 100 47 844 100 54 stone')
        sv.send('fill 834 101 55 837 104 55 minecraft:yellow_concrete');sv.send('fill 839 101 55 842 104 55 minecraft:purple_concrete')
        sv.send('time set noon');sv.send('weather clear')
        report={}
        for index,(name,window) in enumerate(zip(base.beta25.NAMES,clients)):
            x=838.25+index*.7;sv.send(f'tp {name} {x} 101 49.5 0 0','Teleported')
            base.eventually(lambda:window.act('qaPlayer'),lambda v:abs(v['x']-x)<.5 and abs(v['z']-49.5)<.5)
            log=o.out/(phase+name+'-client.log')
            base.eventually(lambda:all("U46 WORLD TINT "+color in log.read_text("utf8",errors="replace") for color in ("ffff0080","ff00ff20")),bool,60)
            def capture():
                window.act('qaShot44',label=phase+'-world')
                path=root/name/'unity-qa'/(phase+'-world.png')
                with Image.open(path) as image:
                    crop=image.convert('RGB').crop((int(image.width*.08),int(image.height*.15),int(image.width*.92),int(image.height*.77)))
                    red=green=0
                    for r,g,b in (crop.get_flattened_data() if hasattr(crop,"get_flattened_data") else crop.getdata()):
                        red+=r>65 and r>g*2 and b>g*1.45
                        green+=g>65 and g>r*1.8 and g>b*1.5
                return red,green
            red,green=base.eventually(capture,lambda rgb:min(rgb)>1400,28)
            shutil.copy2(root/name/'unity-qa'/(phase+'-world.png'),o.out/(phase+'-'+name+'-tints.png'))
            report[name]={'magentaPixels':red,'greenPixels':green,'nativeRendererReturns':['ffff0080','ff00ff20']}
        return report
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for key in ('out','previous','dist','cache','eula','corpus','sdk','kotlin'):p.add_argument('--'+key,type=lambda v:Path(v).resolve(),required=key!='kotlin')
    for flag in ('voice','xaero','jade','fabricmouse'):p.add_argument('--'+flag,action='store_true')
    o=p.parse_args();o.forgemouse=True;o.fabricmouse=False;base.test(o,WorldTint())

