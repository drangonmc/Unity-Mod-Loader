"""Same plugin on Paper and Unity. Unity-only checks use unconnected inventory holders on the server thread."""
from pathlib import Path
import argparse,sys,re,shutil,socket,zipfile,json,time,os
HERE=Path(__file__).resolve().parent
sys.path[:0]=[str(HERE.parent/"contracts62"),str(HERE.parent),str(HERE.parents[1])]
from compare import compile_jar,acceptance

def run(o):
    o.out.mkdir(parents=True,exist_ok=True)
    lib=[o.engine,o.worldedit,*sorted((HERE.parents[2]/"vendor/bukkit").glob("*.jar")),o.cache/"versions/26.2/server-26.2.jar",*sorted((o.cache/"libraries").rglob("*.jar"))]
    plugin=compile_jar(o.out/"build",[HERE/"BukkitProbe.java",HERE/"BukkitEdit.java",HERE/"Placement71.java"],lib,{"plugin.yml":"name: BukkitProbe71\nmain: qa.review71.BukkitProbe\nversion: '1'\napi-version: '26.2'\nsoftdepend: [WorldEdit]\ncommands: {b71: {}}\n"},"bukkit-probe.jar")
    bundle=o.cache/"mojang-server-26.2.jar";result={"engine":acceptance.digest(o.engine),"plugin":acceptance.digest(plugin),"profiles":{}}
    acceptance.EVIDENCE=o.out
    for role in o.role:
        dst=o.out/role;pl=dst/"plugins";pl.mkdir(parents=True)
        shutil.copy2(plugin,pl/plugin.name);shutil.copy2(o.eula,dst/"eula.txt")
        (dst/"server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nenforce-secure-profile=false\nspawn-protection=0\ndifficulty=normal\nlevel-type=minecraft:flat\nview-distance=2\nsimulation-distance=2\ngenerate-structures=false\n")
        cmd=["java","-XX:ActiveProcessorCount=3","-Xmx1700m","-Djava.io.tmpdir="+str(o.out),"-Dstdout.encoding=UTF-8","-Dstderr.encoding=UTF-8"]
        if o.worldedit:shutil.copy2(o.worldedit,pl/o.worldedit.name)
        if role=="paper":
            with zipfile.ZipFile(o.paper) as jar:sha,_,file=jar.read("META-INF/download-context").decode().strip().split()
            assert sha==acceptance.digest(bundle);(dst/"cache").mkdir();shutil.copy2(bundle,dst/"cache"/file)
            cmd+=["-jar",str(o.paper),"nogui"]
        else:
            if o.drawers:
                (dst/"mods").mkdir();shutil.copy2(o.drawers,dst/"mods"/o.drawers.name)
            cmd+=["-Dmc.unity.pluginsDir="+str(pl),"-jar",str(o.engine),"--server-jar",str(bundle),"--runtime-dir",str(o.cache),"nogui"]
        server=acceptance.Server(dst,role,o.engine,bundle,o.cache,cmd)
        rows={}
        try:
            server.expect(r"Done \(" if role=="paper" else "Standalone ready",200)
            server.send("forceload add 0 0 16 16")
            server.send("fill 0 200 0 15 200 15 stone")
            server.send("gamerule minecraft:spawn_mobs false")
            for name in ["items","views","edit"]+(["keep","drop","targets","placement"] if role=="unity" else []):
                if name=="keep":server.send("gamerule minecraft:keep_inventory false")
                if name=="drop":server.send("gamerule minecraft:keep_inventory true")
                rows[name]=server.send("b71 "+name,"B71_(OK|FAILED) "+name,12).split("B71_")[-1]
            server.send('summon minecraft:blaze 5 201 5 {NoAI:1b,Silent:1b,Tags:["freeze71"]}',"Summoned")
            server.send("damage @e[tag=freeze71,limit=1] 1 minecraft:freeze")
            rows["freeze"]=server.expect("B71_FREEZE",12).split("B71_FREEZE")[-1]
            rows["health"]=server.send("data get entity @e[tag=freeze71,limit=1] Health","following entity data:",10).split("following entity data:")[-1].strip()
            server.send("damage @e[tag=freeze71,limit=1] 200 minecraft:generic_kill")
            rows["death"]=server.expect("B71_MOB_DEATH",12).split("B71_MOB_DEATH")[-1]
            rows["drops"]=server.send('data get entity @e[type=item,nbt={Item:{id:"minecraft:gold_ingot"}},limit=1] Item.count',"following entity data:",10).split("following entity data:")[-1].strip()
        finally:
            for key in rows:rows[key]=re.sub(r"\x1b\[[0-9;]*m","",rows[key])
            server.close()
            result["profiles"][role]=rows
            (o.out/"result.json").write_text(json.dumps(result,indent=2),"utf8")
        print(role,rows)
    if "unity" in o.role:
        u=result["profiles"]["unity"]
        assert all(u[k]=="OK "+k for k in ("items","views","keep","drop","targets","placement","edit")),u
        if o.worldedit:
            log=(o.out/"unity.log").read_text("utf8",errors="replace")
            assert "Enabled WorldEdit" in log and "WorldEdit needs an update to support" not in log
    if set(o.role)=={"unity","paper"}:
        for key in ("freeze","health","death","drops"):
            assert result["profiles"]["paper"][key]==result["profiles"]["unity"][key],(key,result)
if __name__=="__main__":
    p=argparse.ArgumentParser()
    for name in ["out","engine","cache","eula","paper","drawers","worldedit"]:
        p.add_argument("--"+name,type=lambda value:Path(value).resolve(),required=name in ("out","engine","cache","eula"))
    p.add_argument("--role",nargs="+",choices=("paper","unity"),default=["paper","unity"])
    run(p.parse_args())
