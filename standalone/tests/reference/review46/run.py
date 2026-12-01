"""Carry the accepted Tom's Storage and plugin matrix into the 0.4.6 lifecycle regression."""
import argparse, importlib.util, json, shutil, sys, time, zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
def module(name,path):
    spec=importlib.util.spec_from_file_location(name,path);m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m);return m
base=module('storage_acceptance',HERE.parent/'review45/run.py')
class Extra:
    def setup(self,root,out,o,engine):
        sdk=o.sdk;home=o.cache/'client-home';lib=HERE.parents[2]/'lib'
        maker=module('fixture_builder',HERE.parent/'review30/run.py');maker.HERE=HERE
        cp=[sdk/'neo.jar',sdk/'neo-loader.jar',sdk/'neo-bus.jar',sdk/'dist.jar',sdk/'forge.jar',sdk/'bus.jar',home/'versions/26.2/26.2.jar',*lib.glob('nightconfig*'),*sorted((home/'libraries').rglob('*.jar'))]
        for file,id in [('Contracts.java','unity46checks'),('Producer.java','unity46sender')]:
            dest=out/(id+'.jar');maker.fixture(file,cp,'META-INF/neoforge.mods.toml',f'modLoader="javafml"\nloaderVersion="[4,)"\nlicense="MIT"\n[[mods]]\nmodId="{id}"\nversion="1"\n',dest)
            if id=="unity46checks":
                with zipfile.ZipFile(dest,"a") as pack:
                    pack.writestr(zipfile.ZipInfo("extras/pack/pack.mcmeta"),json.dumps({"pack":{"description":"Contract resources","min_format":[107,0],"max_format":[107,1]}}))
                    pack.writestr(zipfile.ZipInfo("extras/pack/data/unity46checks/recipe/discovered.json"),json.dumps({"type":"minecraft:crafting_shapeless","ingredients":["minecraft:flint"],"result":{"id":"minecraft:paper"}}))
            for name in ('server',*base.beta25.NAMES):
                shutil.copy2(dest,root/name/'mods')
        self.pack=root/'server/world/datapacks/unity45-contracts/data/unity46checks';folder=self.pack/'recipe';folder.mkdir(parents=True,exist_ok=True)
        self.tags={}
        for name,registry,entry in [('biome','worldgen/biome','plains'),('damage','damage_type','fireball'),('enchantment','enchantment','sharpness')]:
            path=self.pack/'tags'/registry/'subject.json';path.parent.mkdir(parents=True,exist_ok=True)
            base.write(path,{'values':[{'id':'unity46checks:absent','required':False}]})
            self.tags[path]=entry
            empty={'type':'neoforge:tag_empty','registry':'minecraft:'+registry,'tag':'unity46checks:subject'}
            for label,condition in [('empty',empty),('filled',{'type':'neoforge:not','value':empty})]:
                base.write(folder/(name+'_'+label+'.json'),{'type':'minecraft:crafting_shapeless','ingredients':['minecraft:flint'],'result':{'id':'minecraft:paper'},'neoforge:conditions':[condition]})
    def online(self,server,clients,first):
        result={'core':server.send('unity46checks '+str(not first).lower(),'U46 CORE verified',30).strip(),
                'tags':server.send('unity46tags','U46 DYNAMIC TAGS empty='+str(first).lower(),20).strip()}
        end=time.monotonic()+25
        while time.monotonic()<end:
            msg=server.send('unity46clean','U46 CACHE ',15)
            if 'CACHE CLEAN' in msg:result['cache']=msg.strip();break
            time.sleep(.2)
        else:raise AssertionError("Queued listener was not swept by the server tick")
        return result
    def update_tags(self):
        for file,entry in self.tags.items():base.write(file,{'replace':True,'values':['minecraft:'+entry]})
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for key in ('previous','original','cache','dist','out','sdk'):p.add_argument('--'+key,type=lambda v:Path(v).resolve(),required=True)
    o=p.parse_args();base.run(o,Extra())
    for phase in ('fresh','restart'):
        for who in base.beta25.NAMES:
            log=(o.out/(phase+who+'-client.log')).read_text('utf8',errors='replace')
            assert 'U46 CLIENT STOPPING' in log,(phase,who)

