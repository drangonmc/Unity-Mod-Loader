"""Build a deterministic, offline, relinkable distribution from the verified compiler output."""
import argparse
import io
import hashlib
import json
import re
import shutil
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
FIXED = (2026, 1, 1, 0, 0, 0)


def digest(data):
    return hashlib.sha256(data).hexdigest()


def add(archive, name, data):
    archive.writestr(zipfile.ZipInfo(name, FIXED), data, compress_type=zipfile.ZIP_DEFLATED)


def manifest(original, paths):
    # Manifest continuation lines count bytes. All runtime dependency names are ASCII.
    main, rest = original.split(b"\r\n\r\n", 1)
    line = ("Class-Path: " + " ".join(paths)).encode("ascii")
    chunks = [line[i:i+68] for i in range(0,len(line),68)]
    return main + b"\r\n" + b"\r\n ".join(chunks) + b"\r\n\r\n" + rest


def production_classes():
    roots=[ROOT/"standalone/src/main/java",ROOT/"src/main/java",ROOT/"src/plugin/java"]
    roots.extend(folder for folder in (ROOT/"standalone/adapters").glob("*/src") if folder.parent.name!="editregions")
    sources={}
    for folder in roots:
        for file in folder.rglob("*.java"):
            sources[file.relative_to(folder).as_posix()[:-5]]=file
    return sources


