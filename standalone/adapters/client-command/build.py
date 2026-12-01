"""Package the original 26.2 Fabric client command API with precisely its required accessors."""
import hashlib,io,sys,zipfile
from pathlib import Path
outer,out=map(Path,sys.argv[1:])
with zipfile.ZipFile(outer) as umbrella:
    data=umbrella.read("META-INF/jars/fabric-command-api-v2-3.1.0+00cb03469e.jar")
assert hashlib.sha256(data).hexdigest()=="008f9f7a3a4af755ce8272ba623a20d94ef5ccca870fcfd37f25be899a65f64a"
with zipfile.ZipFile(io.BytesIO(data)) as module, zipfile.ZipFile(out,"w") as jar:
    for name in sorted(module.namelist()):
        if (name.endswith(".class") and ("/client/command/v2/" in name or "/command/client/" in name or name.endswith("/HelpCommandAccessor.class"))) or name.startswith("LICENSE-"):
            jar.writestr(zipfile.ZipInfo(name),module.read(name),compress_type=zipfile.ZIP_DEFLATED)
