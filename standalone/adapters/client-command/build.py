"""Package the original 26.2 Fabric client command API with precisely its required accessors."""
import hashlib,io,sys,zipfile
from pathlib import Path
outer,out=map(Path,sys.argv[1:])
with zipfile.ZipFile(outer) as umbrella:
    data=umbrella.read("META-INF/jars/fabric-command-api-v2-3.1.0+00cb03469c.jar")
assert hashlib.sha256(data).hexdigest()=="dead3651770182794807470a109e2d1d06368a71164540e715a918b054d0f887"
with zipfile.ZipFile(io.BytesIO(data)) as module, zipfile.ZipFile(out,"w") as jar:
    for name in sorted(module.namelist()):
        if (name.endswith(".class") and ("/client/command/v2/" in name or "/command/client/" in name or name.endswith("/HelpCommandAccessor.class"))) or name.startswith("LICENSE-"):
            jar.writestr(zipfile.ZipInfo(name),module.read(name),compress_type=zipfile.ZIP_DEFLATED)
