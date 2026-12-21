"""Reproduce the lightweight common API slice directly from the locked Fabric distribution."""
import hashlib, io, json, zipfile
from pathlib import Path
ROOT=Path(__file__).resolve().parents[4]
LIB=ROOT/"standalone/lib"
def build():
    bundle=ROOT/"standalone/vendor/fabric-api-0.161.0+26.2.jar"
    if hashlib.sha256(bundle.read_bytes()).hexdigest()!="e5b858ceb13290c274e31cb888ff5a1a40cb91067e7ffab0b5b775aec51e216a":
        raise ValueError("Changed Fabric API input")
    entries={}
    allowed={
        "fabric-transfer-api-v1":("api/transfer/v1/transaction/","impl/transfer/transaction/","impl/transfer/TransferApiImpl",
            "api/transfer/v1/storage/","api/transfer/v1/fluid/FluidConstants"),
        "fabric-convention-tags-v2":("api/tag/convention/v2/","impl/tag/convention/v2/TagRegistration"),
        "fabric-serialization-api-v1":("api/serialization/v1/MoreCodecs","impl/serialization/SpecialCodecs"),
        "fabric-message-api-v1":("api/message/v1/ServerMessageEvents",),
        "fabric-entity-events-v1":("api/entity/event/v1/ServerEntityCombatEvents","api/entity/event/v1/ServerEntityLevelChangeEvents"),
    }
    with zipfile.ZipFile(bundle) as z:
        for k in sorted(z.namelist()):
            if not k.endswith(".jar"):continue
            with zipfile.ZipFile(io.BytesIO(z.read(k))) as child:
                mid=json.loads(child.read("fabric.mod.json"))["id"]
                if mid not in allowed:continue
                for name in child.namelist():
                    if name.startswith("LICENSE-"):entries[name]=child.read(name)
                    path=name.removeprefix("net/fabricmc/fabric/")
                    if not name.endswith(".class") or name.endswith(("package-info.class","SingleVariantItemStorage.class","SidedStorageBlockEntity.class")):continue
                    if path.startswith(allowed[mid]):entries[name]=child.read(name)
    if len([n for n in entries if n.startswith("LICENSE-")])!=len(allowed):raise ValueError("Incomplete module inventory")
    data=io.BytesIO()
    with zipfile.ZipFile(data,"w") as z:
        for name,value in sorted(entries.items()):
            info=zipfile.ZipInfo(name,(2026,1,1,0,0,0));info.create_system=3
            z.writestr(info,value,compress_type=zipfile.ZIP_STORED)
    return data.getvalue()
if __name__=="__main__":
    print(hashlib.sha256(build()).hexdigest())