def assemble(engine, dest):
    dest.mkdir(parents=True,exist_ok=True)
    core=dest/engine.name
    paths=[]
    external={}
    removed=set()
    suppliers={}
    lib=ROOT/"standalone/lib"
    for line in (lib/"SHA256SUMS").read_text("utf8").splitlines():
        sha,name=line.split("  ")
        source=lib/name
        data=source.read_bytes()
        if digest(data)!=sha:
            raise ValueError("Changed SDK input "+name)
        with zipfile.ZipFile(source) as jar:
            for entry in jar.namelist():
                if entry.endswith(".class") and not entry.startswith("META-INF/"):
                    suppliers[entry]=name
            # Platform compatibility slices stay in the core, alongside their compiled sources.
            if name.startswith("unity-") or name.startswith("fabric-api-base-"):
                continue
            if name.startswith("sponge-mixin-"):
                # Keep Unity's service selection and leave annotation processors out of runtime.
                cleaned=io.BytesIO()
                with zipfile.ZipFile(cleaned,"w") as runtime:
                    for key in sorted(jar.namelist()):
                        if key.endswith("/") or key.startswith(("org/spongepowered/tools/","META-INF/services/")):
                            continue
                        add(runtime,key,jar.read(key))
                data=cleaned.getvalue()
            path="libraries/runtime/"+name
            external[path]=data
            paths.append(path)
            for key in jar.namelist():
                if key.endswith(".class") or key.startswith("org/openjdk/nashorn/"):
                    removed.add(key)
    source_map=production_classes()
    index={}
    with zipfile.ZipFile(engine) as flat:
        names=set(flat.namelist())
        for key in sorted(names):
            if key.endswith(".jar") and key.startswith("META-INF/unity/"):
                name="libraries/"+key[len("META-INF/unity/"):]
                external[name]=flat.read(key)
                removed.add(key)
        for path,data in sorted(external.items()):
            target=dest/path
            target.parent.mkdir(parents=True,exist_ok=True)
            if target.exists() and digest(target.read_bytes())!=digest(data):
                raise ValueError("Use an empty distribution directory: "+str(target))
            if not target.exists():target.write_bytes(data)
            index[path]=digest(data)
        archive=core.with_suffix(".jar.part")
        with zipfile.ZipFile(archive,"w") as jar:
            add(jar,"META-INF/MANIFEST.MF",manifest(flat.read("META-INF/MANIFEST.MF"),paths))
            add(jar,"META-INF/unity/runtime.sha256","".join(f"{sha}  {name}\n" for name,sha in index.items()).encode())
            for key in sorted(names-removed-{"META-INF/MANIFEST.MF"}):
                add(jar,key,flat.read(key))
        archive.replace(core)

    src=ROOT/"standalone/vendor/corresponding-sources"
    source_hashes=json.loads((src/"sources.json").read_bytes())
    (dest/"sources").mkdir(exist_ok=True)
    for name,origin in source_hashes.items():
        if Path(name).name!=name or digest((src/name).read_bytes())!=origin["sha256"]:
            raise ValueError("Invalid corresponding source "+name)
        with zipfile.ZipFile(src/name) as archive:
            if archive.testzip() is not None or not any(f.endswith(".java") for f in archive.namelist()):
                raise ValueError("No Java sources in "+name)
        shutil.copyfile(src/name,dest/"sources"/name)
    shutil.copyfile(src/"sources.json",dest/"sources/sources.json")
    components=[]
    classes=[]
    def nested(jar,parent,depth):
        for key in sorted(k for k in jar.namelist() if k.endswith(".jar")):
            if depth>6:raise ValueError("Nested archive depth: "+key)
            name=parent+"!/"+key
            data=jar.read(key)
            with zipfile.ZipFile(io.BytesIO(data)) as child:
                components.append({"type":"library","name":Path(key).name,"bom-ref":name,
                    "hashes":[{"alg":"SHA-256","content":digest(data)}],
                    "properties":[{"name":"unity:container","value":parent}]})
                for entry in sorted(child.namelist()):
                    if entry.endswith(".class"):
                        classes.append((name,entry,digest(child.read(entry)),name))
                nested(child,name,depth+1)
    for path in [core,*[dest/name for name in sorted(index)]]:
        name=path.relative_to(dest).as_posix()
        sha=digest(path.read_bytes())
        with zipfile.ZipFile(path) as jar:
            if jar.testzip() is not None:raise ValueError("Corrupt JAR "+name)
            nested(jar,name,1)
            members=set(jar.namelist())
            licenses=sorted(k for k in members if re.search(r"(^|/)(LICENSE|NOTICE|COPYING)",k,re.I) and not k.endswith("/"))
            components.append({"type":"library","name":path.name,"bom-ref":name,"hashes":[{"alg":"SHA-256","content":sha}],
                "properties":[{"name":"unity:path","value":name},{"name":"unity:license-files","value":",".join(licenses)}]})
            for entry in sorted(members):
                if not entry.endswith(".class"):continue
                key=entry[:-6].split("$",1)[0]
                if path==core and entry.startswith("org/spongepowered/tools/"):raise ValueError(entry)
                if path==core:
                    source=source_map.get(key)
                    if source is not None:
                        owner=source.relative_to(ROOT).as_posix()
                        raw=source.read_bytes()
                        if b"lgpl" in raw.lower() or b"lesser general public" in raw.lower():
                            if jar.read("META-INF/unity-sources/"+key+".java")!=raw:
                                raise ValueError("Source mismatch "+entry)
                    elif "META-INF/unity-sources/"+key+".java" in members:
                        owner="META-INF/unity-sources/"+key+".java"
                    else:
                        owner=suppliers.get(entry)
                        if not owner:raise ValueError("Unattributed class "+entry)
                        with zipfile.ZipFile(lib/owner) as supplier:
                            if supplier.read(entry)!=jar.read(entry):raise ValueError("Upstream class changed "+entry)
                else:
                    owner=name
                classes.append((name,entry,digest(jar.read(entry)),owner))
    (dest/"SBOM.cdx.json").write_text(json.dumps({"bomFormat":"CycloneDX","specVersion":"1.5","version":1,
            "components":components},ensure_ascii=False,indent=2)+"\n","utf8",newline="\n")
    (dest/"class-origins.tsv").write_text("container\tclass\tsha256\torigin\n"+"".join("\t".join(row)+"\n" for row in classes),"utf8",newline="\n")
    for file in ["LICENSE","NOTICE.md",*[p.name for p in ROOT.glob("*.cmd")],*[p.name for p in ROOT.glob("*.sh")]]:
        shutil.copyfile(ROOT/file,dest/file)
    for name in ["README.md","MAINTENANCE.md","standalone/tests/reference/release100/AUDIT.md",
                 "standalone/tests/reference/release100/review-status.tsv","standalone/tests/reference/release100/ReloadChecks.md",
                 "tools/unity.py","standalone/beta-gameplay.json","standalone/forge-content.json","standalone/forge-containers.json",
                 "standalone/ecosystem.json","standalone/creative-content.json","standalone/forge-samples.json"]:
        target=dest/name
        target.parent.mkdir(parents=True,exist_ok=True)
        if name=="README.md":
            target.write_text((ROOT/name).read_text("utf8").split("## 0.7.2 Beta 历史候选")[0],"utf8",newline="\n")
        elif name=="MAINTENANCE.md":
            head=(ROOT/name).read_text("utf8").split("## 0.7.2 Beta 本地候选")[0]
            target.write_text(head,"utf8",newline="\n")
        else:shutil.copyfile(ROOT/name,target)
    verify(dest)
    return core


