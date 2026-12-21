"""Run a normal Forge mod built against the original SPI, under the candidate on MC 26.2."""
from pathlib import Path
import argparse,json,os,shutil,subprocess,sys,zipfile
HERE=Path(__file__).resolve().parent
sys.path.insert(0,str(HERE.parents[1]))
import acceptance
def run(o):
    o.out.mkdir()
    classes=o.out/"classes";classes.mkdir()
    libs=[o.spi,*[o.sdk/n for n in ("forge.jar","fmlloader.jar","fmlcore.jar","javafmllanguage.jar","bus.jar")],
          o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    subprocess.run(["javac","--release","25","-proc:none","-cp",os.pathsep.join(map(str,libs+[HERE.parents[3]/"standalone/lib/maven-artifact-3.9.6.jar"])),
                    "-d",classes,HERE/"MetadataMod.java"],check=True)
    mods=o.out/"mods";mods.mkdir()
    fixture=mods/"independent.jar"
    with zipfile.ZipFile(fixture,"w") as z:
        z.writestr("META-INF/mods.toml",'''modLoader="javafml"
loaderVersion="[60,)"
license="MIT"
[[mods]]
modId="metadata61"
version="1.0"
logoFile="icon.png"
logoBlur=false
displayURL="https://example.org/test"
[modproperties.metadata61]
check=true
[[dependencies.metadata61]]
modId="minecraft"
mandatory=true
versionRange="[26.2-,26.3)"
ordering="NONE"
side="BOTH"
''')
        for c in classes.rglob("*.class"):z.write(c,c.relative_to(classes).as_posix())
    shutil.copy2(o.eula,o.out/"eula.txt")
    (o.out/"server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nlevel-type=minecraft:flat\nview-distance=2\nsimulation-distance=2\ngenerate-structures=false\n")
    acceptance.EVIDENCE=o.out
    bundle=o.cache/"mojang-server-26.2.jar"
    s=acceptance.Server(o.out,"metadata",o.engine,bundle,o.cache)
    try:
        line=s.expect("U61 METADATA ",100);s.expect("Standalone ready",180)
    finally:s.close()
    (o.out/"result.json").write_text(json.dumps({"engine":acceptance.digest(o.engine),"fixture":acceptance.digest(fixture),"checked":line},indent=2),"utf8")
if __name__=="__main__":
    parser=argparse.ArgumentParser()
    for key in ("out","engine","sdk","cache","eula","spi"):parser.add_argument("--"+key,type=lambda s:Path(s).resolve(),required=True)
    run(parser.parse_args())

