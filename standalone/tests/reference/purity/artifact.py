"""Audit production source and every nested JAR; fixture names belong only in acceptance data."""
import argparse, hashlib, io, json, zipfile
from pathlib import Path
ROOT=Path(__file__).resolve().parents[4]
GROUPS={
    'machine-mods':('net/mego/quietquarry','com/guilei12/dronemod','quietquarry','logisticsdrones','MachineModPatches',
                    'com/jaquadro/minecraft/storagedrawers','storagedrawers:',
                    'com/tom/storagemod','toms_storage:'),
    'library-spi':('puzzleslib','unity-puzzles-platform','PuzzlesModules','META-INF/unity/puzzles','dormant-abi.tsv'),
    'data-rules':('tinypipes:', 'optional-data.json'),
    'optional-mixin':('amecs_key_modifiers','de/siphalor/amecs'),
    'flight':('io/github/ladysnake/pal',),
    'regions':('com/sk89q/worldguard','com/bekvon/bukkit/residence','me/ryanhamshire/GriefPrevention','com/simpleclaims/paper','me/angeschossen/lands','cn/lunadeer/dominion'),
    'editor':('com/sk89q/worldedit','worldedit.bukkit.adapter','META-INF/unity/worldedit-','UnityEditRegions'),
    'plugin-internals':('com/earth2me/essentials','BUNDLE_LOADER_EXECUTOR','FutureProgressListener','UUIDMigration'),
    'language-provider':('thedarkcolour/kotlinforforge','KffLanguage','kotlinforforge')
}
def inspect(engine,source):
    count={'archives':0,'classes':0,'productionSourceFiles':0}
    matches={k:[] for k in GROUPS}
    def match(name,data):
        for k,values in GROUPS.items():
            if any(s.encode() in data for v in values for s in (v,v.replace('/','.'))):
                matches[k].append(name)
    def archive(path,z):
        count['archives']+=1
        for m in z.infolist():
            name=path+'!'+m.filename
            match(name,m.filename.encode())
            if m.filename.endswith('.jar'):
                with zipfile.ZipFile(io.BytesIO(z.read(m))) as child:archive(name,child)
            elif m.filename.endswith(('.class','.java','.json','.tsv','.toml')) or 'META-INF/services/' in m.filename:
                count['classes']+=m.filename.endswith('.class')
                match(name,z.read(m))
    with zipfile.ZipFile(engine) as z:
        archive('loader',z)
        sourcePath='META-INF/unity-sources/net/minecraftforge/event/level/BlockEvent.java'
        notice=sourcePath in z.namelist() and 'SPDX-License-Identifier: LGPL-2.1-only' in z.read(sourcePath).decode()
        source_count=0
        missing_sources=[]
        adapter_source_count=0
        if source:
            roots=[ROOT/'standalone/src/main/java',ROOT/'src/main/java',ROOT/'src/plugin/java',*(ROOT/'standalone/adapters').glob('*/src')]
            for directory in roots:
                if directory.parent.name=='editregions':continue
                for file in directory.rglob('*.java'):
                    data=file.read_bytes()
                    license_text=data.lower()
                    if b'lgpl' not in license_text and b'lesser general public' not in license_text:continue
                    key=file.relative_to(directory).as_posix()
                    source_count+=1
                    member='META-INF/unity-sources/'+key
                    if member not in z.NameToInfo or z.read(member)!=data:missing_sources.append(key)
            for row in (ROOT/'standalone/lib/SHA256SUMS').read_text('utf8').splitlines():
                _,filename=row.split('  ',1)
                with zipfile.ZipFile(ROOT/'standalone/lib'/filename) as adapter:
                    for member in adapter.namelist():
                        if member.startswith('META-INF/unity-sources/') and member.endswith('.java'):
                            adapter_source_count+=1
                            if member not in z.NameToInfo or z.read(member)!=adapter.read(member):
                                missing_sources.append(filename+'!'+member)
    if source:
        for directory in ('src/main','src/plugin','standalone/src/main','standalone/adapters'):
            for p in (ROOT/directory).rglob('*.java'):
                if 'editregions' in p.parts:continue  # external reference plugin, checked separately from shipping code
                count['productionSourceFiles']+=1;match(p.relative_to(ROOT).as_posix(),p.read_bytes())
    return dict(sha256=hashlib.sha256(engine.read_bytes()).hexdigest(),**count,forgeBlockSource=notice,checkedLesserGPL=source_count,checkedAdapterSources=adapter_source_count,missingOrChangedSources=missing_sources,matches=matches)
if __name__=='__main__':
    p=argparse.ArgumentParser();p.add_argument('engine',type=Path);p.add_argument('out',type=Path);p.add_argument('--baseline',action='store_true');o=p.parse_args()
    result=inspect(o.engine,not o.baseline)
    o.out.write_text(json.dumps(result,ensure_ascii=False,indent=2)+'\n','utf8')
    print({k:len(v) for k,v in result['matches'].items()},result['archives'],result['classes'],result['forgeBlockSource'])
    if not o.baseline and (any(result['matches'].values()) or result['missingOrChangedSources'] or not result['forgeBlockSource']):raise SystemExit(1)
