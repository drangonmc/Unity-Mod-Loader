from pathlib import Path
import hashlib,sys,zipfile,re
source,out=map(Path,sys.argv[1:])
assert hashlib.sha256(source.read_bytes()).hexdigest()=='d0c5a082e07410aaff9de7ab196aa6b4236002870f9ba3ad5c1260fcce5110ad'
todo=['net/fabricmc/loader/api/ObjectShare','net/fabricmc/loader/impl/ObjectShareImpl','net/fabricmc/loader/api/metadata/ModMetadata','net/fabricmc/loader/api/metadata/ModDependency','net/fabricmc/loader/api/metadata/ModDependency$Kind','net/fabricmc/loader/impl/metadata/ModDependencyImpl','net/fabricmc/loader/api/metadata/version/VersionPredicate','net/fabricmc/loader/api/SemanticVersion','net/fabricmc/loader/api/VersionParsingException','net/fabricmc/loader/impl/util/version/VersionParser'];classes={}
with zipfile.ZipFile(source) as z:
    while todo:
        name=todo.pop()
        if name in classes or name=='net/fabricmc/loader/api/Version':continue
        b=z.read(name+'.class');classes[name]=b
        for dep in re.findall(rb'net/fabricmc/[A-Za-z0-9_$/]+',b):
            ref=dep.decode()
            if 'version' in ref.lower() and ref+'.class' in z.namelist():todo.append(ref)
    license=z.read('LICENSE_fabric-loader')
with zipfile.ZipFile(out,'w') as z:
    for name,b in sorted(classes.items()):z.writestr(zipfile.ZipInfo(name+'.class'),b)
    z.writestr(zipfile.ZipInfo('META-INF/LICENSE_fabric-loader'),license)
