"""Extract the 26.2 upstream screen API, HUD implementation and Fabric Loader metadata types."""
import sys,zipfile,io,hashlib
from pathlib import Path
api,loader,dest=map(Path,sys.argv[1:])
def verify(p,expected):
    if hashlib.sha256(p.read_bytes()).hexdigest()!=expected:raise ValueError(p.name)
verify(api,"e5b858ceb13290c274e31cb888ff5a1a40cb91067e7ffab0b5b775aec51e216a");verify(loader,"93044e4dd46de5d8136701292f05e868da096d2c9fddb4793e4fdbcc63efc695")
with zipfile.ZipFile(api) as outer,zipfile.ZipFile(loader) as upstream,zipfile.ZipFile(dest,"w") as result:
    def write(n,data):result.writestr(zipfile.ZipInfo(n),data,compress_type=zipfile.ZIP_DEFLATED)
    for module in ("fabric-screen-api-v1","fabric-rendering-v1","fabric-resource-conditions-api-v1","fabric-resource-loader-v1","fabric-command-api-v2"):
        entry,=[n for n in outer.namelist() if n.startswith("META-INF/jars/"+module+"-")]
        with zipfile.ZipFile(io.BytesIO(outer.read(entry))) as jar:
            for n in sorted(jar.namelist()):
                if n.endswith(".class") and (module in ("fabric-screen-api-v1","fabric-resource-conditions-api-v1") or n=="net/fabricmc/fabric/mixin/client/rendering/ClientTooltipComponentMixin.class" or "/ResourceReloaderKeys" in n or "/hud/" in n or "RenderPipeline" in n or "PictureInPicture" in n or n.endswith(("/ArgumentTypeRegistry.class","/ArgumentTypeInfosAccessor.class","/ClientTooltipComponentCallback.class","/BlockColorRegistry.class","/BlockTintsFactory.class","/BlockColorRegistryImpl.class","/BlockColorsMixin.class","/HudMixin.class","/HudAccessor.class","/GuiRendererExtensions.class","/GuiRendererMixin.class","/GuiRendererDrawAccessor.class","/StagedVertexBufferDrawAccessor.class"))) or n.startswith("LICENSE-"):
                    write(n,jar.read(n))
    prefix="net/fabricmc/loader/api/metadata/"
    for n in sorted(upstream.namelist()):
        if n.startswith(prefix) and n[len(prefix):].split(".")[0].split("$")[0] in {"Person","ModOrigin","ContactInformation","ModEnvironment"} or n=="net/fabricmc/loader/api/EntrypointException.class":
            write(n,upstream.read(n))

    write("META-INF/LICENSE_fabric-loader",upstream.read("LICENSE_fabric-loader"))