def verify(folder):
    """Independent reverse walk. No missing, extra, duplicate or silently edited JAR or class."""
    core,=folder.glob("unity-loader-*.jar")
    rows=(folder/"class-origins.tsv").read_text("utf8").splitlines()[1:]
    index={}
    for row in rows:
        name,key,sha,owner=row.split("\t")
        if not owner or (name,key) in index:raise ValueError(row)
        index[name,key]=sha
    components=json.loads((folder/"SBOM.cdx.json").read_bytes())["components"]
    bom={entry["bom-ref"]:entry["hashes"][0]["content"] for entry in components}
    if len(components)!=len(bom):raise ValueError("Duplicate SBOM record")
    with zipfile.ZipFile(core) as jar:
        for line in jar.read("META-INF/unity/runtime.sha256").decode().splitlines():
            sha,name=line.split("  ")
            if bom.get(name)!=sha:raise ValueError(name)
    def walk(name,data):
        if bom.pop(name,None)!=digest(data):raise ValueError("Unexpected binary "+name)
        with zipfile.ZipFile(io.BytesIO(data)) as jar:
            for info in jar.infolist():
                key=info.filename
                if key.startswith("org/spongepowered/tools/") or "org.eclipse.sisu.inject" in name:
                    raise ValueError("Excluded runtime member "+name+" "+key)
                if key.endswith(".class") and index.pop((name,key),None)!=digest(jar.read(info)):
                    raise ValueError(name+"!/"+key)
                if key.endswith(".jar"):walk(name+"!/"+key,jar.read(info))
    for file in [core,*(folder/"libraries").rglob("*.jar")]:
        walk(file.relative_to(folder).as_posix(),file.read_bytes())
    if index or bom:raise ValueError("Unmatched records "+str(list(index)[:5])+str(list(bom)[:5]))
    for name,row in json.loads((folder/"sources/sources.json").read_bytes()).items():
        if digest((folder/"sources"/name).read_bytes())!=row["sha256"]:raise ValueError(name)
    return dict(classes=len(rows),archives=len(components),core=digest(core.read_bytes()))

def package(folder, target):
    verify(folder)
    files=sorted(f for f in folder.rglob("*") if f.is_file())
    with zipfile.ZipFile(target,"w") as archive:
        for name in ("plugins/","standalone-instance/mods/"):add(archive,name,b"")
        for f in files:
            entry=zipfile.ZipInfo(f.relative_to(folder).as_posix(),FIXED)
            entry.create_system=3
            entry.external_attr=(0o100755 if f.suffix==".sh" else 0o100644)<<16
            archive.writestr(entry,f.read_bytes(),compress_type=zipfile.ZIP_DEFLATED)
    with zipfile.ZipFile(target) as archive:
        if archive.testzip() is not None:raise ValueError("Invalid distribution")
        for f in files:
            if archive.read(f.relative_to(folder).as_posix())!=f.read_bytes():raise ValueError(f.name)


if __name__=="__main__":
    parser=argparse.ArgumentParser()
    parser.add_argument("engine",type=Path)
    parser.add_argument("folder",type=Path)
    parser.add_argument("--zip",type=Path)
    options=parser.parse_args()
    print(assemble(options.engine,options.folder))
    if options.zip:package(options.folder,options.zip)
