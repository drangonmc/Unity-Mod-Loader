"""Verify unmodified NeoForge JEI and Fabric Architectury in the existing mod/plugin world."""
import argparse,importlib.util,json,os,shutil,sys
from pathlib import Path
HERE=Path(__file__).resolve().parent
spec=importlib.util.spec_from_file_location('mixed52',HERE.parent/'review52/run.py');prior=importlib.util.module_from_spec(spec);spec.loader.exec_module(prior)
base=prior.base
class Extension(prior.Extension):
    def prepare(self,o,root,engine):
        super().prepare(o,root,engine)
        maker=prior.load('maker53',HERE.parent/'review30/run.py');maker.HERE=HERE
        home=o.cache/'client-home'
        sdk=[o.sdk/n for n in ('neo.jar','neo-loader.jar','neo-bus.jar','dist.jar','forge.jar','bus.jar','fmlcore.jar','fmlloader.jar','javafmllanguage.jar')]
        probe=o.out/'audit53.jar'
        maker.fixture(['Probe.java','ClientProbe.java'],[*sdk,engine,home/'versions/26.2/26.2.jar',*sorted((home/'libraries').rglob('*.jar'))],'META-INF/neoforge.mods.toml','modLoader="javafml"\nloaderVersion="[4,)"\nlicense="MIT"\n[[mods]]\nmodId="unity53"\nversion="1"\n',probe)
        forge=o.out/'forge53.jar'
        maker.fixture('ForgeProbe.java',sdk+[engine,home/'versions/26.2/26.2.jar',*sorted((home/'libraries').rglob('*.jar'))],'META-INF/mods.toml','modLoader="javafml"\nloaderVersion="[65,)"\nlicense="MIT"\n[[mods]]\nmodId="unity53forge"\nversion="1"\n',forge)
        for name in ('server',*base.beta25.NAMES):
            shutil.copy2(probe,root/name/'mods');shutil.copy2(forge,root/name/'mods')
        inputs=json.loads((o.out/'inputs.json').read_bytes());author=json.loads((HERE.parent/'review52/authors.json').read_bytes())[o.arch.name]
        assert base.acceptance.digest(o.arch)==author['sha256']
        for name,files in inputs['matrix'].items():
            mods=root/name/'mods';shutil.copy2(o.arch,mods/o.arch.name);files[o.arch.name]=author['sha512']
            if not any(f.name.startswith('fabric-api-0.') for f in mods.iterdir()):
                shutil.copy2(o.api,mods/o.api.name);files[o.api.name]=base.acceptance.digest(o.api,'sha512')
        base.dump(o.out/'inputs.json',inputs)
    def online(self,o,server,first,clients):
        row=super().online(o,server,first,clients);phase='fresh' if first else 'restart'
        row['server53']=server.send('unity53test','U53 SERVER ride=2/1/1',30).strip()
        row['forge53']=server.send('unity53forge','U53 FORGE imc=2',25).strip()
        names=base.beta25.NAMES
        def at(i,x,z):
            server.send(f'tp {names[i]} {x} 82 {z}','Teleported')
            base.eventually(lambda:clients[i].act('qaPlayer'),lambda state:abs(state['x']-x)<1 and abs(state['z']-z)<1,30)
        def packets(i):
            import re
            return list(map(int,re.findall(r'U53 TRACK (\d+)',(o.out/(phase+names[i]+'-client.log')).read_text('utf8',errors='replace'))))
        def recipients(want):
            # Query the actual tracked players before sending; do not resend test packets during polling.
            base.eventually(lambda:server.send('unity53peers','U53 PEERS ',15),lambda line:line.rstrip().endswith(want),45)
            return server.send('unity53tracking','U53 SENT chunk='+__import__('re').escape(want),20)
        at(0,506.5,102.5);at(1,1510.5,1510.5);recipients('[VolumeA]')
        base.eventually(lambda:packets(0),lambda seq:seq==[1,2,4],20)
        assert packets(1)==[]
        at(1,507.5,102.5);recipients('[VolumeA, VolumeB]')
        base.eventually(lambda:packets(0),lambda seq:seq==[1,2,4,1,2,4],20)
        base.eventually(lambda:packets(1),lambda seq:seq==[1,2,3,4],20)
        logs=(o.out/(phase+'.log')).read_text('utf8',errors='replace')
        assert 'unity53-cancel' not in logs and 'unity53-edited' in logs
        row['tracking']={names[i]:packets(i) for i in (0,1)}
        for who in names:
            def evidence():
                txt=(o.out/(phase+who+'-client.log')).read_text('utf8',errors='replace')
                import re
                return {'stages':sorted(set(re.findall(r'U53 STAGE (After\w+)',txt))),'namesAndPassengers':'U53 CLIENT passenger=2/1/1 CanRender=2 DoRender=2 score=2 names=1' in txt}
            row[who+'53']=base.eventually(evidence,lambda v:len(v['stages'])==8 and v['namesAndPassengers'],35)
        return row
def finish(out):
    observations={}
    for phase in ('fresh','restart'):
        observations[phase]={}
        for who in base.beta25.NAMES:
            lines=(out/(phase+who+'-client.log')).read_text('utf8',errors='replace').splitlines()
            for term in ('NoSuchMethodError','NoSuchFieldError','IllegalAccessError','AbstractMethodError','AssertionError','Unsupported NeoForge event or bus','Found a broken recipe'):
                problem=next((l for l in lines if term in l),None)
                if problem:raise AssertionError((who,phase,problem))
            if not any('U53 JEI observer received runtime' in l for l in lines):raise AssertionError((who,phase,'JEI startup'))
            observations[phase][who]=next(l.strip() for l in lines if 'U52 JADE displayed ' in l)
    base.dump(out/'author-clients.json',observations)
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('out','dist','cache','previous','jei','sdk','voice','survey','jade','arch','api'):p.add_argument('--'+k,type=lambda v:Path(v).resolve(),required=True)
    p.add_argument('--fabric-jei',action='store_true');o=p.parse_args();o.handler='Bad Handler::';os.environ['UNITY_FIXTURE_REGISTRY_QA']='true';o.neo_jei=not o.fabric_jei;base.run(o,Extension())
    finish(o.out)
