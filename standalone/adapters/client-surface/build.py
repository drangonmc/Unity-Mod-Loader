"""Extract the 26.2 upstream screen API, HUD implementation and Fabric Loader metadata types."""
import sys,zipfile,io,hashlib
from pathlib import Path
api,loader,dest=map(Path,sys.argv[1:])
def verify(p,expected):
    if hashlib.sha256(p.read_bytes()).hexdigest()!=expected:raise ValueError(p.name)
verify(api,"1083ce79231f9d358d7b172dd43553234e2f3834993a3ae42a1ec976af5ce418");verify(loader,"73eed8c34bbad0320a2a3cba5346351e822f74f82b3f3c060574068474132958")
with zipfile.ZipFile(api) as outer,zipfile.ZipFile(loader) as upstream,zipfile.ZipFile(dest,"w") as result:
    def write(n,data):result.writestr(zipfile.ZipInfo(n),data,compress_type=zipfile.ZIP_DEFLATED)
    for module in ("fabric-screen-api-v1","fabric-rendering-v1","fabric-resource-conditions-api-v1","fabric-resource-loader-v1"):
        entry,=[n for n in outer.namelist() if n.startswith("META-INF/jars/"+module+"-")]
        with zipfile.ZipFile(io.BytesIO(outer.read(entry))) as jar:
            for n in sorted(jar.namelist()):
                if n.endswith(".class") and (module in ("fabric-screen-api-v1","fabric-resource-conditions-api-v1") or "/ResourceReloaderKeys" in n or "/hud/" in n or "RenderPipeline" in n or "PictureInPicture" in n or n.endswith(("/HudMixin.class","/HudAccessor.class","/GuiRendererExtensions.class","/GuiRendererMixin.class","/GuiRendererDrawAccessor.class","/StagedVertexBufferDrawAccessor.class"))) or n.startswith("LICENSE-"):
                    write(n,jar.read(n))
    prefix="net/fabricmc/loader/api/metadata/"
    for n in sorted(upstream.namelist()):
        if n.startswith(prefix) and n[len(prefix):].split(".")[0].split("$")[0] in {"Person","ModOrigin","ContactInformation","ModEnvironment"} or n=="LICENSE":
            write(n,upstream.read(n))
