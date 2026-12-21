"""Use one unmodified test-plugin JAR on Paper and Unity with genuine remote clients."""
import argparse,json,os,re,shutil,sys,zipfile,socket
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path[:0]=[str(HERE.parent/"contracts62"),str(HERE.parents[1])]
from compare import compile_jar,acceptance
import content

def run(o):
    o.out.mkdir(parents=True)
    api=[*sorted((HERE.parents[2]/"vendor/bukkit").glob("*.jar")),*sorted((o.cache/"libraries").rglob("*.jar"))]
    jar=compile_jar(o.out/"compile",[HERE/"Contract.java"],api,{"plugin.yml":"name: ContractProbe\nmain: qa.review63.Contract\nversion: '1'\napi-version: '26.2'\ncommands: {u63: {}}\n"},"contract.jar")
    bundle=o.cache/"mojang-server-26.2.jar"; engine=next(o.build.glob("unity-loader*.jar"))
    result=dict(engine=acceptance.digest(engine),plugin=acceptance.digest(jar),cases={})
    for role in o.roles.split(","):
        game=o.out/role;plugins=game/"plugins";plugins.mkdir(parents=True)
        shutil.copy2(jar,plugins/jar.name);shutil.copy2(o.eula,game/"eula.txt")
        with socket.socket() as sock:sock.bind(("127.0.0.1",0));port=sock.getsockname()[1]
        (game/"server.properties").write_text(f"server-ip=127.0.0.1\nserver-port={port}\nonline-mode=false\nenforce-secure-profile=false\nspawn-protection=0\nlevel-type=minecraft:flat\nview-distance=2\nsimulation-distance=2\ngenerate-structures=false\n")
        cmd=["java","-XX:ActiveProcessorCount=3","-Xmx1600m","-Dstdout.encoding=UTF-8","-Dstderr.encoding=UTF-8"]
        if role=="paper":
            with zipfile.ZipFile(o.paper) as z:sha,_,name=z.read("META-INF/download-context").decode().strip().split()
            assert acceptance.digest(bundle)==sha;(game/"cache").mkdir();shutil.copy2(bundle,game/"cache"/name)
            cmd+=["-jar",str(o.paper),"nogui"]
        else:cmd+=["-Dmc.unity.pluginsDir="+str(plugins),"-jar",str(engine),"--server-jar",str(bundle),"--runtime-dir",str(o.cache),"nogui"]
        acceptance.EVIDENCE=content.EVIDENCE=game;s=acceptance.Server(game,"server",engine,bundle,o.cache,cmd)
        def check(command,marker):
            line=s.send(command,marker+"|U63_FAILED",35)
            assert marker in line,line
        try:
            s.expect("Standalone ready" if role=="unity" else r"Done \(",150)
            import time
            deadline=time.monotonic()+20
            while "U63_REGISTERED" not in (game/"server.log").read_text("utf8",errors="replace"):
                if time.monotonic()>deadline:raise AssertionError("Timed registration did not complete")
                time.sleep(.1)
            check("u63","U63_API_PASS");check("u63dynamic","U63_DYNAMIC")
            cg=game/"client";native=cg/"unity-mods";native.mkdir(parents=True)
            if role=="unity":
                graphics=compile_jar(game/"compile-graphics",[HERE/"GraphicsService.java"],[engine],
                    {"META-INF/neoforge.mods.toml":'modLoader="javafml"\nloaderVersion="[1,)"\nlicense="MIT"\n[[mods]]\nmodId="graphicsprobe"\nversion="1"\n',
                     "META-INF/services/net.neoforged.neoforgespi.earlywindow.GraphicsBootstrapper":"qa.review63.GraphicsService\n"},"graphics.jar")
                (cg/"mods").mkdir();shutil.copy2(graphics,cg/"mods"/graphics.name)
            shutil.copy2(o.build/"unity-client-witness.jar",native);shutil.copy2(o.options,cg/"options.txt")
            w=content.Window(o.cache/"client-home",cg,"window",port,engine,"UiWitness")
            try:
                state=w.act("status",timeout=160);assert state["remote"] and not state["visible"]
                got=w.act("qaServerCompletions63",command="/u63 u63client")
                assert "u63server" in got["choices"] and got["tree"],got
                check("u63 open","U63_MENU_PASS")
                w.act("menuClose")
                for command in ("forceload add 0 0","fill 1 198 1 8 198 9 stone","setblock 4 199 6 chest[facing=north,type=left]","setblock 5 199 6 chest[facing=north,type=right]","tp UiWitness 4.5 199 3.6"):
                    s.send(command)
                from gameplay import eventually
                eventually(lambda:w.act("qaPlayer"),lambda data:abs(data["y"]-199)<.5,20)
                w.act("menuOpen",x=4,y=199,z=6,handSlot=0)
                check("u63 double","U63_DOUBLE_PASS")
                w.act("menuClose")
            finally:w.close()
        finally:s.close()
        log=(game/"server.log").read_text("utf8",errors="replace")
        if role=="unity":assert "U63_GRAPHICS_SPI args=" in (game/"window-client.log").read_text("utf8",errors="replace")
        ticks=re.search(r"U63_TICKS (\d+) (\d+)",log)
        assert ticks and (role=="paper" or int(ticks[1])<int(ticks[2]))
        result["cases"][role]=dict(ticks=list(map(int,ticks.groups())),api=True,menu=True,doubleChest=True,commandEvents=got,gpu=state["gpu"],log=acceptance.digest(game/"server.log"))
        (o.out/"observed.json").write_text(json.dumps(result,indent=2),"utf8")
    (o.out/"result.json").write_text(json.dumps(result,indent=2),"utf8")
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for k in ("out","build","paper","options","cache","eula"):p.add_argument("--"+k,type=lambda v:Path(v).resolve(),required=True)
    p.add_argument("--roles",default="paper,unity")
    run(p.parse_args())
