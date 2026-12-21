"""Find release bytecode references to actual author-owned types and literal mod/plugin IDs."""
import argparse, hashlib, io, json, re, tomllib, zipfile
from pathlib import Path

# Public contracts and commonly shaded libraries have their own owners.
PLATFORM=('java/','javax/','jdk/','sun/','net/minecraft/','net/minecraftforge/','net/neoforged/','net/fabricmc/','com/mojang/','org/bukkit/','io/papermc/','com/destroystokyo/','org/spongepowered/','org/objectweb/','org/apache/','org/jetbrains/','kotlin/','kotlinx/','org/slf4j/','org/joml/','org/yaml/','com/google/','com/electronwill/','com/llamalad7/','net/kyori/','it/unimi/','io/netty/','org/checkerframework/','mc/unity/')
def constants(data):
    size=int.from_bytes(data[8:10],'big');off=10;i=1;utf={};strings=[]
    while i<size:
        tag=data[off];off+=1
        if tag==1:
            n=int.from_bytes(data[off:off+2],'big');off+=2;utf[i]=data[off:off+n].decode('utf8','replace');off+=n
        elif tag in (5,6):off+=8;i+=1
        elif tag in (3,4,9,10,11,12,17,18):off+=4
        elif tag==15:off+=3
        elif tag in (7,8,16,19,20):
            if tag==8:strings.append(int.from_bytes(data[off:off+2],'big'))
            off+=2
        else:raise ValueError(('unknown constant',tag))
        i+=1
    return utf.values(),[utf[k] for k in strings]

def audit(engine,inputs,corpus):
    types={};ids=set();authors={}
    manifest=json.loads((inputs.parents[1]/'inputs.json').read_bytes())
    listed=[]
    for folder,values in [('mods',manifest['matrix']['server']),('plugins',manifest['plugins'])]:
        for name,sha in values.items():
            jar=inputs/folder/name
            with jar.open('rb') as stream:
                if hashlib.file_digest(stream,'sha512').hexdigest()!=sha:raise ValueError('Changed author input '+name)
            listed.append(jar)
    for p in [*listed,*sorted(corpus.glob('*/*.jar'))]:
        if p.name in authors:continue
        with zipfile.ZipFile(p) as z:
            names=z.namelist();declared=set()
            for f in ('META-INF/mods.toml','META-INF/neoforge.mods.toml'):
                if f in names:declared.update(m['modId'] for m in tomllib.loads(z.read(f).decode('utf-8-sig'))['mods'])
            if 'fabric.mod.json' in names:declared.add(json.loads(z.read('fabric.mod.json'),strict=False)['id'])
            for f in ('paper-plugin.yml','plugin.yml'):
                if f in names:
                    match=re.search(r'(?m)^name:\s*["\']?([\w. -]+)',z.read(f).decode('utf-8-sig','replace'))
                    if match:declared.add(match[1].strip())
            if not declared:continue
            authors[p.name]=sorted(declared);ids.update(declared)
            for n in names:
                if n.endswith('.class') and '/' in n and not n.startswith((*PLATFORM,'META-INF/')):types.setdefault(n[:-6],set()).add(p.name)
    refs=[];literals=[];archives=0;classes=0
    def visit(z,archive):
        nonlocal archives,classes
        archives+=1
        for n in z.namelist():
            if n.endswith('.jar'):
                with zipfile.ZipFile(io.BytesIO(z.read(n))) as sub:visit(sub,archive+'!'+n)
            if not n.endswith('.class'):continue
            # Include Unity implementation, Craft facades and platform surfaces in Unity-owned archives.
            if archive not in ('engine','engine!META-INF/unity/bukkit/unity-bukkit.jar') or not n.startswith(('mc/unity/','org/bukkit/craftbukkit/','net/neoforged/','net/minecraftforge/','net/fabricmc/')):continue
            classes+=1;utf,strings=constants(z.read(n))
            for s in set(utf):
                for token in {s.replace('.','/'),*re.findall(r'L([\w/$]+);',s)}:
                    if token in types:refs.append([n,token,sorted(types[token])])
            literals.extend([n,s] for s in set(strings)&ids)
    with zipfile.ZipFile(engine) as z:visit(z,'engine')
    return dict(authorFiles=len(authors),authorTypes=len(types),ids=len(ids),archives=archives,inspectedImplementationClasses=classes,typeReferences=refs,exactIdLiterals=literals)
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for k in ('engine','inputs','corpus','out'):p.add_argument(k,type=Path)
    o=p.parse_args();result=audit(o.engine,o.inputs,o.corpus)
    o.out.write_text(json.dumps(result,ensure_ascii=False,indent=2)+'\n','utf8')
    print({k:v if not isinstance(v,list) else len(v) for k,v in result.items()})
