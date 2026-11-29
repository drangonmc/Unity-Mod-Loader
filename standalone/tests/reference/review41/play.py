"""Run both original client gameplay mods on a mixed dedicated server. All actions are issued by the real client or console."""
import argparse,contextlib,hashlib,json,os,re,shutil,sys,time
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path[:0]=[str(HERE.parent),str(HERE.parent.parent)]
import beta25 as qa,acceptance,content
from dual import exited
from gameplay import eventually

def install(o,home,g,games):
    prev=json.loads((o.previous/"result.json").read_bytes());original=o.previous/"distribution"
    authors=dict(prev["authors"]);plugins=dict(prev["plugins"])
    if o.matrix:
        baseline=json.loads((o.matrix/"result.json").read_bytes())
        plugins.update(baseline["plugins"])
    for n,h in plugins.items():
        source=original/"plugins"/n
        if o.matrix and n in baseline["plugins"]: source=o.matrix/"instance/server/plugins"/n
        assert acceptance.digest(source,"sha512")==h
        shutil.copy2(source,g/"plugins")
    if o.claims:
        for row in json.loads((HERE/"plugins.json").read_bytes()):
            source=o.extra_plugins/row["file"];assert acceptance.digest(source,"sha512")==row["sha512"]
            shutil.copy2(source,g/"plugins");plugins[source.name]=row["sha512"]
        import importlib.util
        location=HERE.parent/"review30/run.py";spec=importlib.util.spec_from_file_location("build41",location);builder=importlib.util.module_from_spec(spec);spec.loader.exec_module(builder);builder.HERE=HERE
        libraries=[*sorted((qa.ROOT/"standalone/vendor/bukkit").glob("*.jar")),*sorted((g/"plugins").glob("*.jar")),o.dist/"unity-loader-0.4.1-Beta.jar",o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
        builder.fixture(["ClaimsCheck.java",str((qa.ROOT/"src/plugin/java/mc/unity/plugins/NativeWorldView.java").resolve())],libraries,"plugin.yml",'name: Unity41Checks\napi-version: "26.2"\nversion: 1\nmain: qa.unity41.ClaimsCheck\ndepend: [WorldEdit, GriefPrevention, JustClaim]\ncommands:\n  unity41claims: {}\n',g/"plugins/Unity41Checks.jar")
    selected=[row for row in json.loads((HERE/"originals.json").read_bytes()) if row["corpusFile"][:3] in o.samples.split(",")]
    for side in [g,*games]:
        mods=side/"mods";mods.mkdir(exist_ok=True)
        originals=baseline["matrix"][side.name] if o.matrix else prev["authors"]
        if o.matrix:
            authors = {row["filename"]:row["sha512"] for row in selected}
            src=o.matrix/"instance"/side.name
            api=src/"mods/fabric-api-0.152.1+26.2.jar"
            assert acceptance.digest(api)=="1083ce79231f9d358d7b172dd43553234e2f3834993a3ae42a1ec976af5ce418"
            shutil.copy2(api,mods)
            for sub in ("defaultconfigs","config"):
                if (src/sub).is_dir():shutil.copytree(src/sub,side/sub,dirs_exist_ok=True)
        for n,h in originals.items():
            f=(src if o.matrix else original/side.name)/"mods"/n;assert acceptance.digest(f,"sha512")==h
            shutil.copy2(f,mods)
        for row in selected:
            if side==g and row.get("serverSide")=="unsupported":continue
            f=o.corpus/"forge"/row["corpusFile"];assert acceptance.digest(f,"sha512")==row["sha512"]
            shutil.copy2(f,mods/row["filename"]);authors[row["filename"]]=row["sha512"]
    import importlib.util
    spec=importlib.util.spec_from_file_location("channel_builder41",HERE.parent/"review30/run.py");builder=importlib.util.module_from_spec(spec);spec.loader.exec_module(builder);builder.HERE=HERE
    witness=g/"mods/unity41channel.jar"
    builder.fixture("ForgeWitness.java",[*(o.sdk/n for n in ("forge.jar","bus.jar","javafmllanguage.jar","fmlcore.jar")),o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))],"META-INF/mods.toml",'modLoader="javafml"\nloaderVersion="[1,)"\nlicense="MIT"\n[[mods]]\nmodId="unity41channel"\nversion="1"\ndisplayName="Network witness"\n',witness)
    for side in games:shutil.copy2(witness,side/"mods")
    for side in games:
        cfg=side/"config";cfg.mkdir(exist_ok=True)
        (cfg/"boatiview-client.toml").write_text('[client]\nshow_hands=true\nwhitelisted_items=["minecraft:compass"]\n',"utf8")
        sound=cfg/"sound_physics_remastered";sound.mkdir(exist_ok=True)
        (sound/"soundphysics.properties").write_text("debug_logging=true\nocclusion_logging=true\nenvironment_logging=true\nperformance_logging=true\n","utf8")
    return authors,plugins

