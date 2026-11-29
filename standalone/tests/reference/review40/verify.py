"""Verify a single-jar installation, mixed authors' releases, root plugins and rollback-safe upgrades."""
import argparse,contextlib,json,os,re,shutil,subprocess,sys,time,zipfile
from pathlib import Path
HERE=Path(__file__).resolve().parent
sys.path[:0]=[str(HERE.parent),str(HERE.parent.parent),str(HERE.parent/'review30')]
import beta25 as qa,beta26,acceptance,content
from dual import exited
import run as builders
from shutdown_profile import ProfiledServer

def test(o):
    pins40=json.loads((HERE/"compiler-inputs.json").read_bytes())
    compiler,=o.compiler.glob("kotlin-compiler-embeddable-*.jar")
    for src,key in ((compiler,compiler.name),(o.ecj,"ecj.jar"),(o.forge_dist,"mergetool-api-1.0.jar")):
        assert acceptance.digest(src)==pins40[key],key
    root=o.out;root.mkdir();home=root/'distribution';home.mkdir()
    qa.acceptance.EVIDENCE=content.EVIDENCE=root
    o.regions=True;o.plain=True
    g,games,port,_,_=qa.setup_game(o,home,True,beta26.observer(home,o.cache))
    public=home/'plugins';(g/'plugins').rename(public);(g/'plugins').mkdir()
    fixture=public/'Unity34Check.jar';libs=sorted((o.cache/'libraries').rglob('*.jar'))
    builders.HERE=HERE
    source=o.previous/'instance';earlier=json.loads((o.previous/'result.json').read_bytes());pins=earlier['matrix']
    supplements={}
    for name,h in earlier["plugins"].items():
        if name.lower().startswith(("essentialsx","vault","luckperms","cmilib","residence")):
            src=source/"server/plugins"/name;assert acceptance.digest(src,"sha512")==h
            shutil.copy2(src,public);supplements[name]=h
    for source_name,original_sha in earlier["plugins"].items():
        if source_name.startswith(("007-worldedit","022-worldguard")):
            assert acceptance.digest(public/source_name,"sha512")==original_sha
            supplements[source_name]=original_sha
    kt=json.loads((HERE/"kotlinplugins.json").read_bytes());original=o.kotlin_original/kt["filename"]
    assert acceptance.digest(original,"sha512")==kt["sha512"];shutil.copy2(original,public);supplements[original.name]=kt["sha512"]
    libs_bukkit=sorted((qa.ROOT/"standalone/vendor/bukkit").glob("*.jar"))
    builders.fixture(["PluginCheck.java","PolicyProbe.java"],[*libs_bukkit,*public.glob("*.jar"),*libs],"plugin.yml",
        'name: Unity34Check\napi-version: "26.2"\nversion: 1\nmain: qa.unity34.PluginCheck\ndepend: [WorldEdit, WorldGuard, Residence, KotlinPlugins, Vault]\ncommands:\n  u34check: {}\n',fixture)
    output=home/"compiled-switches";output.mkdir()
    cp=os.pathsep.join(map(str,[*libs_bukkit,original]))
    subprocess.run(["java","-cp",str(o.compiler/"*"),"org.jetbrains.kotlin.cli.jvm.K2JVMCompiler","-no-stdlib","-no-reflect","-jvm-target","21","-classpath",cp,"-d",str(output),str(HERE/"KtSwitch.kt")],check=True)
    subprocess.run(["java","-jar",str(o.ecj),"-21","-proc:none","-classpath",cp,"-d",str(output),str(HERE/"EcjSwitch.java")],check=True)
    assert any(b"$EnumSwitchMapping$" in p.read_bytes() for p in output.rglob("*.class"))
    assert b"$SWITCH_TABLE$" in (output/"qa/unity40/EcjSwitch.class").read_bytes()
    with zipfile.ZipFile(fixture,"a") as z:
        for item in sorted(output.rglob("*")):
            if item.is_file():z.writestr(zipfile.ZipInfo(item.relative_to(output).as_posix()),item.read_bytes())
    selected=['BedrockCrafter-','moreberryuses-','advanced-furnace-']
    authors={}
    for folder in [g,*games]:
        mods=folder/'mods';mods.mkdir(exist_ok=True)
        for pattern in selected:
            name,=[n for n in pins[folder.name] if n.startswith(pattern)]
            src=source/folder.name/'mods'/name
            assert acceptance.digest(src,'sha512')==pins[folder.name][name]
            shutil.copy2(src,mods);authors[name]=pins[folder.name][name]
    for pin in json.loads((HERE/"macaw-originals.json").read_bytes()):
        original=o.corpus/"forge"/pin["file"]
        assert acceptance.digest(original,"sha512")==pin["sha512"] and original.stat().st_size==pin["size"]
        for folder in (g,*games):shutil.copy2(original,folder/"mods"/original.name[4:])
        authors[original.name[4:]]=pin["sha512"]
    sdk=o.sdk;mc=o.cache/'versions/26.2/server-26.2.jar'
    cases=[('ForgeWorld','forge34world','META-INF/mods.toml',[sdk/n for n in ('forge.jar','javafmllanguage.jar','fmlcore.jar','bus.jar','fmlloader.jar','dist.jar')]),
           ('NeoWorld','neo34world','META-INF/neoforge.mods.toml',[sdk/n for n in ('neo.jar','neo-bus.jar','neo-loader.jar','dist.jar')]),
           ('FabricChunks','fab34world','fabric.mod.json',[sdk/'fabric-loader.jar',*sdk.glob('fabric-lifecycle-events-v1*.jar'),*sdk.glob('fabric-api-base-*.jar')])]
    for cls,id,desc,upstream in cases:
        metadata=(json.dumps(dict(schemaVersion=1,id=id,version='1',entrypoints={'main':['qa.unity34.'+cls]})) if desc.endswith('json') else
                  'modLoader="javafml"\nloaderVersion="[1,)"\nlicense="MIT"\n[[mods]]\nmodId="'+id+'"\nversion="1"\ndisplayName="'+id+'"\n')
        f=g/'mods'/(id+'.jar');builders.fixture([cls+'.java','ClientWatch.java'] if cls=='ForgeWorld' else cls+'.java', [*upstream,o.forge_dist,o.net_api,o.cache/'client-home/versions/26.2/26.2.jar',mc,*libs],desc,metadata,f)
        for client in games:shutil.copy2(f,client/'mods')
    engine=o.dist/'unity-loader-0.4.0-Beta.jar';bundle=o.cache/'mojang-server-26.2.jar'
    cmd=['java','-Xmx2g','-XX:ActiveProcessorCount=4','-Dstdout.encoding=UTF-8','-Dstderr.encoding=UTF-8',
         '-Dmc.unity.contentQA=true','-Dmc.unity.shutdownDiagnostics=true','-Dmc.unity.pluginsDir='+str(public),'-jar',str(engine),'--server-jar',str(bundle),'--runtime-dir',str(o.cache),'nogui']
    os.environ['PAPER_DEFAULT_CENTRAL_REPOSITORY']='https://repo.maven.apache.org/maven2/'
    results=[];stops=[]
    for first in (True,False):
        phase='first' if first else 'upgrade'
        if not first:
            # Unchanged previous public helpers, renamed so filename-based skipping would fail.
            shutil.copy2(o.old_dist/'UnityEditRegions.jar',g/'plugins/old-region-copy.jar')
            shutil.copy2(o.old_dist/'unity-world-marker.jar',g/'unity-mods/old-marker-copy.jar')
            we,=public.glob('*worldedit*.jar');shutil.copy2(we,g/'plugins')
        server=ProfiledServer(g,phase,engine,bundle,o.cache,cmd)
        try:
            server.expect('Standalone ready',150)
            server.send('unitymark count','Unity marks saved: '+('0' if first else '1'),20)
            if first:
                qa.prepare(server)
                server.send('unitymark place 6 84 7','Unity marker placed on game tick',20)
            content.observed(server,'block 6 84 7 amethyst_block','U34_MARKER')
            with contextlib.ExitStack() as clean:
                ws=[]
                for name,game in zip(qa.NAMES,games):
                    w=content.Window(o.cache/'client-home',game,phase+name,port,engine,name)
                    clean.callback(exited,w)
                    st=w.act('status',timeout=180);assert st['remote'] and st['gpu'] and not st['visible']
                    ws.append(w)
                server.send('u34check','U34 BUKKIT PASS',15)
                data=beta26.cases(server,ws,public/'Beta25Probe/events.tsv',first)
                for x,id in ((32,"mcwwindows:oak_four_window"),(35,"mcwfences:oak_picket_fence")):
                    if first:
                        qa.teleport(server,ws[0],"VolumeA",x+.5,80,7.3)
                        server.send("item replace entity VolumeA hotbar.7 with "+id,"Replaced")
                        content.slot(ws[0],7,id,1)
                        ws[0].act("qaRight",slot=7,x=x,y=79,z=10,top=True)
                    content.observed(server,f"block {x} 80 10 {id}","U40_MACAW_"+str(x))
                    for w in ws:qa.eventually(lambda:w.act("qaBlock",x=x,y=80,z=10),lambda state:state["id"]==id)
                results.append(data)
                server.send("u34check economy","U40 POLICY economy passed",20)
                for mode in ("hide","show"):
                    server.send("u34check "+mode,"U40 POLICY "+mode+" passed")
                    qa.eventually(lambda:ws[0].act("qaSees",name="VolumeB"),lambda reply:reply["tracked"]==(mode=="show"),12)
                ws[0].act("qaKeyPulse")
                server.send("setblock 42 80 9 chest")
                server.send("item replace block 42 80 9 container.0 with iron_ingot 60")
                server.send("item replace block 42 80 9 container.1 with air")
                server.send("u40cap","U40 CAP committed 64",20)
                server.send("summon snow_golem 41 80 9")
                server.expect("U40 FORGE veto snow golem",15)
                server.send("execute unless entity @e[type=snow_golem,x=41,y=80,z=9,distance=..2] run say U40_VETO_OK","U40_VETO_OK")
                server.send('summon cow 41 80 9 {NoAI:1b,Tags:["u40cow"]}',"U34 FABRIC cow load")
                server.send("kill @e[tag=u40cow]","U34 FABRIC cow unload",20)
                server.send("summon snow_golem 43 80 9");server.expect("U34 FABRIC veto",15)
                server.send("execute unless entity @e[type=snow_golem,x=43,y=80,z=9,distance=..2] run say U40_FABRIC_VETO","U40_FABRIC_VETO")
                server.send("item replace entity VolumeA armor.head with diamond_helmet");server.expect("U34 FABRIC helmet equipped",20)
                server.send("item replace entity VolumeA armor.head with air")
                server.send("u34check policy","U40 POLICY policy passed",25)
                server.send("kotlinplugins",r"- (?:KotlinPlugins|Unity34Check)",20)
                if not first:
                    server.send("u34check disable","U40 POLICY disable passed",25)
                    server.send("u34check remember","U40 POLICY remember passed",12)
                    server.send("kick VolumeA verify offline actor","left the game|Kicked",20)
                    qa.eventually(lambda:server.send("execute unless entity @a[name=VolumeA] run say U40_OFFLINE") or server.send("execute if entity @a[name=VolumeA] run say U40_PRESENT",r"\[Server\] U40_(?:OFFLINE|PRESENT)"),lambda line:"OFFLINE" in line,12)
                    server.send("u34check offline","U40 POLICY offline passed",15)

                if first:
                    server.send("gamemode creative VolumeA","Creative")
                    server.send("execute in minecraft:the_end run forceload add 100 0")
                    server.send("execute in minecraft:the_end run setblock 100 50 0 gold_block","Changed the block",45)
                    for mode in ("cancel","redirect","forbid","allow"):
                        server.send("setblock 38 80 7 end_portal","Changed the block")
                        server.send("u34check "+mode,"U34 PORTAL MODE "+mode)
                        server.send("tp VolumeA 38.5 80.0 7.5","Teleported")
                        server.expect("U34 PORTAL "+mode,25)
                        server.send("setblock 38 80 7 air","Changed the block")
                        if mode=="redirect":content.observed(server,"entity @a[name=VolumeA,x=28,y=80,z=8,distance=..2]","U34_REDIRECT")
                        if mode in ("allow","forbid"):
                            server.send("execute in minecraft:the_end as VolumeA at @s if dimension minecraft:the_end run say U34_ENTERED","U34_ENTERED",25)
                        expected="air" if mode=="allow" else "gold_block"
                        server.send("execute in minecraft:the_end if block 100 50 0 "+expected+" run say U34_PLATFORM_"+mode,r"\[Server\] U34_PLATFORM_"+mode)
                        if mode=="allow":
                            server.send("u34check return","U34 PORTAL MODE return")
                            server.send("execute in minecraft:the_end run setblock 120 74 8 gold_block","Changed")
                            server.send("u40end","U40 END returned to custom End position",15)
                            server.send("execute in minecraft:the_end if block 120 74 8 obsidian run say U40_RETURN_PLATFORM","U40_RETURN_PLATFORM")
                        server.send("execute in minecraft:overworld run tp VolumeA 18.5 80.0 4.5","Teleported")
                    server.send("gamemode survival VolumeA")

            server.send('save-all flush','Saved the game',150)
        finally:
            started=time.monotonic();server.close();stops.append(round(time.monotonic()-started,3))
        log=(root/(phase+'.log')).read_text('utf8',errors='replace')
        assert log.count('Enabled built-in WorldEdit region protection')==1
        for n in qa.NAMES:
            clientlog=(root/(phase+n+'-client.log')).read_text('utf8',errors='replace')
            for key in ('FORGEWORLD','NEOWORLD'):
                assert all('U34 CLIENT '+key+' '+phase in clientlog for phase in ('load','unload')),(n,key)
        cl=(root/(phase+"VolumeA-client.log")).read_text("utf8",errors="replace")
        for marker in ("U40 SCREEN cancelled","U40 SCREEN post after cancellation","U40 KEY 1","U40 KEY 2"):assert marker in cl,marker
        assert log.count("WorldEdit denied a write because WorldGuard could not evaluate its region rule")==1
        assert "U40 injected region read failure" in log
        if not first:assert "Unity 插件迁移" in log and "U40 POLICY offline passed" in log
        assert log.count("U40 FORGE deferred common setup")==1,phase
        assert "U40_MACAW_32" in log and "U40_MACAW_35" in log
        for n in qa.NAMES:
            assert (root/(phase+n+'-client.log')).read_text("utf8",errors="replace").count("U40 FORGE deferred common setup")==1
        for marker in ("U40 NEO cow left","U40 FORGE cow left","U34 FABRIC cow unload","U40 switches Kotlin ECJ javac"):assert marker in log,marker
        for plat in ("FORGE","NEO","FABRIC"):
            for kind in ("start","stop"):assert "U40 "+plat+" "+kind+" VolumeA VolumeB" in log,(plat,kind)
        for plat in ('FORGE','NEO'):
            for action in ('load','save','unload'):assert 'U34 '+plat+' '+action+' minecraft:overworld' in log,(plat,action)
        assert 'U34 FABRIC load '+('true' if first else 'false') in log
        if first:assert 'U34 FABRIC generate' in log
        assert 'U34 FABRIC unload' in log
        for bad in ('U34 check failed','failed handling ','UnsupportedCall:','Could not register flag','Exception in thread'):assert bad not in log,bad
    assert results[0]==results[1],results
    (root/'result.json').write_text(json.dumps(dict(loader=acceptance.digest(engine),authors=authors,plugins=supplements,runs=results,stopSeconds=stops,pluginLayout='root plus legacy instance',logs={x.name:acceptance.digest(x) for x in root.glob('*.log')}),indent=2),'utf8')

if __name__=='__main__':
    p=argparse.ArgumentParser()
    for key in ('out','dist','cache','eula','sdk','authors','previous','old_dist','kotlin_original','ecj','compiler','net_api','forge_dist','corpus'):p.add_argument('--'+key,required=True,type=lambda s:Path(s).resolve())
    test(p.parse_args())
