"""Package the publisher's Forge fluid client extension and corresponding source."""
import sys,zipfile,hashlib
from pathlib import Path
sdk,src,dest=map(Path,sys.argv[1:])
assert hashlib.sha256(sdk.read_bytes()).hexdigest()=="92437f25b6eb531b0db000f17b6bff70dec40aceab2370682b7f7e5744aa8a0b"
assert hashlib.sha256(src.read_bytes()).hexdigest()=="6410a96115707898a28224f9c33551cef35f6682fc9c44c86b6229a9a354ef6b"
prefix="net/minecraftforge/client/extensions/common/IClientFluidTypeExtensions"
with zipfile.ZipFile(sdk) as api,zipfile.ZipFile(src) as source,zipfile.ZipFile(dest,"w") as result:
    for n in sorted(api.namelist()):
        if n.endswith(".class") and n[:-6].split("$",1)[0]==prefix:result.writestr(zipfile.ZipInfo(n),api.read(n),compress_type=zipfile.ZIP_DEFLATED)
    result.writestr(zipfile.ZipInfo("META-INF/unity-sources/"+prefix+".java"),source.read(prefix+".java"),compress_type=zipfile.ZIP_DEFLATED)
