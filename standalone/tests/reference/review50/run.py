"""Compare actual neighbor propagation, remote configuration, multipart queries and official Fabric recipe packets in the mixed world."""
import argparse, importlib.util, json, re, shutil, sys, time, zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
def module(name,file):
    spec=importlib.util.spec_from_file_location(name,file)
    m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m);return m
prior=module('lifecycle46',HERE.parent/'review46/run.py')
base=prior.base
class Extra(prior.Extra):
    def setup(self,root,out,o,engine):
        super().setup(root,out,o,engine)
        self.root=root;self.out=out
        maker=module('fixture50',HERE.parent/'review30/run.py');maker.HERE=HERE
        cp=[o.sdk/name for name in ('neo.jar','neo-loader.jar','neo-bus.jar','dist.jar','forge.jar','bus.jar','fmlcore.jar','fmlloader.jar','javafmllanguage.jar')]
        api=next((root/'server/mods').glob('fabric-api-0.*.jar'))
        with zipfile.ZipFile(api) as z:
            for member in z.namelist():
                if member.startswith('META-INF/jars/fabric-recipe-api-v1-'):
                    (out/'fabric-sdk'/Path(member).name).write_bytes(z.read(member))
        cp.extend((out/'fabric-sdk').glob('*.jar'));cp.extend([engine,o.cache/'client-home/versions/26.2/26.2.jar',*sorted((o.cache/'client-home/libraries').rglob('*.jar'))])
        maker.fixture(['WorldChecks.java','RenderChecks.java'],cp,'META-INF/neoforge.mods.toml','modLoader="javafml"\nloaderVersion="[4,)"\nlicense="MIT"\n[[mods]]\nmodId="unity50checks"\nversion="1"\n',out/'world50.jar')
        maker.fixture('ForgeChecks.java',cp,'META-INF/mods.toml','modLoader="javafml"\nloaderVersion="[65,)"\nlicense="MIT"\n[[mods]]\nmodId="unity50forge"\nversion="1"\n',out/'forge50.jar')
        maker.fixture('Recipes.java',cp,'fabric.mod.json',json.dumps(dict(schemaVersion=1,id='unity50recipes',version='1',entrypoints=dict(main=['qa.unity50.fabric.Recipes'],client=['qa.unity50.fabric.Recipes$Client']))),out/'recipes50.jar')
        for side in ('server',*base.beta25.NAMES):
            for name in ('world50','forge50','recipes50'):shutil.copy2(out/(name+'.jar'),root/side/'mods')
    def online(self,server,clients,first):
        row=super().online(server,clients,first)
        server.send('forceload add 752 112');base.content.observed(server,'loaded 754 86 122','U50_LOADED',60)
        row['world50']=server.send('unity50world','U50 WORLD ',25).strip()
        row['forge']=server.send('unity50forge','U50 FORGE config=7',20).strip()
        assert 'U50 FORGE death cancelled' in (self.out/(('fresh' if first else 'restart')+'.log')).read_text('utf8',errors='replace')
        def config():
            line=server.send('unity50config','U50 CONFIG ',12);return list(map(int,line.split('U50 CONFIG ')[1].split()))
        row['initialConfig']=config()
        assert row['initialConfig']==([10,11,0] if first else [37,38,0]),row
        if first:
            f=self.root/'server/config/unity50-common.toml'
            for count,comment,value in [(1,'# Operator comment\n',20),(2,'# rewritten by operator\n',21),(3,'',22)]:
                f.write_text(comment+'value = '+str(value)+'\n',encoding='utf8');base.eventually(config,lambda v:v==[value,11,count],15)
            f.write_text('value = 120\n',encoding='utf8')
            server.expect('Invalid values in unity50-common',15)
            assert config()==[22,11,3]
            server.send('unity50save','U50 SAVED')
            for who in base.beta25.NAMES:
                logfile=self.out/('fresh'+who+'-client.log')
                base.eventually(lambda:'U50 SERVER VALUE 38' in logfile.read_text('utf8',errors='replace'),bool,20)
            time.sleep(2.5)
            assert config()==[37,38,3]
            row['selfSaveAndExternalReload']={'commonReloads':3,'localSaveExtraReloads':0,'remoteValueOnBothClients':38}
        server.send('bossbar add unity:overlay50 "Unity50Overlay"')
        server.send('bossbar set unity:overlay50 players @a')
        for who in base.beta25.NAMES:
            server.send('execute at '+who+' run particle minecraft:note ~ ~1 ~ 0 0 0 0 2 force '+who)
            logfile=self.out/(('fresh' if first else 'restart')+who+'-client.log')
            base.eventually(lambda: all(text in logfile.read_text('utf8',errors='replace') for text in ('U50 BOSS cancelled increment=23','U50 CHAT overlay','U50 WATER baked model ARGB ff3f76e4','U50 PARTICLE provider invoked')),bool,30)
        server.send('bossbar remove unity:overlay50')
        row['overlaysAndParticleOnBothClients']=True
        self.server=server
        return row
    def update_tags(self):
        self.server.send('unity50menus','U50 MENUS ',20);super().update_tags()
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('previous','original','cache','dist','out','sdk'):p.add_argument('--'+k,type=lambda v:Path(v).resolve(),required=True)
    o=p.parse_args();base.run(o,Extra())
    evidence={}
    for phase in ('fresh','restart'):
        for who in base.beta25.NAMES:
            txt=(o.out/(phase+who+'-client.log')).read_text('utf8',errors='replace')
            counts=[int(v) for v in re.findall(r'U50 FABRIC SMELTING (\d+)',txt)]
            assert len(counts)>=(2 if phase=='fresh' else 1) and min(counts)>0,(phase,who,counts)
            assert txt.count('U46 CLIENT STOPPING (parent listener)')==1
            evidence[phase+who]=counts
    (o.out/'recipe-client.json').write_text(json.dumps(evidence,indent=2),'utf8')
