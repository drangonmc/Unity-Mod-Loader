import argparse,json,sys
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path.insert(0,str(HERE.parent/"contracts62"))
from compare import compile_jar,harness

def run(o):
    o.out.mkdir(parents=True)
    libs=[*(o.sdk/(name+".jar") for name in ["forge","fmlloader","fmlcore","javafmllanguage","bus","dist"]),o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    meta='modLoader="javafml"\nloaderVersion="[1,)"\nlicense="MIT"\n[[mods]]\nmodId="capreview"\nversion="1"\n'
    jar=compile_jar(o.out/"compile",[HERE/"CapabilityProbe.java"],libs,{"META-INF/mods.toml":meta},"probe.jar")
    o.platform="forge";o.author=[]
    result=harness.pair(o,jar,"CAP63",("official","unity"),lambda host,game:[])
    (o.out/"result.json").write_text(json.dumps(result,indent=2),"utf8")
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for k in ("engine","cache","sdk","eula","reference","out"):p.add_argument("--"+k,type=lambda s:Path(s).resolve(),required=True)
    run(p.parse_args())
