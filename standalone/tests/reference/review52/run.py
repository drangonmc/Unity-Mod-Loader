"""Retain the accepted 26.2 matrix and replace the Forge Voice Chat jar with the author's NeoForge distribution."""
import argparse,importlib.util,json,shutil,sys,zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
def load(name,file):
    spec=importlib.util.spec_from_file_location(name,file);mod=importlib.util.module_from_spec(spec);spec.loader.exec_module(mod);return mod
base=load('review51',HERE.parent/'review51/run.py')
class Extension:
    def prepare(self,o,root,engine):
        # Verify the replacement against the frozen 50-JAR corpus manifest.
        corpus=json.loads((o.survey/'result.json').read_bytes())['groups']['neoforge']['jars']
        assert base.acceptance.digest(o.voice)==corpus[o.voice.name]
        inputs=json.loads((o.out/'inputs.json').read_bytes())
        sdk=[o.sdk/n for n in ('neo.jar','neo-loader.jar','neo-bus.jar','dist.jar','forge.jar','bus.jar','fmlcore.jar','fmlloader.jar','javafmllanguage.jar','fabric-loader.jar')]
        home=o.cache/'client-home'
        sdk.extend([o.voice,engine,home/'versions/26.2/26.2.jar',*sorted((home/'libraries').rglob('*.jar'))])
        maker=load('builder',HERE.parent/'review30/run.py');maker.HERE=HERE
        probe=o.out/'contracts52.jar'
        authors=['Contracts.java','VoicePlugin.java']
        if o.jade:authors.append('JadePlugin.java');sdk.insert(0,o.jade)
        maker.fixture(authors,sdk,'META-INF/neoforge.mods.toml','modLoader="javafml"\nloaderVersion="[4,)"\nlicense="MIT"\n[[mods]]\nmodId="unity52"\nversion="1"\n',probe)
        with zipfile.ZipFile(probe,'a') as z:
            z.writestr('data/unity52/worldgen/placed_feature/marker.json',json.dumps(dict(feature='minecraft:pile_pumpkin',placement=[dict(type='minecraft:count',count=0)])))
            for id,body in [('marker',dict(type='neoforge:add_features',biomes='minecraft:plains',features='unity52:marker',step='vegetal_decoration')),('color',dict(type='unity52:color')),('pigs',dict(type='neoforge:add_spawns',biomes='minecraft:plains',spawners=[dict(type='minecraft:pig',weight=37,minCount=2,maxCount=3)]))]:
                z.writestr('data/unity52/neoforge/biome_modifier/'+id+'.json',json.dumps(body))
        forge=o.out/'config52.jar'
        maker.fixture('ForgeOptions.java',sdk,'META-INF/mods.toml','modLoader="javafml"\nloaderVersion="[65,)"\nlicense="MIT"\n[[mods]]\nmodId="unity52config"\nversion="1"\n',forge)
        optional=o.out/'optional52.jar'
        maker.fixture('OptionalMix.java',sdk,'fabric.mod.json',json.dumps(dict(schemaVersion=1,id='unity52optional',version='1',suggests={'amecs_key_modifiers':'*'},mixins=['unity52-optional.json'])),optional)
        with zipfile.ZipFile(optional,'a') as z:z.writestr('unity52-optional.json',json.dumps(dict(required=True,package='qa.unity52.optional',compatibilityLevel='JAVA_25',client=['OptionalMix'],server=['OptionalMix'])))
        for name,selected in inputs['matrix'].items():
            mods=root/name/'mods';old,=[n for n in selected if 'voicechat-forge' in n]
            assert base.acceptance.digest(mods/old,'sha512')==selected.pop(old)
            (mods/old).unlink();shutil.copy2(o.voice,mods/o.voice.name);selected[o.voice.name]=base.acceptance.digest(o.voice,'sha512');shutil.copy2(probe,mods);shutil.copy2(forge,mods);shutil.copy2(optional,mods)
        if o.jade:
            assert base.acceptance.digest(o.jade)==corpus[o.jade.name]
            for name,selected in inputs['matrix'].items():
                mods=root/name/'mods';prior,=[v for v in selected if 'jade-' in v.lower() and 'fabric' in v.lower()]
                assert base.acceptance.digest(mods/prior,'sha512')==selected.pop(prior)
                (mods/prior).unlink();shutil.copy2(o.jade,mods/o.jade.name);selected[o.jade.name]=base.acceptance.digest(o.jade,'sha512')
            inputs['originalNeoJade']={'file':o.jade.name,'sha256':base.acceptance.digest(o.jade)}
        inputs['originalNeoVoice']={'file':o.voice.name,'sha256':base.acceptance.digest(o.voice),'sha512':base.acceptance.digest(o.voice,'sha512')}
        base.dump(o.out/'inputs.json',inputs)
    def online(self,o,server,first,clients):
        phase='fresh' if first else 'restart'
        row={'server':server.send('unity52check','U52 SERVER scan=',30).strip()}
        expected='FIRST 7 red' if first else 'SECOND 41 blue'
        row['forgeConfig']=server.send('unity52forgeconfig','U52 CONFIG '+expected,20).strip()
        for who in base.beta25.NAMES:
            log=o.out/(phase+who+'-client.log')
            base.eventually(lambda:'U52 CLIENT tick=2/1/1 synchronizedWater=ff12bc61' in log.read_text('utf8',errors='replace'),bool,30)
            row[who]='client pre=2 vanilla=1 post=1, water=ff12bc61'
        text=(o.out/(phase+'.log')).read_text('utf8',errors='replace')
        assert 'U52 VOICE author initialized unity52scan' in text and 'Omitted inactive mixin qa.unity52.optional.OptionalMix' in text
        for who in base.beta25.NAMES:assert 'Sent secret to '+who in text
        if o.jade:
            assert 'U52 JADE common extension discovered' in text
            row['jade']={}
            for who,w in zip(base.beta25.NAMES,clients):
                log=(o.out/(phase+who+'-client.log')).read_text('utf8',errors='replace')
                assert 'Server acknowledged authentication' in log,who
                assert 'U52 JADE client extension discovered' in log and 'Omitted inactive mixin qa.unity52.optional.OptionalMix' in log
                w.act('qaCommand',cmd='jadec config')
                page=base.eventually(lambda:w.act('qaScreen42'),lambda state:'jade' in state['class'].lower(),25)
                assert page['controls']>0
                w.act('qaShot44',label=phase+'-jade')
                shutil.copy2(o.out/'instance'/who/'unity-qa'/(phase+'-jade.png'),o.out/(phase+'-'+who+'-jade.png'))
                row['jade'][who]=page;w.act('qaScreen42',close=True)
        return row
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('out','dist','cache','previous','jei','sdk','voice','survey'):p.add_argument('--'+k,type=lambda v:Path(v).resolve(),required=True)
    p.add_argument('--jade',type=lambda v:Path(v).resolve());o=p.parse_args();base.run(o,Extension())
    observations={}
    for phase in ('fresh','restart'):
        observations[phase]={}
        for who in base.beta25.NAMES:
            lines=(o.out/(phase+who+'-client.log')).read_text('utf8',errors='replace').splitlines()
            for term in ('NoSuchMethodError','NoSuchFieldError','IllegalAccessError','AbstractMethodError','AssertionError','Unsupported NeoForge event or bus'):
                assert not any(term in l for l in lines),(who,phase,term)
            if o.jade:
                observation=next(l for l in lines if 'U52 JADE displayed ' in l)
                observations[phase][who]=observation.strip()
    base.dump(o.out/'author-clients.json',observations)