def play(o):
    d=o.out;d.mkdir();inst=d/"instance";inst.mkdir()
    acceptance.EVIDENCE=content.EVIDENCE=d;o.regions=False;o.plain=True
    g,games,port,_,_=qa.setup_game(o,inst,True,qa.observer(inst,o.cache))
    authors,plugins=install(o,inst,g,games);engine=o.dist/"unity-loader-0.4.1-Beta.jar";bundle=o.cache/"mojang-server-26.2.jar"
    os.environ["PAPER_DEFAULT_CENTRAL_REPOSITORY"]="https://repo.maven.apache.org/maven2/"
    cmd=["java","-Xmx2g","-XX:ActiveProcessorCount=4","-Dstdout.encoding=UTF-8","-Dstderr.encoding=UTF-8","-Dmc.unity.contentQA=true","-jar",str(engine),"--server-jar",str(bundle),"--runtime-dir",str(o.cache),"nogui"]
    runs=[]
    for first in (True,False):
        phase="fresh" if first else "restart";s=acceptance.Server(g,phase,engine,bundle,o.cache,cmd);result={}
        try:
            s.expect("Standalone ready",180)
            if first:
                s.send("forceload add 96 48 143 95");content.observed(s,"loaded 110 80 65","U41_LOADED",60)
                for c in ("gamerule minecraft:spawn_mobs false","time set noon","fill 98 77 50 135 87 88 air","fill 98 78 50 135 78 88 stone","fill 98 79 50 135 79 88 stone","fill 99 79 52 130 79 63 water","fill 99 78 52 130 78 63 stone","setblock 120 80 70 chest","item replace block 120 80 70 container.0 with emerald 11"):
                    s.send(c)
            with contextlib.ExitStack() as done:
                ws=[]
                for n,folder in zip(qa.NAMES,games):
                    w=content.Window(o.cache/"client-home",folder,phase+n,port,engine,n);done.callback(exited,w);ws.append(w)
                    info=w.act("status",timeout=200);assert info["remote"] and info["gpu"] and not info["visible"]
                if first and o.claims:
                    assert "Enabled GriefPrevention" in Path(s.log.name).read_text("utf8",errors="replace") and "Enabled JustClaim" in Path(s.log.name).read_text("utf8",errors="replace")
                result["extras"]={}
                for n,w in zip(qa.NAMES,ws):
                    extra=result["extras"][n]={}
                    if "031" in o.samples:
                        extra["prism"]=w.act("qaPrism41");assert extra["prism"]["extended"] and extra["prism"]["value"]=="8012ab34",extra
                    if "036" in o.samples:
                        extra["menu"]=w.act("qaBHMenu41");assert extra["menu"]["screen"].startswith("com.bisecthosting.") and extra["menu"]["controls"]>0,extra
                for n,w in zip(qa.NAMES,ws):
                    w.act("qaCommand",cmd="unity41net");s.expect("U41 NET acknowledged "+n,15)
                def tp(w,n,x,y,z):
                    s.send(f"tp {n} {x:.2f} {y:.2f} {z:.2f} 0 0","Teleported")
                    eventually(lambda:w.act("qaPlayer"),lambda v:abs(v["x"]-x)<.15 and abs(v["z"]-z)<.15)
                if o.claims:
                    s.send("forceload add 160 64 223 79");content.observed(s,"loaded 216 80 68","U41_CLAIMS_LOADED",60)
                    s.send("unity41claims "+("seed" if first else "verify"),"U41 CLAIMS PASS",25)
                for idx,(w,n) in enumerate(zip(ws,qa.NAMES)):
                    if first:
                        s.send("clear "+n)
                        for slot,kind,num in [(0,"compass",1),(1,"stick",1),(4,"gold_ingot",7+idx)]:
                            s.send(f"item replace entity {n} hotbar.{slot} with {kind} {num}","Replaced")
                    else:qa.held(s,w,n,4,"gold_ingot",7+idx)
                    # Work in separate parallel lanes and use the game client's real boat input.
                    x=105.5+idx*10
                    tp(w,n,x,80,55.5)
                    tag="unity41boat"+str(idx)
                    if first:s.send(f'summon oak_boat {x} 79.8 55.5 {{Tags:["{tag}"]}}',"Summoned")
                    s.send(f"tp @e[tag={tag},limit=1] {x} 79.8 55.5 0 0","Teleported")
                    s.send(f"ride {n} mount @e[tag={tag},limit=1]","riding")
                    def first_paddle():
                        # The mount command acknowledges before the client receives its passenger update.
                        try:return w.act("qaPaddle41",slot=0)
                        except ValueError as error:
                            if "Expected to be riding a boat" not in str(error):raise
                            return None
                    positive=eventually(first_paddle,lambda result:result is not None)
                    negative=w.act("qaPaddle41",slot=1)
                    assert positive["rowing"] and negative["rowing"] and positive["height"]>0.85 and negative["height"]<.3,(positive,negative)
                    result[n]={"paddlingCompass":positive,"paddlingStick":negative}
                    s.send(f"ride {n} dismount")
                for w,n,x in zip(ws,qa.NAMES,[110.5,112.5]):tp(w,n,x,80,67.5)
                # Same source/listeners and sound, with and without a wall, measured by the author's OpenAL calculations.
                def acoustic(label):
                    rows=[]
                    for n,w in zip(qa.NAMES,ws):
                        log=Path(w.log.name);offset=log.stat().st_size
                        for attempt in range(4):
                            s.send(f"playsound minecraft:block.note_block.pling block {n} 111.5 81.5 82.5 2 1","Played")
                            until=time.monotonic()+3
                            pair=None
                            while time.monotonic()<until:
                                with log.open("rb") as file:file.seek(offset);text=file.read().decode("utf8","replace")
                                for block in text.split("Playing sound with source id")[1:]:
                                    if "minecraft:block.note_block.pling" not in block.splitlines()[0] or "x:111.5" not in block.splitlines()[0]:continue
                                    match=re.search(r"Direct cutoff: ([0-9.eE+-]+), direct gain: ([0-9.eE+-]+)",block)
                                    if match:pair=[float(match[1]),float(match[2])];break
                                if pair is not None:break
                                time.sleep(.15)
                            if pair is not None:break
                        assert pair is not None,(n,label,"no acoustic observation")
                        rows.append(pair)
                    return rows
                s.send("fill 100 80 73 122 87 77 air");time.sleep(.9)
                time.sleep(2);openfilters=acoustic("open")
                s.send("fill 100 80 73 122 87 77 stone","filled")
                for w in ws:eventually(lambda:w.act("qaBlock",x=111,y=81,z=74),lambda v:v["id"]=="minecraft:stone")
                time.sleep(1.2);blocked=acoustic("wall")
                for a,b in zip(openfilters,blocked):assert b[0]<a[0] or b[1]<a[1],(openfilters,blocked)
                result["sound"]={"open":openfilters,"wall":blocked}
                for w,n,x in zip(ws,qa.NAMES,[119.5,121.5]):
                    tp(w,n,x,80,68.2);menu=w.act("menuOpen",handSlot=0,x=120,y=80,z=70)
                    assert menu["slots"][0]["id"]=="minecraft:emerald" and menu["slots"][0]["count"]==11
                for w in ws:w.act("menuClose")
                content.observed(s,'data block 120 80 70 {Items:[{id:"minecraft:emerald",count:11}]}',"U41_CHEST")
                if "038" in o.samples:
                    for n,w in zip(qa.NAMES,ws):
                        if first:s.send(f"item replace entity {n} hotbar.6 with diamond_pickaxe[minecraft:damage=37]","Replaced")
                        qa.held(s,w,n,6,"diamond_pickaxe")
                        entry=w.act("qaDurability41",slot=6);assert "Durability" in entry["tooltip"] and ("1524" in entry["tooltip"] or "1561" in entry["tooltip"]),entry
                        result["extras"][n]["tooltip"]=entry
                result["bags"]=qa.bags(s,ws)
                s.send("unity doctor","Unity diagnostics: unity-diagnostics.txt")
            s.send("save-all flush","Saved the game",150)
        finally:s.close()
        (d/(phase+"-result.json")).write_text(json.dumps(result,indent=2),"utf8");runs.append(result)
    assert runs[0]["bags"]==runs[1]["bags"]
    for side in (g,*games):
        for name,h in authors.items():
            if side==g and any(row["filename"]==name and row["serverSide"]=="unsupported" for row in json.loads((HERE/"originals.json").read_bytes())):continue
            assert acceptance.digest(side/"mods"/name,"sha512")==h
    for name,h in plugins.items():assert acceptance.digest(g/"plugins"/name,"sha512")==h
    matrix={}
    if o.matrix:
        for side in (g,*games):
            matrix[side.name]=baseline=json.loads((o.matrix/"result.json").read_bytes())["matrix"][side.name]
            for filename,digest in baseline.items():assert acceptance.digest(side/"mods"/filename,"sha512")==digest
    (d/"result.json").write_text(json.dumps(dict(matrix=matrix,engine=acceptance.digest(engine),runs=runs,authors=authors,plugins=plugins,logs={f.name:acceptance.digest(f) for f in d.glob("*.log")}),indent=2),"utf8")
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for k in ("out","previous","dist","cache","eula","corpus","extra_plugins","sdk"):p.add_argument("--"+k,type=lambda s:Path(s).resolve(),required=True)
    p.add_argument("--matrix",type=lambda v:Path(v).resolve());p.add_argument("--samples",default="009,040");p.add_argument("--claims",action="store_true");play(p.parse_args())
