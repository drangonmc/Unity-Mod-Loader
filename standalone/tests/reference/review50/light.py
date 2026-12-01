"""Run the light recipe API through two vanilla render clients with the Forge Mouse Tweaks matrix."""
import argparse, importlib.util, json, shutil, zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
def load(name,file):
    spec=importlib.util.spec_from_file_location(name,file);mod=importlib.util.module_from_spec(spec);spec.loader.exec_module(mod);return mod
previous=load('input46',HERE.parent/'review46/input.py')
class Light(previous.WorldTint):
    def setup(self,o,root,engine):
        super().setup(o,root,engine)
        folder=o.out/'fabric-sdk';folder.mkdir();jar=o.out/'recipes50.jar'
        with zipfile.ZipFile(o.umbrella) as pack:
            for n in pack.namelist():
                if n.startswith(('META-INF/jars/fabric-api-base-','META-INF/jars/fabric-recipe-api-v1-')):(folder/Path(n).name).write_bytes(pack.read(n))
        home=o.cache/'client-home'
        builder=load('build50',HERE.parent/'review30/run.py');builder.HERE=HERE
        builder.fixture('Recipes.java',[*folder.glob('*.jar'),engine,home/'versions/26.2/26.2.jar',*sorted((home/'libraries').rglob('*.jar'))],'fabric.mod.json',json.dumps(dict(schemaVersion=1,id='unity50recipes',version='1',entrypoints=dict(main=['qa.unity50.fabric.Recipes'],client=['qa.unity50.fabric.Recipes$Client']))),jar)
        for side in ('server',*previous.base.beta25.NAMES):shutil.copy2(jar,root/side/'mods')
    def observe(self,o,root,sv,clients,phase):
        row=super().observe(o,root,sv,clients,phase)
        def counts(who):
            import re
            return [int(n) for n in re.findall(r'U50 FABRIC SMELTING (\d+)',(o.out/(phase+who+'-client.log')).read_text('utf8',errors='replace'))]
        sv.send('reload','Reloading!',35)
        for who in previous.base.beta25.NAMES:
            row[who]['smeltingCounts']=previous.base.eventually(lambda:counts(who),lambda c:len(c)>=2 and min(c)>0,55)
        return row
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('out','previous','dist','cache','eula','corpus','sdk','kotlin','umbrella'):p.add_argument('--'+k,type=lambda v:Path(v).resolve(),required=k!='kotlin')
    o=p.parse_args();o.forgemouse=True;o.fabricmouse=o.jade=o.xaero=o.voice=False
    previous.base.test(o,Light())
