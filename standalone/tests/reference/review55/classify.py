"""Report physical role separately from whether a library wires the callback during construction."""
import argparse,hashlib,json,re,zipfile
from pathlib import Path
def run(o):
    rows=[]
    classes = {
        'fuzs/puzzleslib/neoforge/api/client/data/v2/AbstractSoundProvider':
            ('datagen', 'Client data generation', 'Sound definition provider superclass'),
        'fuzs/puzzleslib/neoforge/api/data/v2/core/DataProviderHelper$1':
            ('datagen', 'Provider registration and later data generation', 'Factory descriptor and createProvider invocation'),
        'fuzs/puzzleslib/neoforge/api/data/v2/core/DataProviderHelper':
            ('datagen', 'Data generation', 'Datapack built-in entries provider'),
        'fuzs/puzzleslib/neoforge/api/data/v2/core/NeoForgeDataProviderContext':
            ('datagen', 'Data generation', 'Resource manager selected by pack type'),
        'fuzs/puzzleslib/neoforge/impl/client/config/NeoForgeConfigurationScreen$CustomConfigurationListScreen':
            ('client', 'Optional configuration UI', 'Configuration list superclass'),
        'fuzs/puzzleslib/neoforge/impl/client/config/NeoForgeConfigurationScreen$CustomConfigurationSectionScreen':
            ('client', 'Optional configuration UI', 'Configuration section superclass'),
        'fuzs/puzzleslib/neoforge/impl/client/core/NeoForgeClientModConstructor':
            ('client', 'Client construction', 'Skull model registration'),
        'fuzs/puzzleslib/neoforge/impl/client/core/context/BuiltInBlockModelsContextNeoForgeImpl':
            ('client', 'Client model bootstrap', 'Block model codec registration'),
        'fuzs/puzzleslib/neoforge/impl/client/core/context/EntitySpectatorShadersContextNeoForgeImpl':
            ('client', 'Client renderer setup', 'Spectator shader registration'),
        'fuzs/puzzleslib/neoforge/impl/client/core/context/ItemModelsContextNeoForgeImpl':
            ('client', 'Client model bootstrap', 'Select item-model property registration'),
        'fuzs/puzzleslib/neoforge/impl/client/event/NeoForgeClientEventInvokers':
            ('client', 'Client callback binding', 'Inventory effect tooltip event'),
        'fuzs/puzzleslib/neoforge/impl/client/renderer/NeoForgeMutableBakedQuad':
            ('client', 'Client model rendering', 'Baked quad normals'),
        'fuzs/puzzleslib/neoforge/impl/core/NeoForgeCommonProxy':
            ('common', 'Gameplay API', 'Player item destruction hook'),
        'fuzs/puzzleslib/neoforge/impl/core/NeoForgeModConstructor':
            ('common', 'Common construction', 'Modify default item components'),
        'fuzs/puzzleslib/neoforge/impl/core/context/BiomeModificationsContextNeoForgeImpl$1':
            ('datagen', 'Data generation in common biome context', 'JSON codec data provider superclass'),
        'fuzs/puzzleslib/neoforge/impl/core/context/EntityAttributesContextNeoForgeImpl':
            ('common', 'Common construction', 'Modify entity attributes'),
        'fuzs/puzzleslib/neoforge/impl/core/context/GameplayContentContextNeoForgeImpl':
            ('common', 'Common construction', 'Vanilla gameplay data map value types'),
        'fuzs/puzzleslib/neoforge/impl/event/NeoForgeEventInvokers':
            ('common', 'Registry lifecycle', 'Registry callback registration'),
        'fuzs/puzzleslib/neoforge/impl/init/NeoForgeRegistryManager':
            ('common', 'Registry lookup', 'Key-based lazy holder reference'),
        'fuzs/puzzleslib/neoforge/impl/item/crafting/NeoForgeCombinedIngredients':
            ('common', 'Recipe API', 'Intersection of ingredients'),
    }
    logs=o.log.read_text('utf8',errors='replace').splitlines();i=next(i for i,s in enumerate(logs) if ' (20 distinct first errors across classes)' in s)
    for line in logs[i+1:i+21]:
        assert line.startswith('  ') and ' in ' in line
        issue,owner=line.strip().rsplit(' in ',1)
        role, when, feature = classes.pop(owner)
        rows.append(dict(index=len(rows)+1,phase=role,when=when,feature=feature,owner=owner,diagnostic=issue))
    assert not classes, classes
    result={'previousEngineSHA256':hashlib.sha256(o.engine.read_bytes()).hexdigest(),'authorArchives':{p.name:hashlib.sha256(p.read_bytes()).hexdigest() for p in [o.library,o.runner]},'sourceLogSHA256':hashlib.sha256(o.log.read_bytes()).hexdigest(),'counts':{k:sum(r['phase']==k for r in rows) for k in ['common','client','datagen']},'errors':rows}
    o.out.write_text(json.dumps(result,ensure_ascii=False,indent=2)+'\n','utf8')
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('engine','log','library','runner','out'):p.add_argument('--'+k,type=Path,required=True)
    run(p.parse_args())
